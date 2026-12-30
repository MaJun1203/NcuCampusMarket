export function reservationLabel(order) {
  if (order.status === "CANCELLED") {
    return (
      { TIMEOUT: "预约超时", REJECTED: "卖家已拒绝" }[order.cancelReason] ||
      "已取消"
    );
  }
  return (
    {
      PENDING: "待卖家确认",
      ACCEPTED: "待面交",
      RECEIVED: "待确认收货",
      PAID: "旧单待核实",
      COMPLETED: "已完成",
    }[order.status] || order.status
  );
}
export function meetupText(order) {
  if (!order.meetupAt) return "";
  return (
    new Date(order.meetupAt * 1000).toLocaleString("zh-CN", {
      month: "numeric",
      day: "numeric",
      hour: "2-digit",
      minute: "2-digit",
      hour12: false,
    }) +
    " · " +
    order.meetupPlace
  );
}
