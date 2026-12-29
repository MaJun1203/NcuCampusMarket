<template>
  <section class="workspace" v-loading="loading">
    <header class="page-heading">
      <h2>
        我的收藏 <small>{{ total }}</small>
      </h2>
      <router-link to="/home#market">继续逛逛 ›</router-link>
    </header>
    <div class="shelf">
      <ListingCard v-for="row in favorites" :key="row.id" :item="row"
        ><div class="actions">
          <el-button plain @click="handleRemove(row.id)">取消收藏</el-button
          ><router-link :to="'/product/' + row.id">查看详情 ›</router-link>
        </div></ListingCard
      >
    </div>
    <el-empty
      v-if="!loading && !total"
      description="这里还没有商品"
    /><el-pagination
      v-if="total > pageSize"
      background
      layout="prev,pager,next"
      :total="total"
      :page-size="pageSize"
      v-model:current-page="currentPage"
      @current-change="fetchData"
    />
  </section>
</template>
<script setup>
import ListingCard from "../components/ListingCard.vue";
import { ref, onMounted } from "vue";
import { ElMessage } from "element-plus";
import { getMyFavorites, removeFavorite } from "../api/favorite";

const favorites = ref([]);
const loading = ref(false);
const total = ref(0);
const currentPage = ref(1);
const pageSize = 12;

onMounted(() => fetchData());

async function fetchData() {
  loading.value = true;
  try {
    const res = await getMyFavorites({ page: currentPage.value, pageSize });
    favorites.value = res.data?.records || [];
    total.value = res.data?.total || 0;
  } catch (e) {
  } finally {
    loading.value = false;
  }
}

async function handleRemove(id) {
  try {
    await removeFavorite(id);
    if (favorites.value.length === 1 && currentPage.value > 1)
      currentPage.value--;
    ElMessage.success("已取消收藏");
    await fetchData();
  } catch (e) {}
}
</script>
