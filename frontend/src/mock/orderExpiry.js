export const reservationWindow = 24 * 60 * 60;
export const nowSeconds = () => Math.floor(Date.now() / 1000);

export function expireOrders(db, now, timestamp) {
  let changed = false;
  for (const order of db.transactions) {
    if (["PENDING", "ACCEPTED", "RECEIVED", "PAID"].includes(order.status)) {
      const current = db.products.find((p) => p.id === order.productId);
      if (current?.status === "SOLD") {
        current.status = "RESERVED";
        changed = true;
      }
    }
    if (order.status !== "PENDING") continue;
    if (order.reservationDeadline == null) {
      order.reservationDeadline = now + reservationWindow;
      changed = true;
    }
    if (order.reservationDeadline > now) continue;
    const product = db.products.find((p) => p.id === order.productId);
    if (!product || !["RESERVED", "BLOCKED"].includes(product.status)) continue;
    Object.assign(order, {
      status: "CANCELLED",
      cancelReason: "TIMEOUT",
      updateTime: timestamp,
    });
    if (
      product.status === "RESERVED" &&
      !db.transactions.some(
        (other) =>
          other.productId === product.id &&
          ["PENDING", "ACCEPTED", "RECEIVED", "PAID"].includes(other.status),
      )
    )
      product.status = "SELLING";
    changed = true;
  }
  return changed;
}
