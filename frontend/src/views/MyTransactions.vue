<template>
  <section class="workspace orders" v-loading="loading">
    <header class="page-heading">
      <h2>
        我的交易 <small>{{ total }}</small>
      </h2>
      <router-link to="/messages">消息中心 ›</router-link>
    </header>
    <article class="surface order" v-for="row in transactions" :key="row.id">
      <div class="order-art">
        <img
          v-if="row.info?.productImages"
          :src="row.info.productImages.split(',')[0]"
          alt=""
        /><el-icon v-else size="32"><Goods /></el-icon>
      </div>
      <div class="order-copy">
        <p class="eyebrow">
          {{ row.sellerId === userId ? "我卖出的" : "我买到的" }} ·
          {{ txStatusText(row.status) }}
        </p>
        <h3>{{ row.info?.productTitle || "商品 #" + row.productId }}</h3>
        <p class="muted">订单 #{{ row.id }} · {{ row.createTime }}</p>
      </div>
      <strong v-if="row.info" class="amount"
        >¥ {{ row.info.productPrice }}</strong
      >
      <div class="actions">
        <el-button @click="showDetail(row)">查看详情</el-button>
        <el-button
          v-if="row.status === 'PENDING'"
          type="primary"
          @click="updateStatus(row.id, 'PAID')"
          >标记付款</el-button
        >
        <el-button
          v-if="row.status === 'PAID'"
          type="primary"
          @click="updateStatus(row.id, 'COMPLETED')"
          >确认收货</el-button
        >
        <el-button
          v-if="row.status === 'PENDING'"
          text
          @click="updateStatus(row.id, 'CANCELLED')"
          >取消交易</el-button
        >
      </div>
    </article>
    <el-empty v-if="!loading && !total" description="暂无交易" /><el-pagination
      v-if="total > pageSize"
      background
      layout="prev,pager,next"
      :total="total"
      :page-size="pageSize"
      v-model:current-page="currentPage"
      @current-change="fetchData"
    />
    <el-dialog v-model="detailVisible" title="交易详情" width="550px">
      <div v-if="detailLoading" class="muted">正在加载…</div>
      <div v-else-if="detail" class="receipt">
        <p class="eyebrow">
          订单 #{{ detail.id }} · {{ detail.myRole }} ·
          {{ txStatusText(detail.status) }}
        </p>
        <p class="muted">{{ detail.createTime }}</p>
        <div class="person">
          <img
            v-if="detail.productImages"
            :src="detail.productImages.split(',')[0]"
            alt=""
          />
          <div>
            <h3>{{ detail.productTitle }}</h3>
            <p>
              {{ detail.productCategoryName }} · {{ detail.productCondition }}
            </p>
            <strong class="amount">¥ {{ detail.productPrice }}</strong>
            <s v-if="detail.productOriginalPrice"
              >¥ {{ detail.productOriginalPrice }}</s
            >
          </div>
        </div>
        <p>{{ detail.productDescription }}</p>
        <div class="person">
          <div>
            <b>卖家 · {{ detail.sellerNickname }}</b>
            <p>{{ detail.sellerPhone }}</p>
          </div>
          <el-button type="primary" plain @click="contactSeller">{{
            detail.myRole === "买家" ? "联系卖家" : "联系买家"
          }}</el-button>
        </div>
      </div>
      <template
        #footer
        v-if="
          detail && detail.status === 'COMPLETED' && detail.myRole === '买家'
        "
      >
        <div
          v-if="detail.myRatingId"
          style="display: flex; align-items: center; gap: 10px"
        >
          <span style="font-size: 13px; color: #909399"
            >已评价：{{ detail.myRating }}分</span
          >
          <el-button type="primary" @click="openRating">修改评价</el-button>
        </div>
        <el-button v-else type="primary" @click="openRating"
          >评价卖家</el-button
        >
      </template>
    </el-dialog>

    <!-- Rating Dialog -->
    <el-dialog
      v-model="showRatingDialog"
      :title="detail?.myRatingId ? '修改评价' : '评价卖家'"
      width="400px"
      :destroy-on-close="true"
    >
      <div style="text-align: center; padding: 10px">
        <div style="margin-bottom: 12px; font-size: 15px; color: #606266">
          给卖家打分
        </div>
        <el-rate
          v-model="ratingForm.score"
          :colors="['#e6a23c', '#e6a23c', '#e6a23c']"
          style="margin-bottom: 16px"
        />
        <el-input
          v-model="ratingForm.content"
          type="textarea"
          :rows="3"
          placeholder="写点评价内容（可选）..."
        />
      </div>
      <template #footer>
        <el-button @click="handleCloseRating">取消</el-button>
        <el-button type="primary" @click="submitRating">提交评价</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<script setup>
import { ref, reactive, onMounted } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import { Loading } from "@element-plus/icons-vue";
import { useRouter } from "vue-router";
import { getOrCreateConversation } from "../api/chat";
import { useUserStore } from "../stores/user";
import {
  getMyTransactions,
  getTransactionDetail,
  updateTransactionStatus,
} from "../api/transaction";
import { createRating, updateRating } from "../api/rating";

const userStore = useUserStore();
const userId = userStore.userInfo?.id;
const router = useRouter();
const transactions = ref([]);
const loading = ref(false);
const total = ref(0);
const currentPage = ref(1);
const pageSize = 12;

const detailVisible = ref(false);
const detailLoading = ref(false);
const detail = ref(null);
const showRatingDialog = ref(false);
const ratingForm = reactive({
  sellerId: null,
  transactionId: null,
  score: 5,
  content: "",
});

onMounted(() => fetchData());

async function fetchData() {
  loading.value = true;
  try {
    const res = await getMyTransactions({ page: currentPage.value, pageSize });
    transactions.value = res.data?.records || [];
    // List responses only contain transaction IDs and status.
    for (const row of transactions.value) {
      getTransactionDetail(row.id)
        .then(({ data }) => {
          row.info = data;
        })
        .catch(() => {});
    }
    total.value = res.data?.total || 0;
  } catch (e) {
  } finally {
    loading.value = false;
  }
}

function txStatusText(s) {
  return (
    {
      PENDING: "待付款",
      PAID: "已付款",
      COMPLETED: "已完成",
      CANCELLED: "已取消",
    }[s] || s
  );
}
function txStatusType(s) {
  return (
    {
      PENDING: "warning",
      PAID: "primary",
      COMPLETED: "success",
      CANCELLED: "info",
    }[s] || "info"
  );
}

async function showDetail(row) {
  detail.value = null;
  detailVisible.value = true;
  detailLoading.value = true;
  try {
    const res = await getTransactionDetail(row.id);
    detail.value = res.data;
  } catch (e) {
    ElMessage.error("加载交易详情失败");
  } finally {
    detailLoading.value = false;
  }
}

async function updateStatus(id, status) {
  const messages = {
    PAID: "确定要标记为已付款吗？",
    COMPLETED: "确定要确认收货吗？",
    CANCELLED: "确定要取消交易吗？",
  };
  try {
    await ElMessageBox.confirm(
      messages[status] || "确定执行此操作吗？",
      "操作确认",
      { confirmButtonText: "确定", cancelButtonText: "取消" },
    );
    await updateTransactionStatus(id, status);
    ElMessage.success("操作成功");
    await fetchData();
  } catch (e) {}
}

function openRating() {
  if (!detail.value) return;
  if (detail.value.myRatingId) {
    Object.assign(ratingForm, {
      sellerId: detail.value.sellerId,
      transactionId: detail.value.id,
      score: detail.value.myRating,
      content: detail.value.myRatingContent || "",
    });
  } else {
    Object.assign(ratingForm, {
      sellerId: detail.value.sellerId,
      transactionId: detail.value.id,
      score: 5,
      content: "",
    });
  }
  showRatingDialog.value = true;
}

function handleCloseRating() {
  showRatingDialog.value = false;
}

async function submitRating() {
  try {
    if (detail.value?.myRatingId) {
      await updateRating(detail.value.myRatingId, {
        score: ratingForm.score,
        content: ratingForm.content,
      });
    } else {
      await createRating({
        sellerId: ratingForm.sellerId,
        transactionId: ratingForm.transactionId,
        score: ratingForm.score,
        content: ratingForm.content,
      });
    }
    ElMessage.success("评价成功");
    showRatingDialog.value = false;
    // Reload detail
    if (detail.value?.id) {
      const res = await getTransactionDetail(detail.value.id);
      detail.value = res.data;
    }
  } catch (e) {
    ElMessage.error(e?.response?.data?.message || "评价失败");
  }
}

async function contactSeller() {
  if (!detail.value) return;
  const otherId =
    detail.value.myRole === "卖家"
      ? detail.value.buyerId
      : detail.value.sellerId;
  if (!otherId) {
    ElMessage.error("无法获取对方信息");
    return;
  }
  try {
    const { data } = await getOrCreateConversation({
      sellerId: otherId,
      productId: detail.value.productId,
    });
    router.push({ path: "/messages", query: { chat: data.conversationId } });
  } catch (e) {
    console.error("Contact error:", e);
    ElMessage.error("联系失败，请稍后重试");
    return;
  }
}
</script>
