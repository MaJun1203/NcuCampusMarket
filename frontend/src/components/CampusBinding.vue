<template>
  <el-dialog
    v-model="open"
    title="绑定校园邮箱"
    width="min(420px, 92vw)"
    append-to-body
    :close-on-click-modal="false"
    :close-on-press-escape="!busy"
    :show-close="!busy"
    @close="finish(false)"
  >
    <div class="campus-binding">
      <p>
        首次发布或购买前，请验证南昌大学邮箱。绑定后，两项操作都无需再次验证。
      </p>
      <label for="campus-address">校园邮箱</label>
      <el-input
        id="campus-address"
        v-model="email"
        type="email"
        placeholder="学号或账号@ncu.edu.cn"
        :disabled="busy"
        maxlength="75"
        autocomplete="email"
        @input="code = ''"
      />
      <label for="campus-code">邮箱验证码</label>
      <div class="code-line">
        <el-input
          id="campus-code"
          v-model="code"
          inputmode="numeric"
          maxlength="6"
          placeholder="6 位验证码"
          autocomplete="one-time-code"
          :disabled="busy"
          @keyup.enter="bind"
        />
        <el-button
          :disabled="!!seconds || busy || !valid"
          :loading="sending"
          @click="send"
        >
          {{ seconds ? seconds + " 秒后重发" : "获取验证码" }}
        </el-button>
      </div>
      <p role="status">
        {{
          hint ||
          (demo
            ? "本地演示，请使用虚构邮箱。不会发送真实邮件。"
            : "仅支持 @ncu.edu.cn，每个邮箱只能绑定一个账号。")
        }}
      </p>
      <el-button
        class="submit"
        type="primary"
        :loading="binding"
        :disabled="busy || !valid || !/^\d{6}$/.test(code)"
        @click="bind"
      >
        {{ action === "发布" ? "绑定并发布" : "绑定并继续" }}
      </el-button>
      <button
        type="button"
        class="cancel"
        :disabled="busy"
        @click="finish(false)"
      >
        暂不绑定
      </button>
    </div>
  </el-dialog>
</template>
<script setup>
import { ref, computed, onBeforeUnmount } from "vue";
import { useUserStore } from "../stores/user";
import { demo } from "../session";
import { getProfile } from "../api/user";
import request from "../api/request";
import { ElMessage } from "element-plus";

const user = useUserStore();
const open = ref(false),
  email = ref(""),
  code = ref(""),
  hint = ref(""),
  action = ref("");
const sending = ref(false),
  binding = ref(false),
  seconds = ref(0);
const busy = computed(() => sending.value || binding.value);
const address = computed(() => email.value.trim().toLowerCase());
const valid = computed(() =>
  /^[a-z0-9_-]+(?:\.[a-z0-9_-]+)*@ncu\.edu\.cn$/.test(address.value),
);
let complete,
  timer,
  disposed = false;

function finish(ok) {
  const resolve = complete;
  complete = null;
  open.value = false;
  resolve?.(ok);
}
onBeforeUnmount(() => {
  disposed = true;
  clearInterval(timer);
  finish(false);
});

async function ensure(label) {
  if (complete || disposed) return false;
  if (user.userInfo?.campusVerified) return true;
  const token = user.token;
  try {
    const { data } = await getProfile();
    if (disposed || user.token !== token || complete) return false;
    user.setUserInfo(data);
    if (data.campusVerified) return true;
  } catch {
    return false;
  }
  action.value = label;
  open.value = true;
  return new Promise((resolve) => {
    complete = resolve;
  });
}
async function send() {
  if (busy.value || seconds.value || !valid.value) return;
  sending.value = true;
  try {
    const { data } = await request.post("/user/campus/send", {
      email: address.value,
    });
    if (disposed) return;
    hint.value = demo
      ? "演示验证码 " + data.demoCode + "，5 分钟内有效。"
      : "验证码已发送，5 分钟内有效。请检查收件箱和垃圾邮件。";
    code.value = "";
    const until = Date.now() + 60000;
    seconds.value = 60;
    timer = setInterval(() => {
      seconds.value = Math.max(0, Math.ceil((until - Date.now()) / 1000));
      if (!seconds.value) clearInterval(timer);
    }, 1000);
  } catch {
    hint.value = "请确认邮箱地址，稍后重试。";
  } finally {
    sending.value = false;
  }
}
async function bind() {
  if (!complete || busy.value || !valid.value || !/^\d{6}$/.test(code.value))
    return;
  binding.value = true;
  try {
    await request.post("/user/campus/bind", {
      email: address.value,
      code: code.value,
    });
    if (disposed) return;
    user.setUserInfo({ ...user.userInfo, campusVerified: true });
    code.value = "";
    ElMessage.success("校园邮箱已绑定");
    finish(true);
  } catch {
    code.value = "";
  } finally {
    binding.value = false;
  }
}
defineExpose({ ensure });
</script>
<style scoped>
.campus-binding {
  display: grid;
  gap: 12px;
}
.campus-binding p {
  font-size: 14px;
  line-height: 1.6;
  color: #59677a;
  margin: 0 0 4px;
}
.campus-binding label {
  color: #1d1d1f;
  font-weight: 600;
}
.code-line {
  display: flex;
  gap: 8px;
}
.code-line .el-input {
  min-width: 0;
}
.submit {
  height: 44px;
  border-radius: 22px;
}
.cancel {
  color: #0066cc;
  padding: 6px;
  cursor: pointer;
}
</style>
