<template>
  <section class="workspace" v-loading="loading">
    <header class="page-heading">
      <h2>
        我的商品 <small>{{ total }}</small>
      </h2>
      <router-link to="/publish" class="pill">发布新商品</router-link>
    </header>
    <div class="shelf">
      <ListingCard v-for="row in products" :key="row.id" :item="row"
        ><p class="muted">
          {{ row.viewCount || 0 }} 次浏览 · {{ row.createTime?.slice(0, 10) }}
        </p>
        <router-link
          v-if="row.status === 'RESERVED'"
          class="pill"
          to="/my/transactions"
          >处理预约</router-link
        >
        <p v-else-if="row.status === 'BLOCKED'" class="muted">
          管理员已下架此商品
        </p>
        <div v-else class="actions">
          <el-button @click="$router.push('/publish?edit=' + row.id)"
            >编辑</el-button
          >
          <el-button
            type="primary"
            plain
            @click="
              changeStatus(
                row.id,
                row.status === 'SELLING' ? 'SOLD' : 'SELLING',
              )
            "
            >{{ row.status === "SELLING" ? "标记已售" : "重新上架" }}</el-button
          >
          <el-button
            v-if="row.status !== 'TAKEN_DOWN'"
            text
            @click="changeStatus(row.id, 'TAKEN_DOWN')"
            >下架</el-button
          >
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
  <CampusBinding ref="campusBinding" />
</template>
<script setup>
import CampusBinding from "../components/CampusBinding.vue";
const campusBinding = ref(null);
import ListingCard from "../components/ListingCard.vue";
import { ref, onMounted } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import { getMyProducts, updateProductStatus } from "../api/product";

const products = ref([]);
const loading = ref(false);
const total = ref(0);
const currentPage = ref(1);
const pageSize = 12;

onMounted(() => fetchData());

async function fetchData() {
  loading.value = true;
  try {
    const res = await getMyProducts({ page: currentPage.value, pageSize });
    products.value = res.data?.records || [];
    total.value = res.data?.total || 0;
  } catch (e) {
  } finally {
    loading.value = false;
  }
}

async function changeStatus(id, status) {
  try {
    if (status === "SELLING" && !(await campusBinding.value.ensure("上架")))
      return;
    const msg = {
      SELLING: "确定要重新上架此商品吗？",
      SOLD: "确定要标记为已售出吗？",
      TAKEN_DOWN: "确定要下架此商品吗？",
    };
    await ElMessageBox.confirm(
      msg[status] || "确定执行此操作吗？",
      "操作确认",
      { confirmButtonText: "确定", cancelButtonText: "取消" },
    );
    await updateProductStatus(id, status);
    ElMessage.success("操作成功");
    await fetchData();
  } catch (e) {}
}
</script>
