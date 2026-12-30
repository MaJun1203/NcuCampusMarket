<template>
  <article class="listing">
    <router-link :to="'/product/' + item.id">
      <div class="listing-art">
        <img
          v-if="item.images"
          :src="item.images.split(',')[0]"
          :alt="item.title"
          loading="lazy"
        /><el-icon v-else size="44"><Picture /></el-icon>
        <span v-if="item.status && item.status !== 'SELLING'">{{
          item.status === "BLOCKED"
            ? "违规下架"
            : item.status === "RESERVED"
              ? "已预约"
              : item.status === "SOLD"
                ? "已售出"
                : "已下架"
        }}</span>
      </div>
      <div class="listing-info">
        <h3>{{ item.title }}</h3>
        <p class="muted">
          {{ [item.categoryName, item.condition].filter(Boolean).join(" · ") }}
        </p>
        <strong>{{
          item.price == null
            ? "价格未记录"
            : "¥ " + Number(item.price).toLocaleString("zh-CN")
        }}</strong>
      </div>
    </router-link>
    <div v-if="$slots.default" class="listing-controls"><slot /></div>
  </article>
</template>
<script setup>
defineProps({ item: { type: Object, required: true } });
</script>
