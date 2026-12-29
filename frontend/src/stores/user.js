import { tokenKey, userKey } from "../session";
import { defineStore } from "pinia";
import { ref, computed } from "vue";
import { login as loginApi, register as registerApi, getProfile } from "../api/user";

export const useUserStore = defineStore("user", () => {
  const token = ref(localStorage.getItem(tokenKey) || "");
  const userInfo = ref(JSON.parse(localStorage.getItem(userKey) || "null"));

  const isLoggedIn = computed(() => !!token.value);
  const isAdmin = computed(() => userInfo.value?.role === "ADMIN");

  function setUserInfo(info) {
    userInfo.value = info;
    localStorage.setItem(userKey, JSON.stringify(info));
  }

  async function login(loginData) {
    const res = await loginApi(loginData);
    token.value = res.data.token;
    userInfo.value = res.data.userInfo;
    localStorage.setItem(tokenKey, res.data.token);
    localStorage.setItem(userKey, JSON.stringify(res.data.userInfo));
  }

  async function register(registerData) {
    await registerApi(registerData);
  }

  function logout() {
    token.value = "";
    userInfo.value = null;
    localStorage.removeItem(tokenKey);
    localStorage.removeItem(userKey);
  }

  return { token, userInfo, isLoggedIn, isAdmin, login, register, logout, setUserInfo };
});
