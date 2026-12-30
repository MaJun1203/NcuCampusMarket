import test from "node:test";
import assert from "node:assert/strict";
import { expireOrders } from "../src/mock/orderExpiry.js";

test("到期取消只释放一次，旧订单不会影响新买家", () => {
  const product = { id: 1, status: "RESERVED" };
  const order = { productId: 1, status: "PENDING", reservationDeadline: 100 };
  const db = { products: [product], transactions: [order] };
  assert.equal(expireOrders(db, 99, "before"), false);
  assert.equal(expireOrders(db, 100, "deadline"), true);
  assert.equal(order.status, "CANCELLED");
  assert.equal(order.cancelReason, "TIMEOUT");
  assert.equal(product.status, "SELLING");
  product.status = "RESERVED";
  db.transactions.push({
    productId: 1,
    status: "PAID",
    reservationDeadline: 120,
  });
  assert.equal(expireOrders(db, 200, "later"), false);
  assert.equal(product.status, "RESERVED");
});
test("旧数据仅获得一次宽限期", () => {
  const db = { products: [], transactions: [{ status: "PENDING" }] };
  expireOrders(db, 100, "first");
  expireOrders(db, 200, "second");
  assert.equal(db.transactions[0].reservationDeadline, 86500);
});

test("违规商品预约超时后仍然下架", () => {
  const product = { id: 1, status: "BLOCKED" };
  const order = { productId: 1, status: "PENDING", reservationDeadline: 100 };
  assert.equal(
    expireOrders(
      { products: [product], transactions: [order] },
      100,
      "deadline",
    ),
    true,
  );
  assert.equal(order.status, "CANCELLED");
  assert.equal(product.status, "BLOCKED");
});
