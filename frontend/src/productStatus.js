export function productStatusLabel(s) {
  return (
    {
      RESERVED: "已预约",
      SELLING: "出售中",
      SOLD: "已售出",
      TAKEN_DOWN: "已下架",
      BLOCKED: "违规下架",
    }[s] || s
  );
}
