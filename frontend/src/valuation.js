const round = (n) => Math.round(n * 100) / 100;
export const money = (n) =>
  "¥" + n.toLocaleString("zh-CN", { maximumFractionDigits: 2 });
export function parsePrices(text) {
  if (!text.trim()) return [];
  const values = text
    .trim()
    .split(/[，;；、\s]+/)
    .filter(Boolean);
  if (
    !values.length ||
    values.length > 100 ||
    values.some((n) => !/^\d{1,8}(\.\d{1,2})?$/.test(n) || Number(n) <= 0)
  )
    return null;
  return values.map(Number);
}

function quantile(sorted, p) {
  if (!sorted.length) return null;
  const x = (sorted.length - 1) * p,
    i = Math.floor(x);
  return sorted[i] + (sorted[Math.ceil(x)] - sorted[i]) * (x - i);
}

function median(values) {
  return values.length ? round(quantile(values, 0.5)) : null;
}
export function estimate(base, samples = {}, manual = [], serverMarket) {
  const groups = [
    { label: "校内在售", values: samples.campus || [] },
    { label: "已完成订单下单价", values: samples.completed || [] },
  ];
  if (samples.external)
    groups.push({ label: "外部导入", values: samples.external });

  const automatic = groups.reduce((n, g) => n + g.values.length, 0);
  const sorted = () => groups.flatMap((g) => g.values).sort((a, b) => a - b);
  for (const g of groups)
    g.values = g.values
      .map(Number)
      .filter((v) => Number.isFinite(v) && v > 0)
      .sort((a, b) => a - b);
  const raw = sorted();
  const anchor = quantile(raw, 0.5);
  const enough =
    serverMarket ||
    raw.filter((v) => v >= anchor * 0.4 && v <= anchor * 2).length >= 3;
  const extra = enough ? [] : manual;
  if (extra.length)
    groups.push({
      label: "手动录入",
      values: extra
        .map(Number)
        .filter((n) => Number.isFinite(n) && n > 0)
        .sort((a, b) => a - b),
    });
  const total = automatic + extra.length;
  const middle = anchor ?? quantile(sorted(), 0.5);
  for (const g of groups) {
    if (total >= 3)
      g.values = g.values.filter((v) => v >= middle * 0.4 && v <= middle * 2);
    g.median = median(g.values);
  }
  const filtered = sorted();
  const count = filtered.length;
  const market = count >= 3;
  const baseline = Number(base) > 0 ? Number(base) : null;
  const price = serverMarket?.price ?? (market ? median(filtered) : baseline);
  const range =
    price == null
      ? null
      : market
        ? [0.25, 0.75].map((p) => round(quantile(filtered, p)))
        : [round(price * 0.85), round(price * 1.15)];
  return {
    price,
    range: serverMarket?.range ?? range,
    automatic: !!enough,
    market,
    groups,
    count,
    rejected: total - count,
  };
}
