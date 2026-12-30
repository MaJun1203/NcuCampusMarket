<template>
  <section class="quote">
    <header>
      <b>{{ demo ? "模拟估价" : "估价参考" }}</b><span>{{
        report.market
          ? "同款标价中位数"
          : report.price
            ? "原价折算"
            : "暂无估价"
      }}</span>
    </header>
    <h3 v-if="report.price">{{ money(report.price) }}</h3>
    <p v-if="report.range">
      {{ report.market ? "中间 50% 标价" : "折算参考区间" }}　{{
        report.range.map(money).join(" – ")
      }}
    </p>
    <p class="caption">
      有效样本 {{ report.count }} 条 · 已排除 {{ report.rejected }} 条异常值
    </p>
    <div class="line" v-for="g in report.groups" :key="g.label">
      <span>{{ g.label }} · {{ g.values.length }} 条</span
      ><b>{{ g.median == null ? "—" : money(g.median) }}</b>
    </div>
    <p class="caption">
      样本为标价，未记录最终成交金额。{{
        report.market ? "" : "有效样本不足 3 条。"
      }}{{ demo ? "校内数据来自本地演示。" : "" }}
    </p>
    <p v-if="data.samples?.campusUnavailable" class="notice">
      校内行情暂时不可用。
    </p>
    <p v-if="data.samples?.externalUnavailable" class="notice">
      未能读取外部行情文件。
    </p>
    <XianyuQuotes
      :key="title"
      :title="title"
      :campus="report.groups[0]?.median"
      :base="report.price"
      :adopt="adopt"
      @adopt="$emit('adopt', $event)"
    />
    <template v-if="!report.automatic">
      <div class="line manual">
        <b>补充同款标价</b>
        <a
          v-if="title?.trim()"
          :href="
            'https://www.goofish.com/search?q=' +
            encodeURIComponent(title.trim())
          "
          rel="noopener noreferrer"
          target="_blank"
          >去闲鱼查同款 ↗</a
        >
      </div>
      <p class="caption">
        选同型号、同成色的不同商品，价格用空格分隔。仅用于本次计算。
      </p>
      <el-input
        v-model="text"
        maxlength="1200"
        placeholder="例如 3200 3450 3600"
        clearable
        aria-label="手动录入同款价格"
      />
      <p v-if="prices === null" class="notice">
        请输入最多 100 个正数，保留两位以内小数，不用千位逗号或货币符号。
      </p>
      <button v-if="demo && !text" class="example" @click="fillExample">
        试填一组模拟价格
      </button>
    </template>
    <el-button
      v-if="adopt"
      type="primary"
      :disabled="!report.price || prices === null"
      @click="$emit('adopt', report.price)"
      >采纳此价格</el-button
    >
  </section>
</template>
<script setup>
import XianyuQuotes from "./XianyuQuotes.vue";
import { computed, ref } from "vue";
import { demo } from "../session";
import { estimate, parsePrices, money } from "../valuation";
const props = defineProps({ data: Object, title: String, adopt: Boolean });
defineEmits(["adopt"]);
const text = ref("");
function fillExample() {
  const base =
    props.data.samples?.campus?.[0] || props.data.suggestedPrice || 100;
  text.value = [0.86, 0.94, 1, 1.08, 1.15, 0.03]
    .map((f) => Math.max(0.01, Math.round(f * base * 100) / 100))
    .join(" ");
}
const prices = computed(() => parsePrices(text.value));
const report = computed(() =>
  estimate(
    props.data.suggestedPrice,
    props.data.samples,
    prices.value || [],
    props.data.market,
  ),
);
</script>
<style scoped>
.quote {
  margin-top: 20px;
  padding: 20px;
  border-radius: 18px;
  background: linear-gradient(125deg, #edf6ff, #f6f8fc);
  font-size: 14px;
  color: #222b39;
}
header,
.line {
  display: flex;
  justify-content: space-between;
  gap: 10px;
  align-items: center;
  flex-wrap: wrap;
}
header,
.example {
  color: #0562c7;
}
.quote h3 {
  font-size: 34px;
  margin: 6px 0;
  letter-spacing: -0.04em;
}
.caption {
  font-size: 13px;
  line-height: 1.6;
  color: #59677a;
  margin: 9px 0;
}
.line {
  padding: 10px 0;
  border-top: 1px solid #dbe4ef;
}
.manual {
  padding: 16px 0 0;
}
.notice {
  color: #a33c09;
  margin: 6px 0;
}
.example {
  font-size: 13px;
  display: block;
  margin-top: 10px;
}
.quote .el-button {
  margin-top: 16px;
  width: 100%;
}
</style>
