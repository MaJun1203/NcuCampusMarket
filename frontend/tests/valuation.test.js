import test from "node:test";
import assert from "node:assert/strict";
import { estimate, parsePrices } from "../src/valuation.js";
test("自动样本充足时忽略手动报价并过滤异常值", () => {
  const result = estimate(
    900,
    { campus: [100], completed: [90], external: [110, 20000] },
    [105, 1],
  );
  assert.equal(result.price, 100);
  assert.deepEqual(result.range, [95, 105]);
  assert.equal(result.rejected, 1);
  assert.equal(result.count, 3);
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

test("少量平台报价限制异常手录价格", () => {
  assert.equal(estimate(3200, { campus: [3500] }, [10, 10, 10]).price, 3200);
  assert.equal(
    estimate(3200, { campus: [3500] }, [3300, 3400, 10]).price,
    3400,
  );
});
