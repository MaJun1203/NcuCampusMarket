<template>
  <div class="admin-page">
    <header class="page-heading">
      <h2>订单管理</h2>
      <span class="muted">共 {{ total }} 条</span>
    </header>
    <section class="surface records">
      <el-table
        :cell-style="cellLabel"
        :data="orders"
        v-loading="loading"
        style="width: 100%; margin-top: 15px"
      >
        <el-table-column prop="id" label="ID" width="82" />
        <el-table-column prop="productId" label="商品ID" width="100" />
        <el-table-column prop="sellerId" label="卖家ID" width="100" />
        <el-table-column prop="buyerId" label="买家ID" width="100" />
        <el-table-column prop="status" label="状态" width="120">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)" size="small">{{
              reservationLabel(row)
            }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="面交安排" min-width="180"
          ><template #default="{ row }">{{
            meetupText(row) || "—"
          }}</template></el-table-column
        >
        <el-table-column prop="createTime" label="创建时间" width="180" />
        <el-table-column prop="updateTime" label="更新时间" width="180" />
      </el-table>
      <el-pagination
        background
        layout="prev,pager,next"
        :total="total"
        :page-size="pageSize"
        v-model:current-page="currentPage"
        @current-change="fetchData"
        style="margin-top: 15px"
      />
    </section>
  </div>
</template>

<script setup>
import { reservationLabel, meetupText } from "../reservations";
import { cellLabel } from "../components/adminTable";
import { ref, onMounted } from "vue";
import request from "../api/request";

const orders = ref([]);
const loading = ref(false);
const total = ref(0);
const currentPage = ref(1);
const pageSize = 20;

onMounted(() => fetchData());

function statusType(s) {
  return (
    {
      PENDING: "warning",
      ACCEPTED: "primary",
      RECEIVED: "warning",
      PAID: "warning",
      COMPLETED: "success",
      CANCELLED: "info",
    }[s] || "info"
  );
}

async function fetchData() {
  loading.value = true;
  try {
    const res = await request.get("/admin/transactions", {
      params: { page: currentPage.value, pageSize },
    });
    orders.value = res.data?.records || [];
    total.value = res.data?.total || 0;
  } catch (e) {
  } finally {
    loading.value = false;
  }
}
</script>
