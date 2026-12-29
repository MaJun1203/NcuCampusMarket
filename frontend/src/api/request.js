import { demo, tokenKey, userKey } from "../session";
import axios from "axios";
import { ElMessage } from "element-plus";

const request = axios.create({
  baseURL: "/api",
  timeout: 15000,
});

request.interceptors.request.use(async (config) => {
  if (demo) config.adapter = (await import("../mock/adapter")).default;
  const token = localStorage.getItem(tokenKey);
  if (token) {
    config.headers.Authorization = "Bearer " + token;
  }
  return config;
});

request.interceptors.response.use(
  (response) => {
    const res = response.data;
    if (res.code !== 200) {
      ElMessage.error(res.message || "请求失败");
      return Promise.reject(new Error(res.message));
    }
    return res;
  },
  (error) => {
    if (error.response && error.response.status === 401) {
      localStorage.removeItem(tokenKey);
      localStorage.removeItem(userKey);
      window.location.href = "/login";
      ElMessage.error("登录已过期，请重新登录");
    } else {
      ElMessage.error(error.message || "请求失败");
    }
    return Promise.reject(error);
  }
);

export default request;
