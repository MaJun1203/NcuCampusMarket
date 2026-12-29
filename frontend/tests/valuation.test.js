import test from "node:test";
import assert from "node:assert/strict";
import { estimate, parsePrices } from "../src/valuation.js";
test("三类样本和手动价格合并后按中位数过滤", () => {
  const result = estimate(
    900,
    { campus: [100], completed: [90], external: [110, 20000] },
    [105, 1],
  );
  assert.equal(result.price, 102.5);
  assert.deepEqual(result.range, [97.5, 106.25]);
  assert.equal(result.rejected, 2);
  assert.equal(result.count, 4);
  assert.equal(result.groups[2].median, 110);
});
test("不足三条回退且无原价时不编造报价", () => {
  assert.equal(estimate(0).price, null);
  assert.equal(estimate(500, {}, [1, 120, 130]).price, 500);
  assert.equal(estimate(500, {}, [100, 100, 100]).price, 100);
});
test("输入校验", () => {
  assert.deepEqual(parsePrices("12 13.5，15"), [12, 13.5, 15]);
  for (const invalid of [
    "0",
    "1,200",
    "10 -2",
    "100元",
    "9.999",
    "1 ".repeat(101),
  ])
    assert.equal(parsePrices(invalid), null);
});
