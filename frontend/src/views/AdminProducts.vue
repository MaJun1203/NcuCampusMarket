<template>
  <div class="admin-page">
    <header class="page-heading">
      <h2>商品管理</h2>
      <span class="muted">共 {{ total }} 条</span>
    </header>
    <section class="surface records">
      <div class="toolbar">
        <el-input
          v-model="keyword"
          placeholder="搜索商品标题"
          clearable
          style="width: 250px"
          @clear="
            currentPage = 1;
            fetchData();
          "
          @keyup.enter="
            currentPage = 1;
            fetchData();
          "
        />
        <el-button
          type="primary"
          @click="
            currentPage = 1;
            fetchData();
          "
          >搜索</el-button
        >
      </div>
      <el-table
        :cell-style="cellLabel"
        :data="products"
        v-loading="loading"
        style="width: 100%; margin-top: 15px"
      >
        <el-table-column prop="id" label="ID" width="82" />
        <el-table-column label="商品" min-width="240"
          ><template #default="{ row }"
            ><router-link class="admin-product" :to="'/product/' + row.id"
              ><img
                v-if="row.images"
                :src="row.images.split(',')[0]"
                alt=""
              />{{ row.title }}</router-link
            ></template
          ></el-table-column
        >
        <el-table-column prop="price" label="价格" width="100">
          <template #default="{ row }">￥{{ row.price }}</template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)" size="small">{{
              statusText(row.status)
            }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="viewCount" label="浏览量" width="100" />
        <el-table-column prop="createTime" label="发布时间" width="180" />
        <el-table-column label="操作" width="200">
          <template #default="{ row }">
            <el-button size="small" type="warning" @click="toggleStatus(row)">{{
              row.status === "BLOCKED" ? "解除下架" : "违规下架"
            }}</el-button>
            <el-button
              :disabled="['RESERVED', 'BLOCKED'].includes(row.status)"
              size="small"
              type="danger"
              @click="handleDelete(row)"
              >删除</el-button
            >
          </template>
        </el-table-column>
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
import { cellLabel } from "../components/adminTable";
import { ref, onMounted } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import request from "../api/request";

const products = ref([]);
const loading = ref(false);
const total = ref(0);
const currentPage = ref(1);
const pageSize = 20;
const keyword = ref("");

onMounted(() => fetchData());

function statusText(s) {
  return (
    {
      RESERVED: "已预约",
      SELLING: "出售中",
      SOLD: "已售出",
      TAKEN_DOWN: "已下架",
      BLOCKED: "违规下架",
    }[s] || s
  );
}
function statusType(s) {
  return (
    {
      RESERVED: "warning",
      SELLING: "success",
      SOLD: "info",
      TAKEN_DOWN: "info",
      BLOCKED: "danger",
    }[s] || "info"
  );
}

async function fetchData() {
  loading.value = true;
  try {
    const res = await request.get("/admin/products", {
      params: {
        page: currentPage.value,
        pageSize,
        keyword: keyword.value || undefined,
      },
    });
    products.value = res.data?.records || [];
    total.value = res.data?.total || 0;
  } catch (e) {
  } finally {
    loading.value = false;
  }
}

async function toggleStatus(row) {
  const newStatus = row.status === "BLOCKED" ? "UNBLOCK" : "BLOCKED";
  try {
    await ElMessageBox.confirm(
      newStatus === "BLOCKED"
        ? "确认违规并下架该商品？卖家将无法自行恢复。"
        : "确认解除下架？商品将保持下架，卖家可自行重新上架。",
      "提示",
    );
    await request.put(
      "/admin/products/" + row.id + "/status?status=" + newStatus,
    );
    ElMessage.success("操作成功");
    await fetchData();
  } catch (e) {}
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm("确定删除该商品？", "警告", {
      confirmButtonText: "确认删除",
      type: "warning",
    });
    await request.delete("/admin/products/" + row.id);
    ElMessage.success("已删除");
    await fetchData();
  } catch (e) {}
}
</script>
