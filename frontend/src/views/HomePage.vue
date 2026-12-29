<template>
  <div class="home-page">
    <section class="hero">
      <div class="hero-copy">
        <strong>校园二手市集</strong>
        <h1>好物，下一站。</h1>
        <p>在校园里，遇见刚好需要的闲置。</p>
        <div>
          <a class="pill" href="#market">逛逛集市</a>
          <router-link to="/publish"
            >发布闲置 <el-icon><ArrowRight /></el-icon
          ></router-link>
        </div>
      </div>
    </section>
    <section id="market">
      <div class="market-head">
        <h2>{{ query ? "搜索结果" : category ? "分类好物" : "新鲜上架" }}</h2>
        <span>{{
          query || category ? "共 " + total + " 件" : "看看同学们在卖什么。"
        }}</span>
        <form role="search" @submit.prevent="search">
          <button aria-label="搜索">
            <el-icon size="20"><Search /></el-icon>
          </button>
          <input
            id="market-search"
            type="search"
            placeholder="搜索闲置好物"
            aria-label="搜索闲置好物"
            v-model="keyword"
            @input="queueSearch"
          />
        </form>
      </div>
      <div v-loading="loading" class="product-grid">
        <article v-for="item in products" :key="item.id" class="product-card">
          <router-link :to="'/product/' + item.id">
            <div class="cover">
              <img
                v-if="item.images"
                :src="item.images.split(',')[0]"
                :alt="item.title"
                loading="lazy"
              />
              <el-icon v-else size="48"><Picture /></el-icon>
            </div>
            <h3>{{ item.title }}</h3>
            <p>
              {{
                [item.condition, item.sellerNickname]
                  .filter(Boolean)
                  .join(" · ")
              }}
            </p>
            <strong>¥ {{ Number(item.price).toLocaleString("zh-CN") }}</strong>
          </router-link>
          <button
            class="heart"
            :aria-label="item.favorited ? '取消收藏' : '收藏'"
            :aria-pressed="!!item.favorited"
            @click="favorite(item)"
            :disabled="item.pending"
          >
            <svg width="23" height="23" viewBox="0 0 24 24">
              <path
                d="M12 21 3.7 12.6C-1.9 6.5 6.1-.3 12 6.4 17.9-.3 25.9 6.5 20.3 12.6Z"
                stroke="currentColor"
                stroke-width="1.7"
                stroke-linejoin="round"
              />
            </svg>
          </button>
        </article>
      </div>
      <el-empty
        v-if="!loading && !products.length"
        description="暂时没有找到商品"
      >
        <el-button @click="router.push('/home#market')">查看全部</el-button>
      </el-empty>
      <el-pagination
        v-if="total > 12"
        background
        layout="prev,pager,next"
        :total="total"
        :page-size="12"
        :current-page="page"
        @current-change="(n) => update(n, query)"
      />
    </section>
  </div>
</template>

<script setup>
import { ref, computed, watch, onUnmounted } from "vue";
import { useRoute, useRouter } from "vue-router";
import { ElMessage } from "element-plus";
import { getProductList } from "../api/product";
import { addFavorite, removeFavorite, getMyFavorites } from "../api/favorite";
import { useUserStore } from "../stores/user";
const route = useRoute(),
  router = useRouter(),
  user = useUserStore();
const loading = ref(false),
  products = ref([]),
  total = ref(0),
  keyword = ref("");
const page = computed(() => Number(route.query.page) || 1);
const query = computed(() => String(route.query.q || ""));
const category = computed(() => Number(route.query.category) || undefined);
// The live product list omits favorite flags. Load them once per visit.
let savedIds;
async function loadFavorites() {
  const ids = new Set();
  for (let page = 1; ; page++) {
    const { data } = await getMyFavorites({ page, pageSize: 100 });
    if (!data?.records?.length) break;
    for (const row of data.records) ids.add(row.id);
    if (page * 100 >= data.total) break;
  }
  return ids;
}
let timer,
  sequence = 0;
function update(n, q) {
  router.replace({
    path: "/home",
    query: {
      category: category.value,
      q: q || undefined,
      page: n > 1 ? n : undefined,
    },
    hash: "#market",
  });
}
function search() {
  clearTimeout(timer);
  update(1, keyword.value.trim());
}
function queueSearch() {
  clearTimeout(timer);
  timer = setTimeout(search, 350);
}
onUnmounted(() => clearTimeout(timer));
watch(
  [query, category, page, () => user.token],
  async () => {
    clearTimeout(timer);
    keyword.value = query.value;
    const request = ++sequence;
    loading.value = true;
    try {
      const { data } = await getProductList({
        page: page.value,
        pageSize: 12,
        keyword: query.value || undefined,
        categoryId: category.value,
      });
      if (request !== sequence) return;
      const rows = data?.records || [];
      if (user.isLoggedIn && rows.some((row) => row.favorited === undefined)) {
        savedIds ||= loadFavorites().catch(() => {
          savedIds = null;
          return new Set();
        });
        const ids = await savedIds;
        if (request !== sequence) return;
        for (const row of rows) row.favorited = ids.has(row.id);
      }
      products.value = rows;
      total.value = data?.total || 0;
    } catch {
      if (request === sequence) {
        products.value = [];
        total.value = 0;
      }
    } finally {
      if (request === sequence) loading.value = false;
    }
  },
  { immediate: true },
);
async function favorite(item) {
  if (!user.isLoggedIn) return router.push("/login");
  item.pending = true;
  try {
    await (item.favorited ? removeFavorite : addFavorite)(item.id);
    item.favorited = !item.favorited;
    if (savedIds) {
      const ids = await savedIds;
      if (item.favorited) ids.add(item.id);
      else ids.delete(item.id);
    }
    ElMessage.success(item.favorited ? "已收藏" : "已取消收藏");
  } catch {
    /* API interceptor displays the error. */
  } finally {
    item.pending = false;
  }
}
</script>
<style scoped>
.home-page {
  background: white;
}
.hero {
  position: relative;
  isolation: isolate;
  background: linear-gradient(110deg, #ecf6ff, #d7eafa 38%, #cee3f7);
  height: clamp(345px, 32vw, 610px);
  display: flex;
  align-items: center;
}
.hero:before {
  content: "";
  position: absolute;
  inset: 0 0 0 auto;
  width: min(70%, 1350px);
  background: url("../assets/market.jpg") right center/100% auto no-repeat;
  mask-image: linear-gradient(90deg, transparent, #000 15%);
  z-index: -1;
}
.hero-copy {
  margin-left: max(7.5%, (100vw - 1440px)/2);
  font-size: clamp(16px, 1.45vw, 25px);
}
.hero-copy strong {
  color: #064ecc;
  font-weight: 650;
}
h1 {
  font-size: clamp(46px, 4.68vw, 92px);
  line-height: 1.15;
  letter-spacing: -0.045em;
  margin: 0.26em 0 0.17em;
  color: #08090c;
}
.hero-copy p {
  font-size: 1.27em;
  color: #424955;
  letter-spacing: 0.01em;
}
.hero-copy > div {
  display: flex;
  gap: 1.65em;
  margin-top: 1.55em;
  font-weight: 500;
}
.hero-copy a {
  display: inline-flex;
  align-items: center;
  gap: 0.2em;
}
.hero-copy .pill {
  padding: 0.58em 1.65em;
}
#market {
  width: 90%;
  max-width: 1536px;
  margin: auto;
  padding: clamp(26px, 2.3vw, 44px) 0 60px;
  scroll-margin-top: 65px;
}
.market-head {
  display: flex;
  align-items: center;
  gap: 16px;
  margin-bottom: 1.8vw;
}
h2 {
  font-size: clamp(28px, 2.32vw, 40px);
  letter-spacing: -0.03em;
}
.market-head span {
  font-size: clamp(16px, 1.4vw, 22px);
  color: #66666b;
}
form {
  background: #f2f2f4;
  border-radius: 80px;
  padding: 0 16px;
  margin-left: auto;
  display: flex;
  align-items: center;
  color: #59595e;
  width: clamp(245px, 22vw, 345px);
}
form:focus-within {
  outline: 2px solid var(--blue);
}
input {
  border: 0;
  outline: none;
  background: transparent;
  font-size: 16px;
  padding: 12px 8px;
  min-width: 0;
  flex: 1;
}
.product-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 36px 1.2vw;
  min-height: 130px;
}
.product-card {
  position: relative;
  min-width: 0;
}
.product-card a {
  display: block;
  color: inherit;
}
.cover {
  border-radius: 16px;
  aspect-ratio: 1.24;
  overflow: hidden;
  background: #eff0f2;
  display: grid;
  place-items: center;
  color: #999;
}
.cover img {
  width: 100%;
  height: 100%;
  min-height: 0;
  object-fit: cover;
  object-position: center 52%;
  transition: transform 0.35s;
}
.product-card a:hover img {
  transform: scale(1.035);
}
.product-card h3,
.product-card p,
.product-card strong {
  margin: 0 5px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  display: block;
}
.product-card h3 {
  margin-top: 12px;
  font-size: clamp(17px, 1.46vw, 25px);
  letter-spacing: -0.02em;
}
.product-card p {
  font-size: clamp(14px, 1.13vw, 19px);
  color: #69696f;
  margin-block: 3px;
}
.product-card strong {
  font-size: clamp(18px, 1.5vw, 26px);
  font-weight: 650;
}
.heart {
  position: absolute;
  top: 7px;
  right: 7px;
  padding: 7px;
  fill: none;
  color: #151519;
  filter: drop-shadow(0 0 3px white);
  border-radius: 50%;
}
.heart:hover {
  background: #ffffffaa;
}
.heart[aria-pressed="true"] {
  color: #e52c52;
  fill: currentColor;
}
.el-pagination {
  justify-content: center;
  margin-top: 40px;
}
@media (max-width: 1050px) {
  .hero {
    height: 34vw;
  }
  .hero-copy {
    margin-left: 5%;
  }
  .hero-copy p {
    font-size: 1.05em;
  }
  .product-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}
@media (max-width: 760px) {
  .hero {
    height: auto;
    display: block;
    text-align: center;
    padding: 32px 0 51vw;
    background: #d9ecfc;
  }
  .hero:before {
    inset: auto 0 0;
    width: 100%;
    height: 51vw;
    background-size: cover;
    mask-image: linear-gradient(transparent, #000 13%);
  }
  .hero-copy {
    margin: 0;
    font-size: 15px;
  }
  .hero-copy > div {
    justify-content: center;
    margin-top: 18px;
  }
  h1 {
    font-size: clamp(38px, 9vw, 52px);
    padding-left: 0.45em;
  }
  .market-head {
    flex-wrap: wrap;
    gap: 10px;
    margin-bottom: 16px;
  }
  .market-head span {
    font-size: 14px;
  }
  .market-head h2 {
    font-size: 24px;
  }
  form {
    width: 100%;
  }
  .product-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 22px 12px;
  }
  .cover {
    aspect-ratio: 1.08;
    border-radius: 13px;
  }
  .heart {
    top: 4px;
    right: 4px;
    background: #ffffffbc;
    padding: 5px;
  }
  .heart svg {
    width: 18px;
    height: 18px;
  }
  .product-card h3 {
    font-size: 16px;
    margin-top: 8px;
  }
  .product-card p {
    font-size: 12px;
  }
  #market {
    scroll-margin-top: 94px;
  }
}
</style>
