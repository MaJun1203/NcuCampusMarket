<template>
  <section class="workspace assistant">
    <header>
      <div class="spark">
        <el-icon size="32"><MagicStick /></el-icon>
      </div>
      <h2>AI 助手</h2>
      <div class="segments">
        <button
          v-for="(name, i) in ['智能客服', '风险检测', '闲置估价']"
          :key="name"
          @click="tool = i"
          :aria-pressed="tool === i"
        >
          {{ name }}
        </button>
      </div>
    </header>
    <section class="surface" v-show="tool === 0">
      <div class="bubbles" ref="chatBox" aria-live="polite">
        <div
          v-for="(msg, i) in chatMessages"
          :key="i"
          :class="{ mine: msg.role === 'user' }"
        >
          <p>{{ msg.content }}</p>
        </div>
        <p class="muted" v-if="chatLoading">正在回复…</p>
      </div>
      <div class="actions">
        <button
          v-for="q in ['如何发布商品', '交易注意事项', '怎么收藏商品']"
          :key="q"
          :disabled="chatLoading"
          @click="askQuick(q)"
        >
          {{ q }}
        </button>
      </div>
      <div class="compose">
        <el-input
          v-model="chatQuestion"
          placeholder="想了解什么？"
          @keyup.enter="handleAsk"
        /><el-button type="primary" :loading="chatLoading" @click="handleAsk"
          >发送</el-button
        >
      </div>
    </section>
    <section class="surface tool" v-show="tool === 1">
      <h3>检查商品信息</h3>
      <p class="muted">填写标题、描述和拟定售价，查看潜在的交易风险。</p>
      <el-input
        v-model="riskTitle"
        placeholder="输入商品标题"
        style="margin-bottom: 10px"
      />
      <el-input
        v-model="riskDesc"
        type="textarea"
        :rows="3"
        placeholder="输入商品描述"
        style="margin-bottom: 10px"
      />
      <el-input-number
        v-model="riskPrice"
        :precision="2"
        :min="0"
        placeholder="价格"
      />
      <el-button
        type="primary"
        :loading="riskLoading"
        @click="handleRiskCheck"
        style="margin-left: 10px"
        >检测风险</el-button
      >
      <el-alert
        v-if="riskResult"
        :title="'风险等级: ' + riskResult.riskLevel"
        :type="riskResult.riskLevel === '低风险' ? 'success' : 'warning'"
        show-icon
        style="margin-top: 10px"
      >
        <template #default>
          <div v-for="(w, i) in riskResult.warnings" :key="i">- {{ w }}</div>
          <div style="margin-top: 5px">
            <strong>建议</strong>{{ riskResult.suggestion }}
          </div>
        </template>
      </el-alert>
    </section>
    <section class="surface tool" v-show="tool === 2">
      <h3>这件闲置值多少？</h3>
      <p class="muted">
        填写型号、分类和成色，匹配校内同款。原价用于样本不足时估算。
      </p>
      <el-input
        v-model="priceTitle"
        maxlength="120"
        placeholder="商品标题或型号，如 MacBook Air M2"
        clearable
        style="margin-bottom: 10px"
      />
      <el-select
        v-model="priceCategory"
        placeholder="选择分类"
        style="width: 100%; margin-bottom: 10px"
      >
        <el-option
          v-for="c in categories"
          :key="c.id"
          :label="c.name"
          :value="c.name"
        />
      </el-select>
      <el-select
        v-model="priceCondition"
        placeholder="选择成色"
        style="width: 100%; margin-bottom: 10px"
      >
        <el-option label="全新" value="全新" />
        <el-option label="几乎全新" value="几乎全新" />
        <el-option label="轻微使用痕迹" value="轻微使用痕迹" />
        <el-option label="明显使用痕迹" value="明显使用痕迹" />
        <el-option label="其他" value="其他" />
      </el-select>
      <el-input-number
        v-model="priceOriginal"
        :precision="2"
        :min="0"
        placeholder="购买时的价格"
        style="width: 200px"
      />
      <el-button
        type="primary"
        :loading="priceLoading"
        @click="handlePriceCheck"
        style="margin-left: 10px"
        >获取估价</el-button
      >
      <PriceReport
        v-if="priceSuggestion"
        :data="priceSuggestion"
        :title="priceTitle"
      />
    </section>
  </section>
</template>
<script setup>
import PriceReport from "../components/PriceReport.vue";
import { watch, ref, nextTick, onMounted } from "vue";
import { ElMessage } from "element-plus";
import { getCategoryList } from "../api/category";
import { customerService, riskCheck, getPriceSuggestion } from "../api/ai";

const tool = ref(0);
const chatBox = ref(null);
const chatMessages = ref([
  {
    role: "ai",
    content: "您好！我是Ncu校集的AI助手，请问有什么可以帮助您的？",
  },
]);
const chatQuestion = ref("");
const chatLoading = ref(false);

const riskTitle = ref("");
const riskDesc = ref("");
const riskPrice = ref(0);
const riskLoading = ref(false);
const riskResult = ref(null);

const categories = ref([]);
const priceCategory = ref("");
const priceCondition = ref("");
const priceTitle = ref("");
const priceOriginal = ref(null);
const priceLoading = ref(false);
const priceSuggestion = ref(null);
let version = 0;
watch([priceTitle, priceCategory, priceCondition, priceOriginal], () => {
  version++;
  priceSuggestion.value = null;
});

onMounted(async () => {
  try {
    const res = await getCategoryList();
    categories.value = res.data || [];
  } catch (e) {}
});

async function handleAsk() {
  if (chatLoading.value || !chatQuestion.value.trim()) return;
  const q = chatQuestion.value;
  chatMessages.value.push({ role: "user", content: q });
  chatQuestion.value = "";
  chatLoading.value = true;
  try {
    const res = await customerService(q);
    chatMessages.value.push({ role: "ai", content: res.data.answer });
    await nextTick();
    if (chatBox.value) chatBox.value.scrollTop = chatBox.value.scrollHeight;
  } catch (e) {
    chatMessages.value.push({ role: "ai", content: "抱歉，AI服务暂时不可用" });
  } finally {
    chatLoading.value = false;
  }
}

function askQuick(q) {
  chatQuestion.value = q;
  handleAsk();
}

async function handleRiskCheck() {
  riskLoading.value = true;
  try {
    const res = await riskCheck({
      title: riskTitle.value,
      description: riskDesc.value,
      price: riskPrice.value,
    });
    riskResult.value = res.data;
  } catch (e) {
  } finally {
    riskLoading.value = false;
  }
}

async function handlePriceCheck() {
  if (!priceCondition.value || !priceCategory.value)
    return ElMessage.warning("请选择分类和成色");
  if (priceTitle.value.trim().length < 2 && !priceOriginal.value)
    return ElMessage.warning("请填写商品型号或购入原价");
  const id = ++version;
  priceSuggestion.value = null;
  priceLoading.value = true;
  try {
    const res = await getPriceSuggestion({
      title: priceTitle.value.trim(),
      category: priceCategory.value,
      condition: priceCondition.value,
      originalPrice: priceOriginal.value,
    });
    if (version === id) priceSuggestion.value = res.data;
  } catch (e) {
  } finally {
    priceLoading.value = false;
  }
}
</script>
