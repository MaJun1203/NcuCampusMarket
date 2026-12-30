<template>
  <section class="workspace item-page" v-loading="loading">
    <header class="page-heading">
      <button class="back-link" @click="router.back()">
        <el-icon><ArrowLeft /></el-icon> 返回
      </button>
      <router-link to="/home#market">浏览市集 ›</router-link>
    </header>
    <template v-if="product">
      <div class="item-layout">
        <div class="gallery">
          <el-image
            v-if="photos.length"
            :src="photos[selected]"
            :preview-src-list="photos"
            :initial-index="selected"
            fit="contain"
            preview-teleported
          /><el-icon v-else size="70"><Picture /></el-icon>
          <div class="thumbs" v-if="photos.length > 1">
            <button
              v-for="(url, i) in photos"
              :key="i"
              :aria-pressed="selected === i"
              @click="selected = i"
            >
              <img :src="url" :alt="'商品图片 ' + (i + 1)" />
            </button>
          </div>
        </div>
        <article class="surface item-summary">
          <p class="eyebrow">
            {{ product.categoryName }} · {{ product.condition || "成色未说明" }}
          </p>
          <h1>{{ product.title }}</h1>
          <p class="muted">
            {{ product.createTime?.slice(0, 10) }} 发布 ·
            {{ product.viewCount }} 次浏览
          </p>
          <div class="pricing">
            <strong>¥ {{ product.price }}</strong>
            <s v-if="product.originalPrice">¥ {{ product.originalPrice }}</s>
            <button @click="checkPriceSuggestion">AI 估价</button>
          </div>
          <PriceReport
            v-if="priceSuggestion"
            :data="priceSuggestion"
            :title="product.title"
          />
          <p class="description">{{ product.description || "暂无描述" }}</p>
          <router-link
            v-if="product.seller"
            class="person"
            :to="'/seller/' + product.seller.id"
          >
            <span class="monogram">{{
              product.seller.nickname?.[0] || "卖"
            }}</span>
            <div>
              <b>{{ product.seller.nickname || product.seller.username }}</b>
              <el-tag
                v-if="product.seller.campusVerified"
                size="small"
                type="success"
                >校园邮箱已认证</el-tag
              >
              <p class="muted">
                {{
                  sellerStats?.count
                    ? sellerStats.avgScore +
                      " 分 · " +
                      sellerStats.count +
                      " 条评价"
                    : "暂无评价"
                }}
              </p>
            </div>
            <span>卖家主页 ›</span></router-link
          >
          <p v-if="product.status === 'RESERVED'" class="eyebrow">
            已预约 · 暂不可购买
          </p>
          <p v-if="product.status === 'SOLD'" class="eyebrow">
            已出售 {{ product.buyerNickname }}
          </p>
          <p v-if="product.status === 'TAKEN_DOWN'">已下架</p>
          <p v-if="product.status === 'BLOCKED'">管理员已下架此商品</p>
          <div v-else class="actions detail-actions">
            <router-link v-if="!userStore.isLoggedIn" class="pill" to="/login"
              >登录后交易</router-link
            >
            <router-link
              v-else-if="own && product.status === 'RESERVED'"
              to="/my/transactions"
              class="pill"
              >查看预约</router-link
            >
            <router-link
              v-else-if="own"
              :to="'/publish?edit=' + product.id"
              class="pill"
              >编辑商品</router-link
            >
            <template v-else
              ><el-button
                v-if="product.status === 'SELLING'"
                type="primary"
                size="large"
                @click="handleBuy"
                >预约购买</el-button
              >
              <el-button size="large" @click="handleFavorite">{{
                product.favorited ? "已收藏" : "收藏"
              }}</el-button>
              <el-button text @click="showReport = true"
                >举报</el-button
              ></template
            >
          </div>
        </article>
      </div>
      <article class="surface discussion">
        <h3>留言与咨询 · {{ messageTotal }}</h3>
        <div class="message-area">
          <el-input
            v-if="userStore.isLoggedIn"
            v-model="newMessage"
            type="textarea"
            :rows="3"
            placeholder="输入留言内容..."
          />
          <el-button
            v-if="userStore.isLoggedIn"
            type="primary"
            size="small"
            style="margin-top: 10px"
            @click="sendMessage"
            >发送留言</el-button
          >
          <div v-for="msg in messages" :key="msg.id" class="message-item">
            <div
              style="
                display: flex;
                align-items: center;
                gap: 8px;
                margin-bottom: 4px;
              "
            >
              <el-avatar :size="28" icon="UserFilled" style="flex-shrink: 0" />
              <strong>{{ msg.userNickname || "用户" + msg.userId }}</strong>
              <el-tag
                v-if="msg.seller"
                size="small"
                type="warning"
                style="height: 20px; line-height: 18px"
                >卖家</el-tag
              >
              <span
                style="color: #909399; font-size: 12px; margin-left: auto"
                >{{ msg.createTime }}</span
              >
            </div>
            <p style="margin: 0 0 0 36px; white-space: pre-wrap">
              {{ msg.content }}
            </p>
            <div
              v-if="msg.parentId"
              style="
                margin: 4px 0 0 36px;
                padding: 6px 10px;
                background: #f5f5f7;
                border-radius: 6px;
                font-size: 13px;
                color: #909399;
              "
            >
              回复 @{{ replyNickname(msg.parentId) }}
            </div>
            <!-- Reply/Delete buttons for seller -->
            <div
              v-if="
                userStore.isLoggedIn &&
                product?.seller?.id === userStore.userInfo?.id &&
                !replyTo[msg.id]
              "
              style="
                margin-top: 4px;
                margin-left: 36px;
                display: flex;
                gap: 8px;
              "
            >
              <el-button
                size="small"
                text
                type="primary"
                @click="startReply(msg)"
                >回复</el-button
              >
              <el-button
                size="small"
                text
                type="danger"
                @click="handleDeleteMessage(msg.id)"
                >删除</el-button
              >
            </div>
            <!-- Reply input -->
            <div
              v-if="replyTo[msg.id]"
              style="margin: 8px 0 0 36px; display: flex; gap: 8px"
            >
              <el-input
                v-model="replyContent[msg.id]"
                size="small"
                placeholder="输入回复内容..."
                @keyup.enter="sendReply(msg.id)"
              />
              <el-button size="small" type="primary" @click="sendReply(msg.id)"
                >发送</el-button
              >
              <el-button size="small" @click="cancelReply(msg.id)"
                >取消</el-button
              >
            </div>
          </div>
          <el-empty v-if="messages.length === 0" description="暂无留言" />
        </div></article
    ></template>
    <el-empty
      v-else-if="!loading"
      description="暂时无法查看这件商品"
    /><!-- Report Dialog -->
    <el-dialog v-model="showReport" title="举报商品" width="400px">
      <el-form :model="reportForm">
        <el-form-item label="举报原因">
          <el-select
            v-model="reportForm.reason"
            placeholder="请选择举报原因"
            style="width: 100%"
          >
            <el-option label="虚假信息" value="虚假信息" />
            <el-option label="违规商品" value="违规商品" />
            <el-option label="价格欺诈" value="价格欺诈" />
            <el-option label="其他" value="其他" />
          </el-select>
        </el-form-item>
        <el-form-item label="补充说明">
          <el-input
            v-model="reportForm.description"
            type="textarea"
            :rows="3"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showReport = false">取消</el-button>
        <el-button type="primary" @click="submitReport">提交举报</el-button>
      </template>
    </el-dialog>
  </section>
  <CampusBinding ref="campusBinding" />
</template>
<script setup>
import CampusBinding from "../components/CampusBinding.vue";
const campusBinding = ref(null);
import PriceReport from "../components/PriceReport.vue";
import { ref, onMounted, computed } from "vue";
import { useRoute, useRouter } from "vue-router";
import { ElMessage, ElMessageBox } from "element-plus";
import { useUserStore } from "../stores/user";
import { getProductDetail } from "../api/product";
import { addFavorite, removeFavorite } from "../api/favorite";
import { getProductMessages, sendMessage as sendMsg } from "../api/message";
import { createTransaction } from "../api/transaction";
import { getSellerRatings } from "../api/rating";
import { submitReport as submitReportApi } from "../api/report";
import { deleteMessage } from "../api/message";
import { getPriceSuggestion } from "../api/ai";

const route = useRoute();
const router = useRouter();
const userStore = useUserStore();
const product = ref(null);
const loading = ref(true);
const messages = ref([]);
const messageTotal = ref(0);
const newMessage = ref("");
const replyTo = ref({});
const replyContent = ref({});
const showReport = ref(false);
const priceSuggestion = ref(null);
const reportForm = ref({ reason: "", description: "" });
const sellerStats = ref(null);

const photos = computed(
  () => product.value?.images?.split(",").filter(Boolean) || [],
);
const selected = ref(0);
const own = computed(
  () =>
    userStore.isLoggedIn &&
    product.value?.seller?.id === userStore.userInfo?.id,
);
onMounted(async () => {
  await loadProduct();
  await loadMessages();
});

async function loadProduct() {
  try {
    const res = await getProductDetail(route.params.id);
    product.value = res.data;
    loadSellerStats(res.data.seller?.id);
  } catch (e) {
    ElMessage.error("加载失败");
  } finally {
    loading.value = false;
  }
}

async function loadSellerStats(sellerId) {
  if (!sellerId) return;
  try {
    const res = await getSellerRatings(sellerId);
    sellerStats.value = res.data;
  } catch (e) {}
}

async function loadMessages() {
  try {
    const res = await getProductMessages(route.params.id, {
      page: 1,
      pageSize: 50,
    });
    messages.value = res.data?.records || [];
    messageTotal.value = res.data?.total || 0;
  } catch (e) {}
}

function startReply(msg) {
  replyTo.value[msg.id] = true;
  replyContent.value[msg.id] = "";
}

function cancelReply(msgId) {
  delete replyTo.value[msgId];
  delete replyContent.value[msgId];
}

function replyNickname(parentId) {
  const parent = messages.value.find((m) => m.id === parentId);
  return parent ? parent.userNickname || "用户" + parent.userId : "未知";
}

async function sendReply(parentId) {
  const content = replyContent.value[parentId];
  if (!content || !content.trim()) return;
  try {
    await sendMsg({
      productId: route.params.id,
      content: content,
      parentId: parentId,
    });
    ElMessage.success("回复成功");
    delete replyTo.value[parentId];
    delete replyContent.value[parentId];
    await loadMessages();
  } catch (e) {}
}

async function handleDeleteMessage(msgId) {
  try {
    await ElMessageBox.confirm("确定要删除此留言吗？", "删除确认", {
      confirmButtonText: "确定",
      cancelButtonText: "取消",
    });
    await deleteMessage(msgId);
    ElMessage.success("留言已删除");
    await loadMessages();
  } catch (e) {}
}

async function handleBuy() {
  try {
    const target = route.params.id;
    if (
      !(await campusBinding.value.ensure("购买")) ||
      target !== route.params.id
    )
      return;
    await ElMessageBox.confirm(
      "预约后商品将为你保留，请私聊卖家约好时间和地点。卖家未在时限内接受，预约将自动取消。请当面验货，线下付款。",
      "确认预约",
      {
        confirmButtonText: "确定",
        cancelButtonText: "取消",
      },
    );
    if (target !== route.params.id) return;
    await createTransaction(target);
    ElMessage.success("预约已提交，请在「我的交易」联系卖家");
    await loadProduct();
  } catch (e) {
    if (e !== "cancel") ElMessage.error(e?.message || "预约失败");
  }
}

async function handleFavorite() {
  try {
    if (product.value.favorited) {
      await removeFavorite(product.value.id);
      product.value.favorited = false;
      ElMessage.success("已取消收藏");
    } else {
      await addFavorite(product.value.id);
      product.value.favorited = true;
      ElMessage.success("收藏成功");
    }
  } catch (e) {}
}

async function sendMessage() {
  if (!newMessage.value.trim()) return;
  try {
    await sendMsg({
      productId: route.params.id,
      content: newMessage.value,
      parentId: null,
    });
    ElMessage.success("发送成功");
    newMessage.value = "";
    await loadMessages();
  } catch (e) {}
}

async function checkPriceSuggestion() {
  try {
    const res = await getPriceSuggestion({
      category: product.value.categoryName,
      condition: product.value.condition,
      title: product.value.title,
      excludeId: product.value.id,
      originalPrice: product.value.originalPrice,
    });
    priceSuggestion.value = res.data;
  } catch (e) {}
}

async function submitReport() {
  if (!reportForm.value.reason) return ElMessage.warning("请选择举报原因");
  try {
    await submitReportApi({ productId: product.value.id, ...reportForm.value });
    ElMessage.success("举报已提交，我们会尽快处理");
    showReport.value = false;
  } catch (e) {}
}
</script>
