import { demo } from "../session";
import { createRouter, createWebHistory } from "vue-router";
import { useUserStore } from "../stores/user";
import HomePage from "../views/HomePage.vue";
const Login = () => import("../views/Login.vue");
const Register = () => import("../views/Register.vue");
const ProductDetail = () => import("../views/ProductDetail.vue");
const PublishProduct = () => import("../views/PublishProduct.vue");
const MyProducts = () => import("../views/MyProducts.vue");
const MyFavorites = () => import("../views/MyFavorites.vue");
const Profile = () => import("../views/Profile.vue");
const AiAssistant = () => import("../views/AiAssistant.vue");

// Admin
const AdminLayout = () => import("../views/AdminLayout.vue");
const AdminDashboard = () => import("../views/AdminDashboard.vue");
const AdminUsers = () => import("../views/AdminUsers.vue");
const AdminProducts = () => import("../views/AdminProducts.vue");
const AdminOrders = () => import("../views/AdminOrders.vue");
const AdminReports = () => import("../views/AdminReports.vue");
const AdminCategories = () => import("../views/AdminCategories.vue");

const routes = [
  { path: "/", redirect: demo ? "/home" : "/login" },
  { path: "/login", name: "Login", component: Login },
  { path: "/register", name: "Register", component: Register },
  { path: "/home", name: "Home", component: HomePage, meta: { requiresAuth: !demo } },
  { path: "/product/:id", name: "ProductDetail", component: ProductDetail },
  { path: "/seller/:id", name: "SellerDetail", component: () => import("../views/SellerDetail.vue"), meta: { requiresAuth: false } },
  { path: "/publish", name: "Publish", component: PublishProduct, meta: { requiresAuth: true } },
  { path: "/my/products", name: "MyProducts", component: MyProducts, meta: { requiresAuth: true } },
  { path: "/my/favorites", name: "MyFavorites", component: MyFavorites, meta: { requiresAuth: true } },
   { path: "/my/transactions", name: "MyTransactions", component: () => import("../views/MyTransactions.vue"), meta: { requiresAuth: true } },
  { path: "/messages", name: "MessageCenter", component: () => import("../views/MessageCenter.vue"), meta: { requiresAuth: true } },
  { path: "/profile", name: "Profile", component: Profile, meta: { requiresAuth: true } },
  { path: "/ai-assistant", name: "AiAssistant", component: AiAssistant, meta: { requiresAuth: true } },

  // Admin routes with layout
  {
    path: "/admin",
    component: AdminLayout,
    meta: { requiresAuth: true, requiresAdmin: true },
    children: [
      { path: "dashboard", name: "AdminDashboard", component: AdminDashboard },
      { path: "users", name: "AdminUsers", component: AdminUsers },
      { path: "products", name: "AdminProducts", component: AdminProducts },
      { path: "orders", name: "AdminOrders", component: AdminOrders },
      { path: "reports", name: "AdminReports", component: AdminReports },
      { path: "categories", name: "AdminCategories", component: AdminCategories },
      { path: "", redirect: "/admin/dashboard" },
    ],
  },
];

const router = createRouter({
  history: createWebHistory(),
  scrollBehavior(to, from, saved) {
    if (saved) return saved;
    if (to.hash) return { el: to.hash, top: 90 };
    return { top: 0 };
  },
  routes,
});

router.beforeEach((to, from, next) => {
  const userStore = useUserStore();
  if (to.meta.requiresAuth && !userStore.isLoggedIn) {
    next("/login");
  } else if (to.meta.requiresAdmin && !userStore.isAdmin) {
    next("/home");
  } else if (to.path === "/login" && userStore.isLoggedIn) {
    next(userStore.isAdmin ? "/admin/dashboard" : "/home");
  } else {
    next();
  }
});

export default router;

