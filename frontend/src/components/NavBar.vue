<template>
  <header class="navbar">
    <div class="nav-inner">
      <router-link to="/home" class="logo">
        <img src="../assets/loop.svg" alt="" width="40" />Ncu校集
      </router-link>
      <nav
        class="nav-links"
        aria-label="商品分类"
        v-if="userStore.isLoggedIn || demo"
      >
        <router-link
          to="/home"
          :class="{ active: $route.name === 'Home' && !$route.query.category }"
          >首页</router-link
        >
        <router-link
          v-for="cat in categories"
          :key="cat.id"
          :to="{ path: '/home', query: { category: cat.id }, hash: '#market' }"
          :class="{
            active:
              $route.name === 'Home' &&
              Number($route.query.category) === cat.id,
          }"
        >
          {{ shortNames[cat.name] || cat.name }}
        </router-link>
        <router-link
          to="/ai-assistant"
          :class="{ active: $route.name === 'AiAssistant' }"
          >AI 助手</router-link
        >
      </nav>
      <div class="nav-user">
        <button
          v-if="userStore.isLoggedIn || demo"
          class="nav-search"
          aria-label="搜索商品"
          @click="focusSearch"
        >
          <el-icon size="21"><Search /></el-icon>
        </button>
        <template v-if="userStore.isLoggedIn">
          <router-link
            v-if="reservations"
            to="/my/transactions"
            class="msg-btn"
            title="待处理预约"
            aria-label="待处理预约"
          >
            <el-badge :value="reservations" :max="99"
              ><el-icon :size="21"><Calendar /></el-icon
            ></el-badge>
          </router-link>
          <!-- 消息通知 -->
          <router-link to="/messages" class="msg-btn" title="消息中心">
            <el-badge
              :value="unreadCount"
              :hidden="unreadCount === 0"
              :max="99"
            >
              <el-icon :size="22"><Message /></el-icon>
            </el-badge>
          </router-link>
          <el-dropdown trigger="click">
            <button
              class="user-info"
              :aria-label="userStore.userInfo?.nickname || '我的账号'"
            >
              {{ userStore.userInfo?.nickname?.slice(0, 1) || "我" }}
            </button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item @click="$router.push('/my/products')">
                  <el-icon><Goods /></el-icon>我的商品
                </el-dropdown-item>
                <el-dropdown-item @click="$router.push('/my/favorites')">
                  <el-icon><Star /></el-icon>我的收藏
                </el-dropdown-item>
                <el-dropdown-item @click="$router.push('/my/transactions')">
                  <el-icon><List /></el-icon>我的交易
                </el-dropdown-item>
                <el-dropdown-item
                  v-if="userStore.isAdmin"
                  @click="$router.push('/admin/dashboard')"
                  divided
                >
                  <el-icon><Setting /></el-icon>后台管理
                </el-dropdown-item>
                <el-dropdown-item divided @click="$router.push('/profile')">
                  <el-icon><User /></el-icon>个人主页
                </el-dropdown-item>

                <el-dropdown-item divided @click="handleLogout">
                  <el-icon><SwitchButton /></el-icon>退出登录
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
          <router-link class="pill" to="/publish">发布闲置</router-link>
        </template>
        <template v-else>
          <el-button text @click="$router.push('/login')">登录</el-button>
          <el-button
            size="small"
            type="primary"
            @click="$router.push('/register')"
            >注册</el-button
          >
        </template>
      </div>
    </div>
  </header>
</template>

<script setup>
import { demo } from "../session";
import { getCategoryList } from "../api/category";
import { ref, watch } from "vue";
import { useRouter } from "vue-router";
import { useUserStore } from "../stores/user";
import { Message } from "@element-plus/icons-vue";
import { getUnreadCount } from "../api/chat";
const router = useRouter();
const userStore = useUserStore();

const categories = ref([]);
const shortNames = {
  数码电子: "数码",
  书籍教材: "书籍",
  运动户外: "运动",
  生活用品: "生活",
  兴趣爱好: "兴趣",
};
async function focusSearch() {
  await router.push("/home#market");
  document.getElementById("market-search")?.focus();
}
watch(
  () => [userStore.token, router.currentRoute.value.name],
  async () => {
    if (demo || userStore.isLoggedIn) {
      try {
        categories.value = (await getCategoryList()).data || [];
      } catch {
        categories.value = [];
      }
    }
  },
  { immediate: true },
);
const reservations = ref(0);
const unreadCount = ref(0);
let pollTimer = null;

async function fetchUnread() {
  if (!userStore.isLoggedIn) {
    reservations.value = 0;
    unreadCount.value = 0;
    return;
  }
  try {
    const res = await getUnreadCount();
    reservations.value = res.data?.reservations || 0;
    unreadCount.value = res.data?.total || 0;
  } catch (e) {
    /* ignore */
  }
}

watch(
  () => userStore.token,
  (token, _, onCleanup) => {
    window.addEventListener("campus:read", fetchUnread);
    onCleanup(() => window.removeEventListener("campus:read", fetchUnread));
    fetchUnread();
    if (token) {
      pollTimer = setInterval(fetchUnread, 30000);
      onCleanup(() => clearInterval(pollTimer));
    }
  },
  { immediate: true },
);

function handleLogout() {
  userStore.logout();
  router.push("/login");
}
</script>
