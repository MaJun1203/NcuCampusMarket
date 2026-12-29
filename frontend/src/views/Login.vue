<template>
  <div class="auth-page">
    <div class="auth-art"><h1>好物，下一站。</h1><p>在校园里，遇见刚好需要的闲置。</p></div>
    <el-card class="auth-card" shadow="always">
      <h2 class="auth-title">Ncu校集</h2>
      <p class="auth-subtitle">登录你的账号</p>
      <div v-if="demo" class="demo">
        <p>本地演示 · 请勿输入真实信息</p>
        <el-button type="primary" plain @click="enterDemo('13800000001', 'demo123')">体验普通用户</el-button>
        <el-button plain @click="enterDemo('admin', 'admin123')">体验管理员</el-button>
        <p><el-button link @click="resetDemo">重置演示数据</el-button></p>
      </div>
      <el-form @submit.prevent="handleLogin" :model="form" :rules="rules" ref="formRef" label-width="0" size="large">
        <el-form-item prop="account">
          <el-input v-model="form.account" placeholder="手机号 / 管理员账号" prefix-icon="Iphone" />
        </el-form-item>
        <el-form-item prop="password">
          <el-input v-model="form.password" type="password" placeholder="请输入密码" prefix-icon="Lock" show-password />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" class="auth-btn" :loading="loading" native-type="submit">
            登录
          </el-button>
        </el-form-item>
      </el-form>
      <div class="auth-footer">
        还没有账号？<router-link to="/register">立即注册</router-link>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { ref, reactive } from "vue";
import { useRouter } from "vue-router";
import { demo, dataKey } from "../session";
import { ElMessageBox } from "element-plus";
import { ElMessage } from "element-plus";
import { useUserStore } from "../stores/user";

const router = useRouter();
const userStore = useUserStore();
const formRef = ref(null);
const loading = ref(false);
const form = reactive({ account: "", password: "" });
const rules = {
  account: [{ required: true, message: "请输入手机号或账号", trigger: "blur" }],
  password: [{ required: true, message: "请输入密码", trigger: "blur" }],
};

function enterDemo(account, password) {
  Object.assign(form, { account, password });
  handleLogin();
}

async function resetDemo() {
  if (!await ElMessageBox.confirm("清除本浏览器中的演示修改并恢复初始数据？", "重置演示", { confirmButtonText: "确定", cancelButtonText: "取消" }).catch(() => false)) return;
  localStorage.removeItem(dataKey);
  userStore.logout();
  location.reload();
}

async function handleLogin() {
  const valid = await formRef.value.validate().catch(() => {});
  if (!valid) return;
  loading.value = true;
  try {
    await userStore.login(form);
    ElMessage.success("登录成功");
    router.push(userStore.isAdmin ? "/admin/dashboard" : "/home");
  } catch (e) {
  } finally {
    loading.value = false;
  }
}
</script>
