<template>
  <section class="workspace inbox" :class="{ opened: currentConvData }">
    <aside>
      <h2>消息</h2>
      <el-input
        v-model="filter"
        prefix-icon="Search"
        placeholder="搜索联系人或消息"
        clearable
      />
      <div class="threads">
        <button
          v-for="c in visible"
          :key="c.id"
          class="conv-item"
          :aria-pressed="currentConv === c.id"
          @click="selectConversation(c)"
        >
          <span class="monogram">{{ c.otherNickname?.[0] || "友" }}</span><span
            class="excerpt"
            ><b>{{ c.otherNickname }}</b
            ><span>{{ c.lastMessage || "还没有消息" }}</span></span
          >
          <span class="stamp"
            >{{ formatTime(c.lastTime)
            }}<i v-if="c.unread">{{ c.unread }}</i></span
          >
        </button>
        <p v-if="!visible.length" class="muted">
          {{ filter ? "没有匹配的会话" : "暂无对话" }}
        </p>
      </div>
    </aside>
    <article v-if="currentConvData">
      <header>
        <button class="return" @click="back">
          <el-icon><ArrowLeft /></el-icon> 消息</button
        ><b>{{ currentConvData.otherNickname }}</b>
      </header>
      <div class="bubbles" ref="msgBoxRef" aria-live="polite">
        <p class="muted" v-if="!messages.length">发条消息，聊聊这件商品吧。</p>
        <div
          v-for="msg in messages"
          :key="msg.id"
          :class="{ mine: msg.senderId === userId }"
        >
          <time>{{ formatTime(msg.createTime) }}</time>
          <p>{{ msg.content }}</p>
        </div>
      </div>
      <div class="compose">
        <el-input
          v-model="chatInput"
          type="textarea"
          :autosize="{ minRows: 1, maxRows: 4 }"
          resize="none"
          placeholder="输入消息..."
          @keydown.enter.exact.prevent="!$event.isComposing && sendMsg()"
          @keydown.ctrl.enter.prevent="sendMsg"
        />
        <el-button
          type="primary"
          :loading="sending"
          :disabled="!chatInput.trim()"
          @click="sendMsg"
          >发送</el-button
        >
      </div>
    </article>
    <article v-else class="no-thread">
      <el-icon size="58"><ChatDotRound /></el-icon>
      <h3>选择一个对话</h3>
      <router-link to="/home#market">去市集逛逛 ›</router-link>
    </article>
  </section>
</template>
<script setup>
import { useRouter, useRoute } from "vue-router";
import { ref, onMounted, nextTick, computed } from "vue";
import { useUserStore } from "../stores/user";
import { ElMessage } from "element-plus";
import {
  getConversations,
  getChatMessages,
  sendChatMessage,
  markConversationRead,
} from "../api/chat";

const userStore = useUserStore();
const userId = userStore.userInfo?.id;
const conversations = ref([]);
const currentConv = ref(null);
const messages = ref([]);
const chatInput = ref("");
const msgBoxRef = ref(null);

const currentConvData = computed(() =>
  conversations.value.find((c) => c.id === currentConv.value),
);

const filter = ref(""),
  sending = ref(false);
const router = useRouter(),
  route = useRoute();
const visible = computed(() =>
  conversations.value.filter((c) =>
    [c.otherNickname, c.lastMessage]
      .join(" ")
      .toLowerCase()
      .includes(filter.value.trim().toLowerCase()),
  ),
);
onMounted(async () => {
  await loadConversations();
  const target = conversations.value.find(
    (c) => c.id === Number(route.query.chat),
  );
  if (target) selectConversation(target);
});
function back() {
  currentConv.value = null;
  router.replace("/messages");
}
async function loadConversations() {
  try {
    conversations.value = (await getConversations()).data || [];
  } catch {}
}
async function selectConversation(conv) {
  if (currentConv.value !== conv.id) {
    messages.value = [];
    chatInput.value = "";
  }
  currentConv.value = conv.id;
  try {
    await markConversationRead(conv.id);
    conv.unread = 0;
    window.dispatchEvent(new Event("campus:read"));
    let page = 1,
      records = [];
    while (currentConv.value === conv.id) {
      const { data } = await getChatMessages(conv.id, {
        page: page++,
        pageSize: 100,
      });
      records.push(...data.records);
      if (!data.records.length || records.length >= data.total) break;
    }
    if (currentConv.value !== conv.id) return;
    messages.value = records;
    await nextTick();
    if (msgBoxRef.value)
      msgBoxRef.value.scrollTop = msgBoxRef.value.scrollHeight;
  } catch {}
}
async function sendMsg() {
  const text = chatInput.value.trim(),
    id = currentConv.value;
  if (!text || !id || sending.value) return;
  sending.value = true;
  try {
    await sendChatMessage(id, text);
    if (currentConv.value === id && chatInput.value.trim() === text)
      chatInput.value = "";
    await loadConversations();
    if (currentConv.value === id && currentConvData.value)
      await selectConversation(currentConvData.value);
  } catch {
    ElMessage.error("发送失败");
  } finally {
    sending.value = false;
  }
}
function formatTime(t) {
  if (!t) return "";
  const date = new Date(t.replace(" ", "T"));
  return date.toDateString() === new Date().toDateString()
    ? date.toLocaleTimeString("zh-CN", {
        hour: "2-digit",
        minute: "2-digit",
        hour12: false,
      })
    : date.toLocaleDateString("zh-CN");
}
</script>
