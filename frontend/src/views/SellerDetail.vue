<template>
  <section class="workspace seller" v-loading="loadingSeller">
    <header class="identity" v-if="seller">
      <span class="monogram">{{ seller.nickname?.[0] || "卖" }}</span>
      <div>
        <h2>{{ seller.nickname || seller.username }}</h2>
        <el-tag v-if="seller.campusVerified" size="small" type="success"
          >校园邮箱已认证</el-tag
        >
        <p class="muted">{{ seller.createTime?.slice(0, 10) }} 加入校集</p>
      </div>
      <el-button
        v-if="user.userInfo?.id !== Number(sellerId)"
        type="primary"
        size="large"
        @click="openChat"
        >联系卖家</el-button
      >
      <router-link v-else to="/profile">个人中心 ›</router-link>
    </header>
    <div class="metrics">
      <div>
        <span>综合评分</span><b>{{ stats?.count ? stats.avgScore : "暂无" }}</b>
      </div>
      <div>
        <span>累计成交</span><b>{{ transactionCount }}</b>
      </div>
      <div>
        <span>在售商品</span><b>{{ sellingCount }}</b>
      </div>
      <div>
        <span>收到评价</span><b>{{ stats?.count || 0 }}</b>
      </div>
    </div>
    <div class="segments">
      <button @click="sold = false" :aria-pressed="!sold">正在出售</button
      ><button @click="sold = true" :aria-pressed="sold">成交与评价</button>
    </div>
    <div class="shelf">
      <ListingCard
        v-for="item in sold ? soldProducts : sellingProducts"
        :item="item"
        :key="item.id"
        ><template v-if="sold" #default>
          <div v-if="productRatings[item.id]">
            <el-rate disabled :model-value="productRatings[item.id].score" />
            <p>{{ productRatings[item.id].content }}</p>
          </div>
          <p v-else class="muted">暂无评价</p>
        </template></ListingCard
      >
    </div>
    <el-empty
      v-if="!loadingSeller && !(sold ? soldProducts : sellingProducts).length"
      description="暂无商品"
    />
  </section>
</template>
<script setup>
import { ref, onMounted } from "vue";
import { useRoute, useRouter } from "vue-router";
import { ElMessage } from "element-plus";
import ListingCard from "../components/ListingCard.vue";
import { useUserStore } from "../stores/user";
const user = useUserStore();
const sold = ref(false);

import request from "../api/request";
import { getSellerRatings } from "../api/rating";
import { getOrCreateConversation } from "../api/chat";

const route = useRoute();
const router = useRouter();

const sellerId = route.params.id;

const seller = ref(null);
const loadingSeller = ref(true);
const stats = ref(null);
const transactionCount = ref(0);

const sellingProducts = ref([]);
const sellingCount = ref(0);

const soldProducts = ref([]);
const productRatings = ref({});

onMounted(async () => {
  await Promise.all([
    loadSeller(),
    loadSellingProducts(),
    loadSoldProducts(),
    loadRatingStats(),
  ]);
  loadingSeller.value = false;
});

async function loadSeller() {
  try {
    const res = await request.get("/user/profile/public?id=" + sellerId);
    seller.value = res.data;
  } catch (e) {
    console.error("卖家信息加载失败", e);
  }
}

async function loadSellingProducts() {
  try {
    const res = await request.get("/product/list", {
      params: { userId: sellerId, pageSize: 50 },
    });
    const d = res.data;
    sellingProducts.value = d?.records || [];
    sellingCount.value = d?.total || 0;
  } catch (e) {
    console.error("在售商品加载失败", e);
  }
}

async function loadSoldProducts() {
  try {
    const res = await request.get("/product/sold-by-seller/" + sellerId, {
      params: { pageSize: 50 },
    });
    const d = res.data;
    soldProducts.value = d?.records || [];
    transactionCount.value = d?.total || 0;
  } catch (e) {
    console.error("历史成交加载失败", e);
  }
}

async function loadRatingStats() {
  try {
    const res = await getSellerRatings(sellerId);
    stats.value = res.data;
    // Build product rating map from detailRatings
    if (res.data?.detailRatings) {
      res.data.detailRatings.forEach((r) => {
        if (r.productId) {
          productRatings.value[r.productId] = r;
        }
      });
    }
  } catch (e) {
    console.error("评分加载失败", e);
  }
}

async function openChat() {
  if (!user.isLoggedIn) return router.push("/login");
  try {
    const { data } = await getOrCreateConversation({
      sellerId: Number(sellerId),
      productId: sellingProducts.value[0]?.id || soldProducts.value[0]?.id || 0,
    });
    router.push({ path: "/messages", query: { chat: data.conversationId } });
  } catch {
    ElMessage.error("暂时无法打开会话");
  }
}
</script>
