<template>
  <section class="market" aria-label="闲鱼在售行情">
    <div class="heading">
      <b>闲鱼在售行情</b>
      <span>{{ demo ? "模拟数据" : "DataXAPI" }}</span>
    </div>
    <form @submit.prevent="search">
      <input
        v-model="query"
        :disabled="loading"
        aria-label="闲鱼搜索型号"
        maxlength="80"
        placeholder="输入品牌、型号和规格"
      />
      <button type="submit" :disabled="loading || query.trim().length < 2">
        {{ loading ? "查询中…" : demo ? "查看示例" : "查询在售价" }}
      </button>
    </form>
    <div aria-live="polite">
      <p v-if="!result">
        {{
          demo
            ? "仅演示价格对比，不请求外部服务。"
            : "点击查询将把搜索词发送至 DataXAPI，请勿填写个人信息。"
        }}
      </p>
      <p v-else-if="result.notice">{{ result.notice }}</p>
      <template v-else>
        <div class="stats">
          <div>
            在售中位数<strong>{{ money(result.median) }}</strong>
          </div>
          <div>
            平均标价<strong>{{ money(result.mean) }}</strong>
          </div>
          <div>
            有效商品<strong>{{ result.items.length }} 件</strong>
          </div>
        </div>
        <p v-if="campus">
          校内在售中位数 {{ money(campus) }}，{{
            campus === result.median
              ? "与闲鱼样本相同"
              : (campus > result.median ? "比闲鱼样本高 " : "比闲鱼样本低 ") +
                money(Math.abs(campus - result.median))
          }}
        </p>
        <p>
          {{
            demo
              ? "模拟示例"
              : new Date(result.observedAt).toLocaleString("zh-CN") + " 查询"
          }}
          · 仅供比价，规格和成色可能不同，标价不代表成交价。
        </p>
        <component
          :is="item.url ? 'a' : 'div'"
          class="item"
          v-for="item in result.items.slice(0, expanded ? 20 : 3)"
          :key="item.id"
          :href="item.url"
          target="_blank"
          rel="noopener noreferrer"
        >
          <img
            v-if="item.image"
            :src="item.image"
            loading="lazy"
            referrerpolicy="no-referrer"
            alt=""
            @error="$event.target.hidden = true"
          />
          <span>{{ item.title }}</span><b
            >{{ money(item.price) }}{{ item.url ? " ↗" : "" }}</b
          >
        </component>
        <button
          v-if="result.items.length > 3"
          class="more"
          type="button"
          @click="expanded = !expanded"
        >
          {{ expanded ? "收起" : "查看全部 " + result.items.length + " 件" }}
        </button>
        <button
          v-if="adopt && result.items.length >= 3"
          class="more"
          type="button"
          @click="$emit('adopt', result.median)"
        >
          采用闲鱼中位数 {{ money(result.median) }}
        </button>
      </template>
    </div>
  </section>
</template>
<script setup>
import { ref, watch } from "vue";
import { demo } from "../session";
import { money } from "../valuation";
import { getXianyuQuotes } from "../api/ai";
const props = defineProps({
  title: String,
  campus: Number,
  adopt: Boolean,
  base: Number,
});
defineEmits(["adopt"]);
const loading = ref(false),
  result = ref(null),
  expanded = ref(false);
const query = ref((props.title || "").slice(0, 80));
watch(query, () => {
  result.value = null;
  expanded.value = false;
});
async function search() {
  const term = query.value.trim();
  if (loading.value || term.length < 2) return;
  loading.value = true;
  expanded.value = false;
  try {
    if (demo) {
      const median = Math.max(1, Math.round(props.base || props.campus || 100));
      const step = Math.floor(median * 0.08);
      result.value = {
        median,
        mean: median,
        items: [-1, 0, 1].map((n, i) => ({
          id: i,
          title: term + " · 模拟商品 " + (i + 1),
          price: median + n * step,
        })),
      };
    } else {
      result.value = (await getXianyuQuotes(term)).data;
    }
  } catch {
    result.value = { notice: "闲鱼查询失败，仍可使用校内估价。" };
  } finally {
    loading.value = false;
  }
}
</script>
<style scoped>
.market {
  margin: 16px 0;
  padding: 16px;
  background: #fff;
  border-radius: 16px;
  min-width: 0;
  container-type: inline-size;
}
.heading,
form,
.stats,
.item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}
.heading span,
p,
.stats {
  font-size: 12px;
  color: #59677a;
}
p {
  margin: 10px 0 0;
  line-height: 1.6;
}
form {
  margin-top: 12px;
  flex-wrap: wrap;
}
input {
  flex: 1 1 120px;
  min-width: 0;
  background: #f5f6f8;
  border: 1px solid #e8ebef;
  border-radius: 10px;
  padding: 10px;
  color: #1d1d1f;
}
button {
  cursor: pointer;
  color: #0066cc;
  font-size: 13px;
}
button:disabled {
  opacity: 0.55;
  cursor: default;
}
form button {
  background: #0071e3;
  color: white;
  padding: 10px 14px;
  border-radius: 24px;
}
.stats {
  margin-top: 16px;
  flex-wrap: wrap;
}
strong {
  display: block;
  font-size: 17px;
  color: #1d1d1f;
  margin-top: 4px;
}
.item {
  margin-top: 10px;
  padding-top: 10px;
  border-top: 1px solid #eee;
  font-size: 13px;
  color: inherit;
}
.item img {
  width: 44px;
  height: 44px;
  object-fit: cover;
  border-radius: 9px;
}
.item span {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow-wrap: anywhere;
}
.item b {
  white-space: nowrap;
}
.more {
  display: block;
  margin: 14px auto 0;
}
@container (max-width:240px) {
  .item {
    flex-wrap: wrap;
  }
  .item span {
    flex-basis: 60%;
  }
  .item b {
    margin-left: auto;
  }
}
</style>
