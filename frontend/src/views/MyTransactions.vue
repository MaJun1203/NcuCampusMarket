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
          v-if="row.productImages"
          :src="row.productImages.split(',')[0]"
          alt=""
        /><el-icon v-else size="32"><Goods /></el-icon>
      </div>
      <div class="order-copy">
        <p class="eyebrow">
          {{ row.sellerId === userId ? "我卖出的" : "我买到的" }} ·
          {{ reservationLabel(row) }}
        </p>
        <p v-if="row.meetupAt" class="meet">{{ meetupText(row) }}</p>
        <p v-if="reminder(row)" class="countdown">{{ reminder(row) }}</p>
        <p v-if="row.status === 'PENDING'" class="countdown">
          {{ countdown(row) }}
        </p>
        <h3>{{ row.productTitle || "商品 #" + row.productId }}</h3>
        <p class="muted">订单 #{{ row.id }} · {{ row.createTime }}</p>
      </div>
      <strong class="amount">{{
        row.productPrice == null ? "历史价格未记录" : "¥ " + row.productPrice
      }}</strong>
      <div class="actions">
        <el-button @click="showDetail(row)">查看详情</el-button>
        <template v-if="row.status === 'PENDING' && remaining(row) > 0">
          <template v-if="row.sellerId === userId">
            <el-button type="primary" @click="openMeetup(row)"
              >接受预约</el-button
            >
            <el-button
              text
              @click="updateStatus(row.id, 'CANCELLED', '确定拒绝这次预约？')"
              >拒绝预约</el-button
            >
          </template>
          <el-button v-else text @click="updateStatus(row.id, 'CANCELLED')"
            >取消预约</el-button
          >
        </template>
        <el-button
          v-if="
            row.sellerId === userId && ['ACCEPTED', 'PAID'].includes(row.status)
          "
          type="primary"
          @click="updateStatus(row.id, 'RECEIVED')"
          >确认收款</el-button
        >
        <el-button
          v-if="row.status === 'ACCEPTED'"
          text
          @click="updateStatus(row.id, 'CANCELLED')"
          >取消预约</el-button
        >
        <el-button
          v-if="row.buyerId === userId && row.status === 'RECEIVED'"
          type="primary"
          @click="updateStatus(row.id, 'COMPLETED')"
          >确认收货</el-button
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
    <el-dialog
      v-model="meeting"
      title="接受预约"
      width="min(420px,92vw)"
      append-to-body
    >
      <p class="muted">
        请先通过私聊与买家约好时间地点，选择方便双方验货的公共场所。
      </p>
      <el-form label-position="top" class="arrangement">
        <el-form-item label="面交时间"
          ><input type="datetime-local" v-model="slot" aria-label="面交时间"
        /></el-form-item>
        <el-form-item label="校区"
          ><el-select
            v-model="campus"
            filterable
            allow-create
            default-first-option
            placeholder="选择或输入校区"
            ><el-option
              v-for="c in ['前湖校区', '青山湖校区', '东湖校区']"
              :value="c"
              :key="c" /></el-select
        ></el-form-item>
        <el-form-item label="具体地点"
          ><el-input
            v-model="place"
            maxlength="80"
            placeholder="例如 图书馆正门"
        /></el-form-item>
      </el-form>
      <template #footer
        ><el-button @click="meeting = false">暂不接受</el-button
        ><el-button type="primary" :loading="saving" @click="accept"
          >确认安排</el-button
        ></template
      >
    </el-dialog>
    <el-dialog v-model="detailVisible" title="交易详情" width="min(550px,94vw)">
      <div v-if="detailLoading" class="muted">正在加载…</div>
      <div v-else-if="detail" class="receipt">
        <p class="eyebrow">
          订单 #{{ detail.id }} · {{ detail.myRole }} ·
          {{ reservationLabel(detail) }}
        </p>
        <p v-if="detail.meetupAt" class="meet">{{ meetupText(detail) }}</p>
        <p v-if="reminder(detail)" class="countdown">{{ reminder(detail) }}</p>
        <p v-if="detail.status === 'PENDING'" class="countdown">
          {{ countdown(detail) }}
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
            <strong class="amount">{{
              detail.productPrice == null
                ? "历史价格未记录"
                : "¥ " + detail.productPrice
            }}</strong>
            <s v-if="detail.productOriginalPrice"
              >¥ {{ detail.productOriginalPrice }}</s
            >
          </div>
        </div>
        <p>{{ detail.productDescription }}</p>
        <div class="person">
          <div>
            <b>卖家 · {{ detail.sellerNickname }}</b>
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
import { ref, reactive, onMounted, onUnmounted } from "vue";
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
import { reservationLabel, meetupText } from "../reservations";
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

const clock = ref(Date.now());
let timer,
  nextRefresh = 0,
  refreshing = false;
function timed(row) {
  if (row.meetupAt)
    row.localMeeting =
      Date.now() +
      (row.meetupAt - (row.serverTime ?? Date.now() / 1000)) * 1000;
  if (row.status !== "PENDING") return row;
  const now = Date.now();
  return {
    ...row,
    localDeadline:
      row.serverTime == null
        ? row.reservationDeadline * 1000
        : now + (row.reservationDeadline - row.serverTime) * 1000,
  };
}
function remaining(row) {
  return Math.max(0, Math.ceil((row.localDeadline - clock.value) / 1000));
}
function countdown(row) {
  const seconds = remaining(row);
  if (!seconds) return "确认时间已到，正在更新预约";
  const pad = (n) => String(n).padStart(2, "0");
  return (
    "卖家确认剩余 " +
    [Math.floor(seconds / 3600), Math.floor(seconds / 60) % 60, seconds % 60]
      .map(pad)
      .join(":") +
    " · 超时自动取消"
  );
}
function reminder(row) {
  if (row.status === "PAID")
    return "旧订单由买家标记过付款，请卖家先核实实际到账。";
  if (row.status === "RECEIVED")
    return row.buyerId === userId
      ? "卖家已确认收款，请在拿到商品后确认收货。"
      : "已确认收款，等待买家确认收货。";
  if (row.status === "ACCEPTED" && clock.value >= row.localMeeting)
    return "已到面交时间，请联系对方并核对交接结果。";
  return "";
}
let nextPoll = Date.now() + 30000;
async function tick() {
  clock.value = Date.now();
  if (refreshing || loading.value || clock.value < nextRefresh) return;
  const expired = (t) => t.status === "PENDING" && !remaining(t);
  const opened = detailVisible.value && detail.value && expired(detail.value);
  const poll = clock.value >= nextPoll && !document.hidden;
  if (!poll && !opened && !transactions.value.some(expired)) return;
  if (poll) nextPoll = clock.value + 30000;
  nextRefresh = clock.value + 5000;
  refreshing = true;
  try {
    await fetchData(true);
    if (
      (opened || poll) &&
      detailVisible.value &&
      detail.value &&
      !showRatingDialog.value
    ) {
      const id = detail.value.id;
      const { data } = await getTransactionDetail(id);
      if (detail.value?.id === id) detail.value = timed(data);
    }
  } catch {
  } finally {
    refreshing = false;
  }
}
onMounted(() => {
  fetchData();
  timer = setInterval(tick, 1000);
});
onUnmounted(() => clearInterval(timer));

let requestVersion = 0;
async function fetchData(silent = false) {
  const version = ++requestVersion;
  if (silent !== true) loading.value = true;
  try {
    const res = await getMyTransactions({ page: currentPage.value, pageSize });
    if (version !== requestVersion) return;
    clock.value = Date.now();
    transactions.value = (res.data?.records || []).map(timed);
    total.value = res.data?.total || 0;
  } catch (e) {
  } finally {
    if (version === requestVersion) loading.value = false;
  }
}

const meeting = ref(false),
  slot = ref(""),
  campus = ref(""),
  place = ref(""),
  saving = ref(false);
let meetingId;
function openMeetup(row) {
  meetingId = row.id;
  slot.value = campus.value = place.value = "";
  meeting.value = true;
}
async function accept() {
  const meetupAt = Math.floor(new Date(slot.value).getTime() / 1000);
  if (
    !Number.isFinite(meetupAt) ||
    meetupAt <= Date.now() / 1000 ||
    !campus.value.trim() ||
    !place.value.trim()
  )
    return ElMessage.warning("请选择未来的面交时间并填写校区、地点");
  const meetupPlace = campus.value.trim() + " · " + place.value.trim();
  if (meetupPlace.length > 120) return ElMessage.warning("地点过长");
  saving.value = true;
  try {
    await updateTransactionStatus(meetingId, "ACCEPTED", {
      meetupAt,
      meetupPlace,
    });
    meeting.value = false;
    window.dispatchEvent(new Event("campus:read"));
    ElMessage.success("预约已接受，面交安排已同步给买家");
  } catch {
  } finally {
    saving.value = false;
    await fetchData(true);
  }
}
async function showDetail(row) {
  detail.value = null;
  detailVisible.value = true;
  detailLoading.value = true;
  try {
    const res = await getTransactionDetail(row.id);
    detail.value = timed(res.data);
  } catch (e) {
    ElMessage.error("加载交易详情失败");
  } finally {
    detailLoading.value = false;
  }
}

async function updateStatus(id, status, message) {
  const messages = {
    RECEIVED:
      "请先核对实际到账并完成当面交接。确认收款后将无法取消预约，是否继续？",
    COMPLETED: "确定要确认收货吗？",
    CANCELLED: "确认双方尚未线下结算并取消这次预约？",
  };
  try {
    await ElMessageBox.confirm(
      message || messages[status] || "确定执行此操作吗？",
      "操作确认",
      { confirmButtonText: "确定", cancelButtonText: "取消" },
    );
    await updateTransactionStatus(id, status);
    window.dispatchEvent(new Event("campus:read"));
    ElMessage.success("操作成功");
    await fetchData();
  } catch (e) {
    if (e instanceof Error) await fetchData(true);
  }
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
  try {
    const { data } = await getOrCreateConversation({
      transactionId: detail.value.id,
    });
    router.push({ path: "/messages", query: { chat: data.conversationId } });
  } catch (e) {
    console.error("Contact error:", e);
    ElMessage.error("联系失败，请稍后重试");
    return;
  }
}
</script>
<style scoped>
.countdown {
  color: #a44a12;
  font-size: 13px;
  font-weight: 600;
  margin: 6px 0;
}
.meet {
  overflow-wrap: anywhere;
  line-height: 1.6;
  margin: 6px 0;
  color: #235078;
}
.arrangement {
  margin-top: 20px;
}
.arrangement input {
  width: 100%;
  border: 1px solid #d3d8df;
  border-radius: 10px;
  padding: 10px;
  font: inherit;
  background: white;
  color: #1d1d1f;
}
.order .actions {
  flex-wrap: wrap;
}
</style>
