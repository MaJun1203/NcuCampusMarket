<template>
  <section class="workspace publish-page">
    <header class="page-heading">
      <h2>{{ editMode ? "编辑商品" : "发布新商品" }}</h2>
      <button class="back-link" @click="$router.back()">取消</button>
    </header>
    <el-form
      ref="formRef"
      :model="form"
      :rules="rules"
      label-position="top"
      class="editor"
    >
      <div>
        <section class="surface">
          <h3>商品图片</h3>
          <input
            type="file"
            ref="fileInputEl"
            multiple
            hidden
            accept="image/jpeg,image/png,image/webp"
            @change="upload($event.target.files)"
          />
          <button
            type="button"
            class="drop"
            :class="{ over: dragging }"
            :disabled="uploading"
            @dragover.prevent="dragging = true"
            @dragleave="dragging = false"
            @drop.prevent="upload($event.dataTransfer.files)"
            @click="fileInputEl.click()"
          >
            <el-icon size="31"><UploadFilled /></el-icon
            ><b>{{ uploading ? "上传中…" : "选择图片，或拖到这里" }}</b
            ><span class="muted">JPG、PNG、WebP · 每张最多 5 MB</span>
          </button>
          <div class="photos" v-if="imageList.length">
            <div v-for="(img, i) in imageList" :key="img + i">
              <img :src="img" alt="商品照片" /><button
                type="button"
                @click="cover(i)"
              >
                {{ i ? "设为封面" : "封面" }}</button
              ><button
                type="button"
                aria-label="删除图片"
                @click="removeImage(i)"
              >
                ×
              </button>
            </div>
          </div>
        </section>
        <section class="surface">
          <h3>商品信息</h3>
          <el-form-item label="商品标题" prop="title"
            ><el-input
              v-model="form.title"
              placeholder="请输入商品标题"
            /><el-button text type="primary" @click="handleGenerateTitle"
              >AI 生成</el-button
            ></el-form-item
          >
          <div class="fields">
            <el-form-item label="商品分类" prop="categoryId">
              <el-select
                v-model="form.categoryId"
                placeholder="请选择分类"
                style="width: 100%"
              >
                <el-option
                  v-for="c in categories"
                  :key="c.id"
                  :label="c.name"
                  :value="c.id"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="成色" prop="condition">
              <el-select
                v-model="form.condition"
                placeholder="请选择成色"
                style="width: 100%"
              >
                <el-option label="全新" value="全新" />
                <el-option label="几乎全新" value="几乎全新" />
                <el-option label="轻微使用痕迹" value="轻微使用痕迹" />
                <el-option label="明显使用痕迹" value="明显使用痕迹" />
                <el-option label="其他" value="其他" />
              </el-select>
            </el-form-item>
          </div>
          <el-form-item label="商品描述" prop="description"
            ><el-input
              v-model="form.description"
              type="textarea"
              :rows="4"
              placeholder="写下使用情况、配件和方便面交的地点"
            /><el-button text type="primary" @click="handleOptimizeDesc"
              >AI 优化描述</el-button
            ></el-form-item
          >
        </section>
        <section class="surface">
          <h3>定价</h3>
          <div class="fields">
            <el-form-item label="原价（元）" prop="originalPrice"
              ><el-input-number
                v-model="form.originalPrice"
                :precision="2"
                :min="0"
                :step="50"
            /></el-form-item>
            <el-form-item label="售价（元）" prop="price"
              ><el-input-number
                v-model="form.price"
                :precision="2"
                :min="0.01"
                :step="10"
            /></el-form-item>
          </div>
          <el-button type="primary" plain @click="handlePriceSuggestion"
            >AI 估价</el-button
          >
        </section>
      </div>
      <aside class="surface preview">
        <p class="eyebrow">实时预览</p>
        <div class="listing-art">
          <img v-if="imageList.length" :src="imageList[0]" alt="封面" /><el-icon
            v-else
            size="45"
            ><Picture
          /></el-icon>
        </div>
        <h3>{{ form.title || "商品标题" }}</h3>
        <p class="muted">
          {{
            categories.find((c) => c.id === form.categoryId)?.name || "未选分类"
          }}
          · {{ form.condition || "未选成色" }}
        </p>
        <strong class="amount">¥ {{ form.price ?? "—" }}</strong>
        <p class="description">{{ form.description }}</p>
        <el-button
          size="large"
          type="primary"
          :disabled="uploading"
          :loading="submitting"
          @click="handleSubmit"
          >{{ editMode ? "保存修改" : "发布商品" }}</el-button
        >
      </aside></el-form
    >
    <!-- AI Price Suggestion Dialog -->
    <el-dialog v-model="showPriceDialog" title="AI估价建议" width="420px">
      <div v-if="priceData">
        <div
          style="
            background: #f5f7fa;
            padding: 12px;
            border-radius: 8px;
            margin-bottom: 16px;
            font-size: 13px;
            color: #606266;
          "
        >
          <span
            >原价 <strong>￥{{ form.originalPrice }}</strong></span
          >
          <span style="margin: 0 12px">|</span>
          <span
            >成色 <strong>{{ form.condition }}</strong></span
          >
          <span style="margin: 0 12px">|</span>
          <span
            >分类 <strong>{{ priceCategoryLabel }}</strong></span
          >
        </div>
        <p style="font-size: 14px; color: #606266; margin-bottom: 6px">
          建议售价
        </p>
        <p style="margin: 0 0 8px 0">
          <strong style="color: #e6a23c; font-size: 28px"
            >￥{{ priceData.suggestedPrice }}</strong
          >
        </p>
        <p style="color: #909399; font-size: 13px">
          参考范围: {{ priceData.priceRange }}
        </p>
        <p
          style="
            color: #909399;
            font-size: 12px;
            margin-top: 10px;
            border-top: 1px solid #ebeef5;
            padding-top: 10px;
          "
        >
          {{ priceData.referenceNote }}
        </p>
        <div style="margin-top: 18px; display: flex; gap: 10px">
          <el-button
            type="primary"
            @click="
              form.price = priceData.suggestedPrice;
              showPriceDialog = false;
            "
            >采纳此价格</el-button
          >
          <el-button @click="showPriceDialog = false">自行填写</el-button>
        </div>
      </div>
    </el-dialog>
  </section>
</template>
<script setup>
import { ref, reactive, onMounted } from "vue";
import { useRouter, useRoute } from "vue-router";
import { ElMessage } from "element-plus";
import {
  publishProduct,
  updateProduct,
  getProductDetail,
} from "../api/product";
import { getCategoryList } from "../api/category";
import {
  generateTitle,
  optimizeDescription,
  getPriceSuggestion,
} from "../api/ai";
import request from "../api/request";

const router = useRouter();
const route = useRoute();
const formRef = ref(null);
const categories = ref([]);
const submitting = ref(false);
const editMode = ref(false);
const productId = ref(null);
const showPriceDialog = ref(false);
const priceData = ref(null);
const priceCategoryLabel = ref("未指定");
const imageList = ref([]);
const form = reactive({
  title: "",
  description: "",
  price: null,
  originalPrice: null,
  categoryId: null,
  condition: "",
  images: "",
});

const rules = {
  title: [{ required: true, message: "请输入商品标题", trigger: "blur" }],
  categoryId: [
    { required: true, message: "请选择商品分类", trigger: "change" },
  ],
  description: [{ required: true, message: "请输入商品描述", trigger: "blur" }],
  originalPrice: [
    { required: true, message: "请输入购买时的原价", trigger: "blur" },
  ],
  condition: [{ required: true, message: "请选择商品成色", trigger: "change" }],
  price: [{ required: true, message: "请输入商品售价", trigger: "blur" }],
};

onMounted(async () => {
  try {
    const res = await getCategoryList();
    categories.value = res.data || [];
  } catch (e) {}

  if (route.query.edit) {
    editMode.value = true;
    productId.value = route.query.edit;
    try {
      const res = await getProductDetail(productId.value);
      const p = res.data;
      form.title = p.title || "";
      form.description = p.description || "";
      form.price = p.price;
      form.originalPrice = p.originalPrice;
      form.categoryId = p.categoryId;
      form.condition = p.condition || "";
      form.images = p.images || "";
      imageList.value = form.images
        ? form.images.split(",").filter(Boolean)
        : [];
    } catch (e) {
      ElMessage.error("加载商品信息失败");
    }
  }
});

async function handleGenerateTitle() {
  if (!form.description && !form.categoryId) {
    return ElMessage.warning("请先填写商品描述或选择分类");
  }
  try {
    const cat = categories.value.find((c) => c.id === form.categoryId);
    const res = await generateTitle({
      description: form.description,
      category: cat?.name,
    });
    form.title = res.data.title;
    ElMessage.success("AI生成成功");
  } catch (e) {}
}

async function handleOptimizeDesc() {
  if (!form.description) return ElMessage.warning("请先填写商品描述");
  try {
    const res = await optimizeDescription({
      description: form.description,
      condition: form.condition,
    });
    form.description = res.data.description;
    ElMessage.success("AI生成成功");
  } catch (e) {}
}

const fileInputEl = ref(null);
const uploading = ref(false);
const dragging = ref(false);
async function upload(files) {
  dragging.value = false;
  if (uploading.value) return;
  uploading.value = true;
  try {
    for (const file of Array.from(files)) {
      if (!beforeUpload(file)) continue;
      const body = new FormData();
      body.append("file", file);
      try {
        const res = await request.post("/file/upload", body);
        imageList.value.push(res.data);
        form.images = imageList.value.join(",");
      } catch {
        ElMessage.error(file.name + " 上传失败");
      }
    }
  } finally {
    uploading.value = false;
    fileInputEl.value.value = "";
  }
}
function cover(i) {
  imageList.value.unshift(...imageList.value.splice(i, 1));
  form.images = imageList.value.join(",");
}
function beforeUpload(file) {
  const validTypes = ["image/jpeg", "image/png", "image/webp"];
  if (!validTypes.includes(file.type)) {
    ElMessage.error("仅支持 jpg/png/webp 格式");
    return false;
  }
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.error("图片大小不能超过 5MB");
    return false;
  }
  return true;
}

function removeImage(idx) {
  imageList.value.splice(idx, 1);
  form.images = imageList.value.join(",");
}

async function handlePriceSuggestion() {
  if (!form.originalPrice || form.originalPrice <= 0) {
    return ElMessage.warning("请先填写购买时的原价");
  }
  if (!form.condition) {
    return ElMessage.warning("请选择商品成色");
  }
  try {
    const cat = categories.value.find((c) => c.id === form.categoryId);
    priceCategoryLabel.value = cat?.name || "未指定";
    const res = await getPriceSuggestion({
      category: cat?.name,
      condition: form.condition,
      originalPrice: form.originalPrice,
    });
    priceData.value = res.data;
    showPriceDialog.value = true;
  } catch (e) {}
}

async function handleSubmit() {
  const valid = await formRef.value.validate().catch(() => {});
  if (!valid) return;
  submitting.value = true;
  try {
    if (editMode.value) {
      await updateProduct(productId.value, form);
      ElMessage.success("修改成功");
    } else {
      await publishProduct(form);
      ElMessage.success("发布成功");
    }
    router.push("/my/products");
  } catch (e) {
    ElMessage.error(e?.response?.data?.message || "提交失败，请稍后重试");
  } finally {
    submitting.value = false;
  }
}
</script>
