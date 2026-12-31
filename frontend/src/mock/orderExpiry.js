export const reservationWindow = 24 * 60 * 60;
export const nowSeconds = () => Math.floor(Date.now() / 1000);

// Older demo orders marked PAID still reserve their listing until handover.
export function isOpenOrder(order) {
  return ["PENDING", "ACCEPTED", "RECEIVED", "PAID"].includes(order.status);
}

export function expireOrders(db, now, timestamp) {
  let changed = false;
  for (const order of db.transactions) {
    if (!isOpenOrder(order)) continue;
    const product = db.products.find((p) => p.id === order.productId);
    if (product?.status === "SOLD") {
      product.status = "RESERVED";
      changed = true;
    }
    if (order.status !== "PENDING") continue;
    if (order.reservationDeadline == null) {
      order.reservationDeadline = now + reservationWindow;
      changed = true;
    }
    if (order.reservationDeadline > now) continue;
    if (!product || !["RESERVED", "BLOCKED"].includes(product.status)) continue;
    Object.assign(order, {
      status: "CANCELLED",
      cancelReason: "TIMEOUT",
      updateTime: timestamp,
    });
    if (
      product.status === "RESERVED" &&
      !db.transactions.some(
        (other) => other.productId === product.id && isOpenOrder(other),
      )
    )
      product.status = "SELLING";
    changed = true;
  }
  return changed;
}
