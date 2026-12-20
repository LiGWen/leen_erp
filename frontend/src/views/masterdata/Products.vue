<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { productApi } from '@/api/erp'
import type { Product } from '@/types'
import { percent, yuan, toNumber } from '@/utils/format'
import { useAuthStore } from '@/stores/auth'
import { usePager } from '@/composables/usePager'
import PageHeader from '@/components/PageHeader.vue'
import PagerBar from '@/components/PagerBar.vue'
import StatCard from '@/components/StatCard.vue'
import StatusTag from '@/components/StatusTag.vue'

const auth = useAuthStore()
const canManage = computed(() => auth.can('master:manage'))

const loading = ref(false)
const saving = ref(false)
const rows = ref<Product[]>([])
const categories = ref<string[]>([])
const keyword = ref('')
const category = ref('')
const typeFilter = ref('ALL')

const filtered = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  return rows.value.filter((p) => {
    if (typeFilter.value !== 'ALL') {
      if (typeFilter.value === 'GOODS' && p.productType !== 'GOODS') return false
      if (typeFilter.value === 'SERVICE' && p.productType !== 'SERVICE') return false
      if (typeFilter.value === 'LOW' && !(p.productType === 'GOODS' && p.safetyStock > 0)) return false
    }
    if (category.value && p.category !== category.value) return false
    if (!kw) return true
    return [p.sku, p.name, p.spec || '', p.category || ''].some((v) => String(v).toLowerCase().includes(kw))
  })
})

const { page, pageSize, total, paged } = usePager(filtered, { resetOn: [typeFilter, category, keyword] })

const stats = computed(() => {
  const list = rows.value
  const goods = list.filter((p) => p.productType === 'GOODS')
  const services = list.filter((p) => p.productType === 'SERVICE')
  return {
    total: list.length,
    goods: goods.length,
    services: services.length,
    active: list.filter((p) => p.status === 'ACTIVE').length,
    avgTax: list.length ? list.reduce((s, p) => s + toNumber(p.taxRate), 0) / list.length * 100 : 0,
    avgMargin: goods.length
      ? goods.reduce((s, p) => s + (toNumber(p.salePrice) ? ((toNumber(p.salePrice) - toNumber(p.standardCost)) / toNumber(p.salePrice)) * 100 : 0), 0) / goods.length
      : 0
  }
})

/* ---------- 新建 / 编辑 ---------- */
const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const form = reactive({
  sku: '',
  name: '',
  category: '',
  spec: '',
  unit: '个',
  productType: 'GOODS',
  salePrice: 0,
  purchasePrice: 0,
  standardCost: 0,
  taxPercent: 13,
  safetyStock: 0,
  maxStock: 0,
  status: 'ACTIVE',
  remark: ''
})

function openCreate() {
  editingId.value = null
  form.sku = ''
  form.name = ''
  form.category = categories.value[0] || ''
  form.spec = ''
  form.unit = '个'
  form.productType = 'GOODS'
  form.salePrice = 0
  form.purchasePrice = 0
  form.standardCost = 0
  form.taxPercent = 13
  form.safetyStock = 0
  form.maxStock = 0
  form.status = 'ACTIVE'
  form.remark = ''
  dialogVisible.value = true
}

function openEdit(row: Product) {
  editingId.value = row.id
  form.sku = row.sku
  form.name = row.name
  form.category = row.category || ''
  form.spec = row.spec || ''
  form.unit = row.unit || '个'
  form.productType = row.productType
  form.salePrice = toNumber(row.salePrice)
  form.purchasePrice = toNumber(row.purchasePrice)
  form.standardCost = toNumber(row.standardCost)
  form.taxPercent = Math.round(toNumber(row.taxRate) * 10000) / 100
  form.safetyStock = toNumber(row.safetyStock)
  form.maxStock = toNumber(row.maxStock)
  form.status = row.status
  form.remark = row.remark || ''
  dialogVisible.value = true
}

async function submitForm() {
  if (!form.sku.trim()) return ElMessage.warning('请填写商品编码')
  if (!form.name.trim()) return ElMessage.warning('请填写商品名称')
  saving.value = true
  try {
    const payload = {
      sku: form.sku.trim().toUpperCase(),
      name: form.name.trim(),
      category: form.category || null,
      spec: form.spec || null,
      unit: form.unit || null,
      productType: form.productType,
      salePrice: toNumber(form.salePrice),
      purchasePrice: toNumber(form.purchasePrice),
      standardCost: toNumber(form.standardCost),
      taxRate: toNumber(form.taxPercent) / 100,
      safetyStock: toNumber(form.safetyStock),
      maxStock: toNumber(form.maxStock),
      status: form.status,
      remark: form.remark || null
    }
    if (editingId.value) {
      await productApi.update(editingId.value, payload)
      ElMessage.success('商品已更新')
    } else {
      await productApi.create(payload)
      ElMessage.success('商品已创建')
    }
    dialogVisible.value = false
    await load()
  } catch (_) {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

async function load() {
  loading.value = true
  try {
    const [list, cats] = await Promise.all([productApi.list(), productApi.categories().catch(() => [])])
    rows.value = list
    categories.value = cats
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div>
    <PageHeader title="商品中心" subtitle="统一管理实物商品与服务类商品的价格、税率、库存上下限，是所有业务单据的商品主数据">
      <el-button @click="load"><el-icon><Refresh /></el-icon> 刷新</el-button>
      <el-button v-if="canManage" type="primary" @click="openCreate"><el-icon><Plus /></el-icon> 新建商品</el-button>
    </PageHeader>

    <div class="grid-12 mb-16">
      <div class="col-3">
        <StatCard label="商品总数" :value="`${stats.total} 个`" icon="Goods" tone="indigo" :sub="`实物 ${stats.goods} 个 · 服务 ${stats.services} 个`" />
      </div>
      <div class="col-3">
        <StatCard label="启用中商品" :value="`${stats.active} 个`" icon="CircleCheck" tone="emerald" sub="停用商品不可在新单据中选择" />
      </div>
      <div class="col-3">
        <StatCard label="实物商品平均毛利率" :value="percent(stats.avgMargin)" icon="PieChart" tone="cyan" sub="按销售价与标准成本估算" />
      </div>
      <div class="col-3">
        <StatCard label="平均税率" :value="percent(stats.avgTax, 2)" icon="Percent" tone="violet" sub="开票时作为默认销项 / 进项税率" />
      </div>
    </div>

    <div class="app-card flush">
      <div class="toolbar" style="padding: 16px 20px 0; margin-bottom: 12px">
        <div class="filter-pills">
          <button type="button" class="filter-pill" :class="{ active: typeFilter === 'ALL' }" @click="typeFilter = 'ALL'">全部</button>
          <button type="button" class="filter-pill" :class="{ active: typeFilter === 'GOODS' }" @click="typeFilter = 'GOODS'">实物商品</button>
          <button type="button" class="filter-pill" :class="{ active: typeFilter === 'SERVICE' }" @click="typeFilter = 'SERVICE'">服务</button>
          <button type="button" class="filter-pill" :class="{ active: typeFilter === 'LOW' }" @click="typeFilter = 'LOW'">设置安全库存</button>
        </div>
        <div class="spacer"></div>
        <el-select v-model="category" placeholder="全部分类" clearable style="width: 150px">
          <el-option v-for="c in categories" :key="c" :label="c" :value="c" />
        </el-select>
        <el-input v-model="keyword" class="search" placeholder="搜索商品名称 / 编码 / 规格" clearable>
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
      </div>

      <el-table :data="paged" v-loading="loading" size="large" style="width: 100%" empty-text="暂无商品">
        <el-table-column label="商品" min-width="250">
          <template #default="{ row }">
            <div class="table-product">
              <span class="sku-badge">{{ row.sku.slice(0, 2) }}</span>
              <div class="grow">
                <div class="strong" style="font-size: 13px">{{ row.name }}</div>
                <div class="faint" style="font-size: 11.5px">{{ row.sku }} · {{ row.spec || '无规格' }} · 单位 {{ row.unit || '—' }}</div>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="分类" width="110">
          <template #default="{ row }"><span class="chip">{{ row.category || '未分类' }}</span></template>
        </el-table-column>
        <el-table-column label="类型" width="90">
          <template #default="{ row }"><StatusTag :status="row.productType" /></template>
        </el-table-column>
        <el-table-column label="销售价" width="110" align="right">
          <template #default="{ row }"><span class="money strong">{{ yuan(row.salePrice) }}</span></template>
        </el-table-column>
        <el-table-column label="采购价" width="110" align="right">
          <template #default="{ row }"><span class="money">{{ yuan(row.purchasePrice) }}</span></template>
        </el-table-column>
        <el-table-column label="标准成本" width="110" align="right">
          <template #default="{ row }"><span class="money">{{ yuan(row.standardCost) }}</span></template>
        </el-table-column>
        <el-table-column label="税率" width="76" align="right">
          <template #default="{ row }"><span class="money">{{ percent(row.taxRate * 100, 0) }}</span></template>
        </el-table-column>
        <el-table-column label="安全 / 上限库存" width="130" align="right">
          <template #default="{ row }">
            <template v-if="row.productType === 'GOODS'">
              <span class="money">{{ toNumber(row.safetyStock) || '—' }}</span>
              <span class="faint"> / {{ toNumber(row.maxStock) || '—' }}</span>
            </template>
            <span v-else class="faint">不适用</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="80">
          <template #default="{ row }"><StatusTag :status="row.status" /></template>
        </el-table-column>
        <el-table-column v-if="canManage" label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <button class="link-btn" type="button" @click="openEdit(row)">编辑</button>
          </template>
        </el-table-column>
      </el-table>
      <PagerBar v-model:page="page" v-model:page-size="pageSize" :total="total" unit="个" />
    </div>

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑商品' : '新建商品'" width="780px" top="6vh" :close-on-click-modal="false">
      <el-form label-position="top">
        <div class="three-col-form">
          <el-form-item label="商品编码" required>
            <el-input v-model="form.sku" placeholder="如 FG-RT400" />
          </el-form-item>
          <el-form-item label="商品名称" required>
            <el-input v-model="form.name" placeholder="商品全称" />
          </el-form-item>
          <el-form-item label="商品类型" required>
            <el-select v-model="form.productType" style="width: 100%">
              <el-option label="实物商品（参与库存）" value="GOODS" />
              <el-option label="服务（不参与库存）" value="SERVICE" />
            </el-select>
          </el-form-item>
          <el-form-item label="商品分类">
            <el-select v-model="form.category" placeholder="选择或输入新分类" filterable allow-create default-first-option style="width: 100%">
              <el-option v-for="c in categories" :key="c" :label="c" :value="c" />
            </el-select>
          </el-form-item>
          <el-form-item label="规格型号">
            <el-input v-model="form.spec" placeholder="选填" />
          </el-form-item>
          <el-form-item label="计量单位">
            <el-input v-model="form.unit" placeholder="个 / 台 / 套 / 小时" />
          </el-form-item>
          <el-form-item label="销售价（元）" required>
            <el-input-number v-model="form.salePrice" :min="0" :precision="2" :controls="false" style="width: 100%" />
          </el-form-item>
          <el-form-item label="采购价（元）" required>
            <el-input-number v-model="form.purchasePrice" :min="0" :precision="2" :controls="false" style="width: 100%" />
          </el-form-item>
          <el-form-item label="标准成本（元）">
            <el-input-number v-model="form.standardCost" :min="0" :precision="2" :controls="false" style="width: 100%" />
          </el-form-item>
          <el-form-item label="税率（%）">
            <el-input-number v-model="form.taxPercent" :min="0" :max="50" :precision="2" :controls="false" style="width: 100%" />
          </el-form-item>
          <el-form-item label="安全库存">
            <el-input-number v-model="form.safetyStock" :min="0" :precision="2" :controls="false" style="width: 100%" :disabled="form.productType === 'SERVICE'" />
          </el-form-item>
          <el-form-item label="库存上限">
            <el-input-number v-model="form.maxStock" :min="0" :precision="2" :controls="false" style="width: 100%" :disabled="form.productType === 'SERVICE'" />
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="form.status" style="width: 100%">
              <el-option label="启用" value="ACTIVE" />
              <el-option label="停用" value="INACTIVE" />
            </el-select>
          </el-form-item>
          <el-form-item label="备注" style="grid-column: span 2">
            <el-input v-model="form.remark" placeholder="选填" />
          </el-form-item>
        </div>
        <div class="faint" style="font-size: 12px; line-height: 1.7">
          实物商品参与库存核算、BOM 与生产制造；服务类商品仅用于销售报价与开票，不产生库存流水。安全库存用于低库存预警与智能补货测算。
        </div>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">{{ editingId ? '保存修改' : '创建商品' }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>
