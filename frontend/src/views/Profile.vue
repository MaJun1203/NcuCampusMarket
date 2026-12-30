<template>
  <section class="workspace account">
    <header class="identity">
      <span class="monogram">{{
        userStore.userInfo?.nickname?.slice(0, 1) || "我"
      }}</span>
      <div>
        <p class="eyebrow">{{ userStore.isAdmin ? "管理员" : "个人中心" }}</p>
        <h2>
          {{ userStore.userInfo?.nickname || userStore.userInfo?.username }}
        </h2>
      </div>
      <router-link class="pill" to="/publish">发布闲置</router-link>
    </header>
    <nav class="metrics">
      <router-link v-for="link in shortcuts" :key="link.to" :to="link.to"
        ><span>{{ link.label }} ›</span
        ><b>{{ link.total ?? "—" }}</b></router-link
      >
    </nav>
    <div class="surface settings">
      <div class="segments">
        <button :aria-pressed="tab === 'profile'" @click="tab = 'profile'">
          个人信息</button
        ><button :aria-pressed="tab === 'password'" @click="tab = 'password'">
          修改密码
        </button>
      </div>
      <el-form
        v-show="tab === 'profile'"
        :model="profileForm"
        ref="profileRef"
        label-position="top"
        class="fields"
      >
        <el-form-item label="用户名">
          <el-input :model-value="userStore.userInfo?.username" disabled />
        </el-form-item>
        <el-form-item label="昵称">
          <el-input v-model="profileForm.nickname" />
        </el-form-item>
        <el-form-item label="校园邮箱">
          <el-tag v-if="userStore.userInfo?.campusVerified" type="success"
            >已认证 · 南昌大学</el-tag
          >
          <span v-else class="muted">首次发布或购买时验证并绑定</span>
        </el-form-item>
        <el-form-item label="联系邮箱">
          <el-input v-model="profileForm.email" />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="profileForm.phone" maxlength="11" />
        </el-form-item>
        <el-form-item label="角色">
          <el-tag :type="userStore.isAdmin ? 'danger' : 'primary'" size="small">
            {{ userStore.isAdmin ? "管理员" : "普通用户" }}
          </el-tag>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="saving" @click="saveProfile"
            >保存修改</el-button
          >
        </el-form-item> </el-form
      ><el-form
        v-show="tab === 'password'"
        :model="pwdForm"
        :rules="pwdRules"
        ref="pwdRef"
        label-position="top"
        class="fields"
      >
        <el-form-item label="原密码" prop="oldPassword">
          <el-input
            v-model="pwdForm.oldPassword"
            type="password"
            show-password
          />
        </el-form-item>
        <el-form-item label="新密码" prop="newPassword">
          <el-input
            v-model="pwdForm.newPassword"
            type="password"
            show-password
          />
        </el-form-item>
        <el-form-item label="确认密码" prop="confirmPassword">
          <el-input
            v-model="pwdForm.confirmPassword"
            type="password"
            show-password
          />
        </el-form-item>
        <el-form-item>
          <el-button
            type="primary"
            :loading="changingPwd"
            @click="changePassword"
            >修改密码</el-button
          >
        </el-form-item>
      </el-form>
    </div>
  </section>
</template>
<script setup>
import request from "../api/request";
import { useRouter } from "vue-router";
const router = useRouter();
const tab = ref("profile");
const shortcuts = ref([
  { label: "我的商品", to: "/my/products", api: "/product/my" },
  { label: "我的收藏", to: "/my/favorites", api: "/favorite/list" },
  { label: "我的交易", to: "/my/transactions", api: "/transaction/list" },
  { label: "未读消息", to: "/messages", api: "/chat/unread" },
]);
onMounted(() =>
  Promise.allSettled(
    shortcuts.value.map(async (link) => {
      const res = await request.get(link.api, {
        params: { page: 1, pageSize: 1 },
      });
      link.total = res.data?.total ?? 0;
    }),
  ),
);

import { ref, reactive, onMounted } from "vue";
import { ElMessage } from "element-plus";
import { useUserStore } from "../stores/user";
import { getProfile, updateProfile } from "../api/user";

const userStore = useUserStore();
const profileRef = ref(null);
const pwdRef = ref(null);
const saving = ref(false);
const changingPwd = ref(false);

const profileForm = reactive({
  nickname: "",
  email: "",
  phone: "",
});

onMounted(async () => {
  try {
    const res = await getProfile();
    const data = res.data;
    userStore.setUserInfo(data);
    profileForm.nickname = data.nickname || "";
    profileForm.email = data.email || "";
    profileForm.phone = data.phone || "";
  } catch (e) {}
});

async function saveProfile() {
  profileForm.email = profileForm.email.trim().toLowerCase();
  profileForm.phone = profileForm.phone.trim();
  if (
    (profileForm.phone || userStore.userInfo.phone) &&
    !/^1[3-9][0-9]{9}$/.test(profileForm.phone)
  )
    return ElMessage.warning("手机号格式不正确");
  saving.value = true;
  try {
    await updateProfile({
      ...profileForm,
      phone: profileForm.phone || undefined,
    });
    // 更新本地 store
    userStore.userInfo.nickname = profileForm.nickname;
    userStore.userInfo.email = profileForm.email;
    userStore.userInfo.phone = profileForm.phone;
    userStore.setUserInfo(userStore.userInfo);
    ElMessage.success("保存成功");
  } catch (e) {
  } finally {
    saving.value = false;
  }
}

const pwdForm = reactive({
  oldPassword: "",
  newPassword: "",
  confirmPassword: "",
});
const pwdRules = {
  oldPassword: [{ required: true, message: "请输入原密码", trigger: "blur" }],
  newPassword: [
    { required: true, min: 6, message: "密码至少6位", trigger: "blur" },
  ],
  confirmPassword: [
    {
      required: true,
      validator: (rule, val, cb) =>
        val === pwdForm.newPassword ? cb() : cb(new Error("两次密码不一致")),
      trigger: "blur",
    },
  ],
};

async function changePassword() {
  const valid = await pwdRef.value?.validate().catch(() => {});
  if (!valid) return;
  changingPwd.value = true;
  try {
    await request.put("/user/password", {
      oldPassword: pwdForm.oldPassword,
      newPassword: pwdForm.newPassword,
    });
    ElMessage.success("密码修改成功，请重新登录");
    pwdForm.oldPassword = "";
    pwdForm.newPassword = "";
    pwdForm.confirmPassword = "";
    userStore.logout();
    router.replace("/login");
  } catch (e) {
    ElMessage.error(e?.response?.data?.message || "密码修改失败");
  } finally {
    changingPwd.value = false;
  }
}
</script>
