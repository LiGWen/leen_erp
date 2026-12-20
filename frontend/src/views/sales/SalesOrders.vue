<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { salesApi, partnerApi, productApi, warehouseApi } from '@/api/erp'
import type { Partner, Product, SalesOrder, Warehouse } from '@/types'
import { dateText, dateTimeText, money, percent, qty, todayIso, yuan, toNumber } from '@/utils/format'
import { useAuthStore } from '@/stores/auth'
import { usePager } from '@/composables/usePager'
import PageHeader from '@/components/PageHeader.vue'
import PagerBar from '@/components/PagerBar.vue'
import StatusTag from '@/components/StatusTag.vue'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const canManage = computed(() => auth.can('sales:manage'))

const loading = ref(false)
const saving = ref(false)
const orders = ref<SalesOrder[]>([])
const statusFilter = ref('ALL')
const keyword = ref('')

const customers = ref<Partner[]>([])
const products = ref<Product[]>([])
const warehouses = ref<Warehouse[]>([])

const statuses = [
  { key: 'ALL', label: '全部' },
  { key: 'DRAFT', label: '草稿' },
  { key: 'CONFIRMED', label: '待发货' },
  { key: 'SHIPPED', label: '已发货' },
  { key: 'CANCELLED', label: '已取消' }
]

const filtered = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  return orders.value.filter((o) => {
    if (statusFilter.value !== 'ALL' && o.status !== statusFilter.value) return false
    if (!kw) return true
    return [o.orderNo, o.customerName, o.salesperson || '', o.remark || ''].some((v) => v.toLowerCase().includes(kw))
  })
})

const { page, pageSize, total, paged } = usePager(filtered, { resetOn: [statusFilter, keyword] })

const stats = computed(() => {
  const valid = orders.value.filter((o) => o.status !== 'CANCELLED')
  const sum = (arr: SalesOrder[]) => arr.reduce((s, o) => s + toNumber(o.totalAmount), 0)
  return {
    totalCount: valid.length,
    totalAmount: sum(valid),
    draftCount: orders.value.filter((o) => o.status === 'DRAFT').length,
    draftAmount: sum(orders.value.filter((o) => o.status === 'DRAFT')),
    confirmedCount: orders.value.filter((o) => o.status === 'CONFIRMED').length,
    confirmedAmount: sum(orders.value.filter((o) => o.status === 'CONFIRMED')),
    shippedCount: orders.value.filter((o) => o.status === 'SHIPPED').length,
    shippedAmount: sum(orders.value.filter((o) => o.status === 'SHIPPED')),
    grossProfit: valid.reduce((s, o) => s + toNumber(o.grossProfit), 0)
  }
})

/* ---------- 详情 ---------- */
const detailVisible = ref(false)
const detail = ref<SalesOrder | null>(null)
const detailLoading = ref(false)

async function openDetail(row: SalesOrder) {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = row
  try {
    detail.value = await salesApi.get(row.id)
  } finally {
    detailLoading.value = false
  }
}

async function refreshDetail(id: number) {
  if (detailVisible.value && detail.value?.id === id) {
    detail.value = await salesApi.get(id).catch(() => detail.value)
  }
}

/* ---------- 新建 / 编辑 ---------- */
const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const form = reactive({
  customerId: null as number | null,
  warehouseId: null as number | null,
  orderDate: todayIso(),
  deliveryDate: '',
  salesperson: '',
  remark: '',
  lines: [] as { productId: number | null; quantity: number; unitPrice: number; taxPercent: number }[]
})

const selectedCustomer = computed(() => customers.value.find((c) => c.id === form.customerId) || null)

function productById(id: number | null) {
  return products.value.find((p) => p.id === id) || null
}

function calcLine(line: { productId: number | null; quantity: number; unitPrice: number; taxPercent: number }) {
  const net = toNumber(line.quantity) * toNumber(line.unitPrice)
  const tax = net * (toNumber(line.taxPercent) / 100)
  return { net, tax, gross: net + tax }
}

const formTotals = computed(() => {
  const net = form.lines.reduce((s, l) => s + calcLine(l).net, 0)
  const tax = form.lines.reduce((s, l) => s + calcLine(l).tax, 0)
  return { net, tax, gross: net + tax, qty: form.lines.reduce((s, l) => s + toNumber(l.quantity), 0) }
})

function addLine() {
  form.lines.push({ productId: null, quantity: 1, unitPrice: 0, taxPercent: 13 })
}

function removeLine(index: number) {
  form.lines.splice(index, 1)
}

function onProductChange(line: { productId: number | null; quantity: number; unitPrice: number; taxPercent: number }) {
  const p = productById(line.productId)
  if (p) {
    line.unitPrice = toNumber(p.salePrice)
    line.taxPercent = Math.round(toNumber(p.taxRate) * 10000) / 100
    if (!line.quantity) line.quantity = 1
  }
}

function openCreate() {
  editingId.value = null
  form.customerId = null
  form.warehouseId = warehouses.value.find((w) => w.defaultFlag)?.id || warehouses.value[0]?.id || null
  form.orderDate = todayIso()
  form.deliveryDate = ''
  form.salesperson = auth.displayName
  form.remark = ''
  form.lines = [{ productId: null, quantity: 1, unitPrice: 0, taxPercent: 13 }]
  dialogVisible.value = true
}

async function openEdit(row: SalesOrder) {
  detailLoading.value = true
  try {
    const full = await salesApi.get(row.id)
    editingId.value = full.id
    form.customerId = full.customerId
    form.warehouseId = full.warehouseId
    form.orderDate = dateText(full.orderDate)
    form.deliveryDate = full.deliveryDate ? dateText(full.deliveryDate) : ''
    form.salesperson = full.salesperson || ''
    form.remark = full.remark || ''
    form.lines = full.lines.map((l) => ({
      productId: l.productId,
      quantity: toNumber(l.quantity),
      unitPrice: toNumber(l.unitPrice),
      taxPercent: Math.round(toNumber(l.taxRate) * 10000) / 100
    }))
    dialogVisible.value = true
  } finally {
    detailLoading.value = false
  }
}

async function submitForm() {
  if (!form.customerId) return ElMessage.warning('请选择客户')
  if (!form.warehouseId) return ElMessage.warning('请选择发货仓库')
  if (!form.lines.length) return ElMessage.warning('请至少添加一行商品明细')
  for (let i = 0; i < form.lines.length; i++) {
    const l = form.lines[i]
    if (!l.productId) return ElMessage.warning(`第 ${i + 1} 行尚未选择商品`)
    if (toNumber(l.quantity) <= 0) return ElMessage.warning(`第 ${i + 1} 行数量必须大于 0`)
  }
  const payload = {
    customerId: form.customerId,
    warehouseId: form.warehouseId,
    orderDate: form.orderDate || null,
    deliveryDate: form.deliveryDate || null,
    salesperson: form.salesperson || null,
    remark: form.remark || null,
    lines: form.lines.map((l) => ({
      productId: l.productId,
      quantity: l.quantity,
      unitPrice: l.unitPrice,
      taxRate: toNumber(l.taxPercent) / 100
    }))
  }
  saving.value = true
  try {
    if (editingId.value) {
      const updated = await salesApi.update(editingId.value, payload)
      ElMessage.success(`订单 ${updated.orderNo} 已更新`)
    } else {
      const created = await salesApi.create(payload)
      ElMessage.success(`订单 ${created.orderNo} 已创建`)
      statusFilter.value = 'ALL'
    }
    dialogVisible.value = false
    await load()
  } catch (_) {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

/* ---------- 状态流转 ---------- */
async function confirmOrder(row: SalesOrder) {
  try {
    await ElMessageBox.confirm(
      `确认订单 ${row.orderNo}？系统将校验客户授信额度（${selectedText(row)}），并为实物商品预占库存。`,
      '确认销售订单',
      { type: 'info', confirmButtonText: '确认订单', cancelButtonText: '取消' }
    )
  } catch (_) {
    return
  }
  try {
    await salesApi.confirm(row.id)
    ElMessage.success('订单已确认，库存已预占')
    await load()
    refreshDetail(row.id)
  } catch (_) {
    // 拦截器已提示（如授信不足、库存不足）
  }
}

function selectedText(row: SalesOrder) {
  const c = customers.value.find((x) => x.id === row.customerId)
  return c ? `授信额度 ${yuan(c.creditLimit, 0)}` : '客户授信'
}

async function shipOrder(row: SalesOrder) {
  try {
    await ElMessageBox.confirm(
      `确认对订单 ${row.orderNo} 发货？系统将扣减库存、结转成本，并自动确认收入、销项税与应收账款。`,
      '发货出库',
      { type: 'info', confirmButtonText: '确认发货', cancelButtonText: '取消' }
    )
  } catch (_) {
    return
  }
  try {
    await salesApi.ship(row.id)
    ElMessage.success('发货完成，已生成应收与收入凭证')
    await load()
    refreshDetail(row.id)
  } catch (_) {
    // 拦截器已提示
  }
}

async function cancelOrder(row: SalesOrder) {
  try {
    await ElMessageBox.confirm(
      row.status === 'CONFIRMED' ? `取消订单 ${row.orderNo} 将释放已预占的库存，是否继续？` : `确定取消草稿订单 ${row.orderNo} 吗？`,
      '取消订单',
      { type: 'warning', confirmButtonText: '取消订单', cancelButtonText: '再想想' }
    )
  } catch (_) {
    return
  }
  try {
    await salesApi.cancel(row.id)
    ElMessage.success('订单已取消')
    await load()
    refreshDetail(row.id)
  } catch (_) {
    // 拦截器已提示
  }
}

async function load() {
  loading.value = true
  try {
    orders.value = await salesApi.list()
  } finally {
    loading.value = false
  }
}

async function loadRefs() {
  const [c, p, w] = await Promise.all([
    partnerApi.list({ type: 'CUSTOMER', status: 'ACTIVE' }),
    productApi.list({ status: 'ACTIVE' }),
    warehouseApi.list()
  ])
  customers.value = c
  products.value = p
  warehouses.value = w.filter((x) => x.status === 'ACTIVE')
}

onMounted(async () => {
  await Promise.all([load(), loadRefs()])
  if (route.query.create === '1' && canManage.value) {
    openCreate()
    router.replace('/sales/orders')
  }
})
</script>

<template>
  <div>
    <PageHeader title="销售订单" subtitle="从报价、审核、库存预占到发货确认收入，一条订单驱动销售与业财一体化闭环">
      <el-button @click="load"><el-icon><Refresh /></el-icon> 刷新</el-button>
      <el-button v-if="canManage" type="primary" @click="openCreate">
        <el-icon><Plus /></el-icon> 新建销售订单
      </el-button>
    </PageHeader>

    <div class="summary-strip">
      <div class="mini-stat">
        <div class="l">有效订单</div>
        <div class="v">{{ stats.totalCount }} <span class="unit">单</span></div>
        <div class="s">含税金额 {{ yuan(stats.totalAmount, 0) }}</div>
      </div>
      <div class="mini-stat">
        <div class="l">草稿待确认</div>
        <div class="v" style="color: #475569">{{ stats.draftCount }} <span class="unit">单</span></div>
        <div class="s">待确认金额 {{ yuan(stats.draftAmount, 0) }}</div>
      </div>
      <div class="mini-stat">
        <div class="l">已确认待发货</div>
        <div class="v" style="color: #0369a1">{{ stats.confirmedCount }} <span class="unit">单</span></div>
        <div class="s">已预占库存 · {{ yuan(stats.confirmedAmount, 0) }}</div>
      </div>
      <div class="mini-stat">
        <div class="l">已发货 · 累计毛利</div>
        <div class="v" style="color: #047857">{{ stats.shippedCount }} <span class="unit">单</span></div>
        <div class="s">发货金额 {{ yuan(stats.shippedAmount, 0) }} · 毛利 {{ yuan(stats.grossProfit, 0) }}</div>
      </div>
    </div>

    <div class="app-card flush">
      <div class="toolbar" style="padding: 16px 20px 0; margin-bottom: 12px">
        <div class="filter-pills">
          <button
            v-for="s in statuses"
            :key="s.key"
            type="button"
            class="filter-pill"
            :class="{ active: statusFilter === s.key }"
            @click="statusFilter = s.key"
          >
            {{ s.label }}
          </button>
        </div>
        <div class="spacer"></div>
        <el-input v-model="keyword" class="search" placeholder="搜索订单号 / 客户 / 业务员" clearable>
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
      </div>

      <el-table :data="paged" v-loading="loading" size="large" style="width: 100%" empty-text="暂无符合条件的销售订单">
        <el-table-column label="订单号 / 下单日期" min-width="190">
          <template #default="{ row }">
            <div class="strong" style="font-size: 13px; color: var(--ink)">{{ row.orderNo }}</div>
            <div class="faint" style="font-size: 12px; margin-top: 2px">{{ dateText(row.orderDate) }} · 交货 {{ dateText(row.deliveryDate) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="客户" min-width="200">
          <template #default="{ row }">
            <div class="strong" style="font-size: 13px">{{ row.customerName }}</div>
            <div class="faint" style="font-size: 12px; margin-top: 2px">{{ row.customerCode }} · 业务员 {{ row.salesperson || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="发货仓库" min-width="120">
          <template #default="{ row }"><span class="muted">{{ row.warehouseName }}</span></template>
        </el-table-column>
        <el-table-column label="数量" width="100" align="right">
          <template #default="{ row }">
            <span class="money">{{ qty(row.totalQuantity) }}</span>
            <span class="faint" style="font-size: 11.5px"> / {{ row.lines?.length || 0 }} 行</span>
          </template>
        </el-table-column>
        <el-table-column label="含税金额" width="140" align="right">
          <template #default="{ row }">
            <div class="money strong">{{ yuan(row.totalAmount) }}</div>
            <div class="faint" style="font-size: 11.5px">不含税 {{ yuan(row.netAmount, 0) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="毛利 / 毛利率" width="150" align="right">
          <template #default="{ row }">
            <template v-if="row.status === 'SHIPPED'">
              <div class="money strong" style="color: #047857">{{ yuan(row.grossProfit, 0) }}</div>
              <div class="faint" style="font-size: 11.5px">{{ percent(row.netAmount ? (row.grossProfit / row.netAmount) * 100 : 0) }}</div>
            </template>
            <span v-else class="faint">发货后核算</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="96">
          <template #default="{ row }">
            <StatusTag :status="row.status" :label="row.status === 'CONFIRMED' ? '待发货' : undefined" />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="250" fixed="right">
          <template #default="{ row }">
            <div class="op-cell">
              <button class="link-btn" type="button" @click="openDetail(row)">详情</button>
              <template v-if="canManage">
                <button v-if="row.status === 'DRAFT'" class="link-btn" type="button" @click="openEdit(row)">编辑</button>
                <button v-if="row.status === 'DRAFT'" class="link-btn" type="button" @click="confirmOrder(row)">确认</button>
                <button v-if="row.status === 'CONFIRMED'" class="link-btn" type="button" @click="shipOrder(row)">发货</button>
                <button v-if="row.status === 'DRAFT' || row.status === 'CONFIRMED'" class="link-btn" type="button" style="color: var(--rose)" @click="cancelOrder(row)">取消</button>
              </template>
            </div>
          </template>
        </el-table-column>
      </el-table>
      <PagerBar v-model:page="page" v-model:page-size="pageSize" :total="total" unit="单" />
    </div>

    <!-- 详情抽屉 -->
    <el-drawer v-model="detailVisible" size="720px" :title="detail ? `销售订单 ${detail.orderNo}` : '销售订单详情'">
      <div v-if="detail" v-loading="detailLoading">
        <div class="flex-between mb-16">
          <div class="flex gap-8">
            <StatusTag :status="detail.status" :label="detail.status === 'CONFIRMED' ? '待发货' : undefined" />
            <span class="chip">{{ detail.customerName }}</span>
            <span class="chip">{{ detail.warehouseName }}</span>
          </div>
          <div class="flex gap-8" v-if="canManage">
            <el-button v-if="detail.status === 'DRAFT'" size="small" @click="openEdit(detail)">编辑</el-button>
            <el-button v-if="detail.status === 'DRAFT'" size="small" type="primary" @click="confirmOrder(detail)">确认订单</el-button>
            <el-button v-if="detail.status === 'CONFIRMED'" size="small" type="primary" @click="shipOrder(detail)">确认发货</el-button>
            <el-button v-if="detail.status === 'DRAFT' || detail.status === 'CONFIRMED'" size="small" type="danger" plain @click="cancelOrder(detail)">取消</el-button>
          </div>
        </div>

        <div class="detail-kv">
          <div><div class="k">客户</div><div class="v">{{ detail.customerName }}（{{ detail.customerCode }}）</div></div>
          <div><div class="k">发货仓库</div><div class="v">{{ detail.warehouseName }}</div></div>
          <div><div class="k">下单日期</div><div class="v">{{ dateText(detail.orderDate) }}</div></div>
          <div><div class="k">约定交货日期</div><div class="v">{{ dateText(detail.deliveryDate) }}</div></div>
          <div><div class="k">业务员</div><div class="v">{{ detail.salesperson || '—' }}</div></div>
          <div><div class="k">含税金额</div><div class="v money">{{ yuan(detail.totalAmount) }}</div></div>
          <div><div class="k">不含税金额</div><div class="v money">{{ yuan(detail.netAmount) }}</div></div>
          <div><div class="k">税额</div><div class="v money">{{ yuan(detail.taxAmount) }}</div></div>
          <div><div class="k">结转成本</div><div class="v money">{{ detail.status === 'SHIPPED' ? yuan(detail.costAmount) : '发货时结转' }}</div></div>
          <div><div class="k">毛利</div><div class="v money" style="color: #047857">{{ detail.status === 'SHIPPED' ? yuan(detail.grossProfit) : '—' }}</div></div>
          <div style="grid-column: 1 / -1"><div class="k">备注</div><div class="v" style="font-weight: 500">{{ detail.remark || '—' }}</div></div>
        </div>

        <div class="timeline-box">
          <div class="timeline-item"><b>创建订单</b> · {{ dateTimeText(detail.createdAt) }}</div>
          <div v-if="detail.confirmedAt" class="timeline-item"><b>确认订单</b> · {{ dateTimeText(detail.confirmedAt) }}（校验授信并预占库存）</div>
          <div v-if="detail.shippedDate" class="timeline-item"><b>发货出库</b> · {{ dateText(detail.shippedDate) }}（结转成本、确认收入与应收）</div>
          <div v-if="detail.cancelledAt" class="timeline-item"><b>取消订单</b> · {{ dateTimeText(detail.cancelledAt) }}（释放预占库存）</div>
        </div>

        <div class="card-title" style="font-size: 13.5px; margin-bottom: 8px">商品明细</div>
        <el-table :data="detail.lines" size="small" border>
          <el-table-column label="商品" min-width="190">
            <template #default="{ row }">
              <div class="strong" style="font-size: 12.5px">{{ row.productName }}</div>
              <div class="faint" style="font-size: 11.5px">{{ row.sku }}</div>
            </template>
          </el-table-column>
          <el-table-column label="数量" width="80" align="right">
            <template #default="{ row }"><span class="money">{{ qty(row.quantity) }}</span></template>
          </el-table-column>
          <el-table-column label="单价" width="95" align="right">
            <template #default="{ row }"><span class="money">{{ money(row.unitPrice) }}</span></template>
          </el-table-column>
          <el-table-column label="税率" width="70" align="right">
            <template #default="{ row }"><span class="money">{{ percent(row.taxRate * 100, 0) }}</span></template>
          </el-table-column>
          <el-table-column label="不含税" width="100" align="right">
            <template #default="{ row }"><span class="money">{{ money(row.netAmount) }}</span></template>
          </el-table-column>
          <el-table-column label="价税合计" width="110" align="right">
            <template #default="{ row }"><span class="money strong">{{ money(row.amount) }}</span></template>
          </el-table-column>
        </el-table>
      </div>
    </el-drawer>

    <!-- 新建 / 编辑弹窗 -->
    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑销售订单' : '新建销售订单'" width="880px" top="5vh" :close-on-click-modal="false">
      <el-form label-position="top">
        <div class="three-col-form">
          <el-form-item label="客户" required>
            <el-select v-model="form.customerId" placeholder="请选择客户" filterable style="width: 100%">
              <el-option v-for="c in customers" :key="c.id" :label="`${c.name}（${c.code}）`" :value="c.id">
                <div class="flex-between" style="gap: 12px">
                  <span>{{ c.name }}</span>
                  <span class="faint" style="font-size: 11.5px">授信 {{ yuan(c.creditLimit, 0) }} · 账期 {{ c.settlementDays }} 天</span>
                </div>
              </el-option>
            </el-select>
          </el-form-item>
          <el-form-item label="发货仓库" required>
            <el-select v-model="form.warehouseId" placeholder="请选择仓库" style="width: 100%">
              <el-option v-for="w in warehouses" :key="w.id" :label="`${w.name}（${w.code}）`" :value="w.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="业务员">
            <el-input v-model="form.salesperson" placeholder="业务员姓名" />
          </el-form-item>
          <el-form-item label="下单日期">
            <el-date-picker v-model="form.orderDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
          </el-form-item>
          <el-form-item label="约定交货日期">
            <el-date-picker v-model="form.deliveryDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
          </el-form-item>
          <el-form-item label="备注">
            <el-input v-model="form.remark" placeholder="选填，如交期约定、特殊折扣说明" />
          </el-form-item>
        </div>

        <div v-if="selectedCustomer" class="mb-12" style="padding: 9px 12px; border-radius: 10px; background: #f8faff; font-size: 12px; color: var(--muted)">
          客户授信额度 <b class="money" style="color: var(--ink)">{{ yuan(selectedCustomer.creditLimit, 0) }}</b>，当前订单含税金额
          <b class="money" style="color: var(--ink)">{{ yuan(formTotals.gross) }}</b>，结算账期 {{ selectedCustomer.settlementDays }} 天。
        </div>

        <div class="line-editor">
          <div class="line-editor-head">
            <span>商品明细（{{ form.lines.length }} 行）</span>
            <el-button size="small" type="primary" plain @click="addLine"><el-icon><Plus /></el-icon> 添加商品</el-button>
          </div>
          <div v-if="!form.lines.length" class="empty-note" style="padding: 18px">请点击「添加商品」</div>
          <div v-for="(line, idx) in form.lines" :key="idx" class="line-row">
            <el-select v-model="line.productId" placeholder="选择商品" filterable size="default" @change="onProductChange(line)">
              <el-option v-for="p in products" :key="p.id" :label="`${p.name}（${p.sku}）`" :value="p.id" />
            </el-select>
            <el-input-number v-model="line.quantity" :min="0.0001" :precision="2" :controls="false" placeholder="数量" />
            <el-input-number v-model="line.unitPrice" :min="0" :precision="2" :controls="false" placeholder="含税单价" />
            <el-input-number v-model="line.taxPercent" :min="0" :max="50" :precision="0" :controls="false" placeholder="税率%" />
            <div class="amt">{{ yuan(calcLine(line).gross) }}</div>
            <el-icon style="cursor: pointer; color: var(--faint)" @click="removeLine(idx)"><Delete /></el-icon>
          </div>
          <div class="line-total">
            <span>不含税 <b>{{ yuan(formTotals.net) }}</b></span>
            <span>税额 <b>{{ yuan(formTotals.tax) }}</b></span>
            <span>价税合计 <b style="color: var(--primary-700)">{{ yuan(formTotals.gross) }}</b></span>
          </div>
        </div>
        <div class="faint" style="font-size: 11.5px; margin-top: 8px">
          第 3 列填写含税单价，第 4 列填写税率百分比（如 13）。保存为草稿后可随时修改；确认订单时系统会校验授信并预占库存。
        </div>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">{{ editingId ? '保存修改' : '创建订单' }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>
