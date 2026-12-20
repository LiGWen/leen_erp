<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { purchaseApi, partnerApi, productApi, warehouseApi } from '@/api/erp'
import type { Partner, Product, PurchaseOrder, Warehouse } from '@/types'
import { dateText, dateTimeText, money, percent, qty, todayIso, yuan, toNumber } from '@/utils/format'
import { useAuthStore } from '@/stores/auth'
import { usePager } from '@/composables/usePager'
import PageHeader from '@/components/PageHeader.vue'
import PagerBar from '@/components/PagerBar.vue'
import StatusTag from '@/components/StatusTag.vue'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const canManage = computed(() => auth.can('purchase:manage'))

const loading = ref(false)
const saving = ref(false)
const orders = ref<PurchaseOrder[]>([])
const statusFilter = ref('ALL')
const keyword = ref('')

const suppliers = ref<Partner[]>([])
const products = ref<Product[]>([])
const warehouses = ref<Warehouse[]>([])

const statuses = [
  { key: 'ALL', label: '全部' },
  { key: 'DRAFT', label: '草稿' },
  { key: 'CONFIRMED', label: '待到货' },
  { key: 'RECEIVED', label: '已入库' },
  { key: 'CANCELLED', label: '已取消' }
]

const filtered = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  return orders.value.filter((o) => {
    if (statusFilter.value !== 'ALL' && o.status !== statusFilter.value) return false
    if (!kw) return true
    return [o.orderNo, o.supplierName, o.buyer || '', o.remark || ''].some((v) => v.toLowerCase().includes(kw))
  })
})

const { page, pageSize, total, paged } = usePager(filtered, { resetOn: [statusFilter, keyword] })

const stats = computed(() => {
  const valid = orders.value.filter((o) => o.status !== 'CANCELLED')
  const sum = (arr: PurchaseOrder[]) => arr.reduce((s, o) => s + toNumber(o.totalAmount), 0)
  return {
    totalCount: valid.length,
    totalAmount: sum(valid),
    draftCount: orders.value.filter((o) => o.status === 'DRAFT').length,
    draftAmount: sum(orders.value.filter((o) => o.status === 'DRAFT')),
    confirmedCount: orders.value.filter((o) => o.status === 'CONFIRMED').length,
    confirmedAmount: sum(orders.value.filter((o) => o.status === 'CONFIRMED')),
    receivedCount: orders.value.filter((o) => o.status === 'RECEIVED').length,
    receivedAmount: sum(orders.value.filter((o) => o.status === 'RECEIVED'))
  }
})

/* ---------- 详情 ---------- */
const detailVisible = ref(false)
const detail = ref<PurchaseOrder | null>(null)
const detailLoading = ref(false)

async function openDetail(row: PurchaseOrder) {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = row
  try {
    detail.value = await purchaseApi.get(row.id)
  } finally {
    detailLoading.value = false
  }
}

async function refreshDetail(id: number) {
  if (detailVisible.value && detail.value?.id === id) {
    detail.value = await purchaseApi.get(id).catch(() => detail.value)
  }
}

/* ---------- 新建 / 编辑 ---------- */
const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const form = reactive({
  supplierId: null as number | null,
  warehouseId: null as number | null,
  orderDate: todayIso(),
  expectedDate: '',
  buyer: '',
  remark: '',
  lines: [] as { productId: number | null; quantity: number; unitPrice: number; taxPercent: number }[]
})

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
  return { net, tax, gross: net + tax }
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
    line.unitPrice = toNumber(p.purchasePrice)
    line.taxPercent = Math.round(toNumber(p.taxRate) * 10000) / 100
    if (!line.quantity) line.quantity = 1
  }
}

function openCreate() {
  editingId.value = null
  form.supplierId = null
  form.warehouseId = warehouses.value.find((w) => w.defaultFlag)?.id || warehouses.value[0]?.id || null
  form.orderDate = todayIso()
  form.expectedDate = ''
  form.buyer = auth.displayName
  form.remark = ''
  form.lines = [{ productId: null, quantity: 1, unitPrice: 0, taxPercent: 13 }]
  dialogVisible.value = true
}

async function openEdit(row: PurchaseOrder) {
  detailLoading.value = true
  try {
    const full = await purchaseApi.get(row.id)
    editingId.value = full.id
    form.supplierId = full.supplierId
    form.warehouseId = full.warehouseId
    form.orderDate = dateText(full.orderDate)
    form.expectedDate = full.expectedDate ? dateText(full.expectedDate) : ''
    form.buyer = full.buyer || ''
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
  if (!form.supplierId) return ElMessage.warning('请选择供应商')
  if (!form.warehouseId) return ElMessage.warning('请选择入库仓库')
  if (!form.lines.length) return ElMessage.warning('请至少添加一行商品明细')
  for (let i = 0; i < form.lines.length; i++) {
    const l = form.lines[i]
    if (!l.productId) return ElMessage.warning(`第 ${i + 1} 行尚未选择商品`)
    if (toNumber(l.quantity) <= 0) return ElMessage.warning(`第 ${i + 1} 行数量必须大于 0`)
  }
  const payload = {
    supplierId: form.supplierId,
    warehouseId: form.warehouseId,
    orderDate: form.orderDate || null,
    expectedDate: form.expectedDate || null,
    buyer: form.buyer || null,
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
      const updated = await purchaseApi.update(editingId.value, payload)
      ElMessage.success(`采购订单 ${updated.orderNo} 已更新`)
    } else {
      const created = await purchaseApi.create(payload)
      ElMessage.success(`采购订单 ${created.orderNo} 已创建`)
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
async function confirmOrder(row: PurchaseOrder) {
  try {
    await ElMessageBox.confirm(
      `确认采购订单 ${row.orderNo}？确认后可执行到货入库，系统将按不含税采购价增加库存并确认进项税与应付账款。`,
      '确认采购订单',
      { type: 'info', confirmButtonText: '确认订单', cancelButtonText: '取消' }
    )
  } catch (_) {
    return
  }
  try {
    await purchaseApi.confirm(row.id)
    ElMessage.success('采购订单已确认，等待到货入库')
    await load()
    refreshDetail(row.id)
  } catch (_) {
    // 拦截器已提示
  }
}

async function receiveOrder(row: PurchaseOrder) {
  try {
    await ElMessageBox.confirm(
      `确认采购订单 ${row.orderNo} 全部到货入库？系统将增加库存、按不含税金额确认存货成本与进项税，并生成应付账款与采购入库凭证。`,
      '到货入库',
      { type: 'info', confirmButtonText: '确认入库', cancelButtonText: '取消' }
    )
  } catch (_) {
    return
  }
  try {
    await purchaseApi.receive(row.id)
    ElMessage.success('入库完成，已生成应付账款与凭证')
    await load()
    refreshDetail(row.id)
  } catch (_) {
    // 拦截器已提示
  }
}

async function cancelOrder(row: PurchaseOrder) {
  try {
    await ElMessageBox.confirm(`确定取消采购订单 ${row.orderNo} 吗？`, '取消订单', {
      type: 'warning',
      confirmButtonText: '取消订单',
      cancelButtonText: '再想想'
    })
  } catch (_) {
    return
  }
  try {
    await purchaseApi.cancel(row.id)
    ElMessage.success('采购订单已取消')
    await load()
    refreshDetail(row.id)
  } catch (_) {
    // 拦截器已提示
  }
}

async function load() {
  loading.value = true
  try {
    orders.value = await purchaseApi.list()
  } finally {
    loading.value = false
  }
}

async function loadRefs() {
  const [s, p, w] = await Promise.all([
    partnerApi.list({ type: 'SUPPLIER', status: 'ACTIVE' }),
    productApi.list({ status: 'ACTIVE' }),
    warehouseApi.list()
  ])
  // 同时包含既是客户又是供应商的单位
  const suppliersAll = await partnerApi.list({ status: 'ACTIVE' })
  const map = new Map<number, Partner>()
  ;[...s, ...suppliersAll.filter((x) => x.type === 'BOTH' || x.type === 'SUPPLIER')].forEach((x) => map.set(x.id, x))
  suppliers.value = Array.from(map.values())
  products.value = p.filter((x) => x.productType !== 'SERVICE')
  warehouses.value = w.filter((x) => x.status === 'ACTIVE')
}

onMounted(async () => {
  await Promise.all([load(), loadRefs()])
  if (route.query.create === '1' && canManage.value) {
    openCreate()
    router.replace('/purchase/orders')
  }
})
</script>

<template>
  <div>
    <PageHeader title="采购订单" subtitle="从请购下单、供应商确认到到货入库，自动形成存货成本、进项税与应付账款">
      <el-button @click="load"><el-icon><Refresh /></el-icon> 刷新</el-button>
      <el-button v-if="canManage" type="primary" @click="openCreate">
        <el-icon><Plus /></el-icon> 新建采购订单
      </el-button>
    </PageHeader>

    <div class="summary-strip">
      <div class="mini-stat">
        <div class="l">有效采购订单</div>
        <div class="v">{{ stats.totalCount }} <span class="unit">单</span></div>
        <div class="s">含税金额 {{ yuan(stats.totalAmount, 0) }}</div>
      </div>
      <div class="mini-stat">
        <div class="l">草稿待确认</div>
        <div class="v" style="color: #475569">{{ stats.draftCount }} <span class="unit">单</span></div>
        <div class="s">待确认金额 {{ yuan(stats.draftAmount, 0) }}</div>
      </div>
      <div class="mini-stat">
        <div class="l">已确认待到货</div>
        <div class="v" style="color: #0369a1">{{ stats.confirmedCount }} <span class="unit">单</span></div>
        <div class="s">在途金额 {{ yuan(stats.confirmedAmount, 0) }}</div>
      </div>
      <div class="mini-stat">
        <div class="l">已入库</div>
        <div class="v" style="color: #047857">{{ stats.receivedCount }} <span class="unit">单</span></div>
        <div class="s">入库金额 {{ yuan(stats.receivedAmount, 0) }}</div>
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
        <el-input v-model="keyword" class="search" placeholder="搜索单号 / 供应商 / 采购员" clearable>
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
      </div>

      <el-table :data="paged" v-loading="loading" size="large" style="width: 100%" empty-text="暂无符合条件的采购订单">
        <el-table-column label="采购单号 / 下单日期" min-width="190">
          <template #default="{ row }">
            <div class="strong" style="font-size: 13px; color: var(--ink)">{{ row.orderNo }}</div>
            <div class="faint" style="font-size: 12px; margin-top: 2px">{{ dateText(row.orderDate) }} · 预计到货 {{ dateText(row.expectedDate) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="供应商" min-width="200">
          <template #default="{ row }">
            <div class="strong" style="font-size: 13px">{{ row.supplierName }}</div>
            <div class="faint" style="font-size: 12px; margin-top: 2px">{{ row.supplierCode }} · 采购员 {{ row.buyer || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="入库仓库" min-width="120">
          <template #default="{ row }"><span class="muted">{{ row.warehouseName }}</span></template>
        </el-table-column>
        <el-table-column label="数量" width="100" align="right">
          <template #default="{ row }">
            <span class="money">{{ qty(row.totalQuantity) }}</span>
            <span class="faint" style="font-size: 11.5px"> / {{ row.lines?.length || 0 }} 行</span>
          </template>
        </el-table-column>
        <el-table-column label="含税金额" width="150" align="right">
          <template #default="{ row }">
            <div class="money strong">{{ yuan(row.totalAmount) }}</div>
            <div class="faint" style="font-size: 11.5px">不含税 {{ yuan(row.netAmount, 0) }} · 税 {{ yuan(row.taxAmount, 0) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="96">
          <template #default="{ row }">
            <StatusTag :status="row.status" :label="row.status === 'CONFIRMED' ? '待到货' : undefined" />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="230" fixed="right">
          <template #default="{ row }">
            <div class="op-cell">
              <button class="link-btn" type="button" @click="openDetail(row)">详情</button>
              <template v-if="canManage">
                <button v-if="row.status === 'DRAFT'" class="link-btn" type="button" @click="openEdit(row)">编辑</button>
                <button v-if="row.status === 'DRAFT'" class="link-btn" type="button" @click="confirmOrder(row)">确认</button>
                <button v-if="row.status === 'CONFIRMED'" class="link-btn" type="button" @click="receiveOrder(row)">到货入库</button>
                <button v-if="row.status === 'DRAFT' || row.status === 'CONFIRMED'" class="link-btn" type="button" style="color: var(--rose)" @click="cancelOrder(row)">取消</button>
              </template>
            </div>
          </template>
        </el-table-column>
      </el-table>
      <PagerBar v-model:page="page" v-model:page-size="pageSize" :total="total" unit="单" />
    </div>

    <!-- 详情抽屉 -->
    <el-drawer v-model="detailVisible" size="720px" :title="detail ? `采购订单 ${detail.orderNo}` : '采购订单详情'">
      <div v-if="detail" v-loading="detailLoading">
        <div class="flex-between mb-16">
          <div class="flex gap-8">
            <StatusTag :status="detail.status" :label="detail.status === 'CONFIRMED' ? '待到货' : undefined" />
            <span class="chip">{{ detail.supplierName }}</span>
            <span class="chip">{{ detail.warehouseName }}</span>
          </div>
          <div class="flex gap-8" v-if="canManage">
            <el-button v-if="detail.status === 'DRAFT'" size="small" @click="openEdit(detail)">编辑</el-button>
            <el-button v-if="detail.status === 'DRAFT'" size="small" type="primary" @click="confirmOrder(detail)">确认订单</el-button>
            <el-button v-if="detail.status === 'CONFIRMED'" size="small" type="primary" @click="receiveOrder(detail)">到货入库</el-button>
            <el-button v-if="detail.status === 'DRAFT' || detail.status === 'CONFIRMED'" size="small" type="danger" plain @click="cancelOrder(detail)">取消</el-button>
          </div>
        </div>

        <div class="detail-kv">
          <div><div class="k">供应商</div><div class="v">{{ detail.supplierName }}（{{ detail.supplierCode }}）</div></div>
          <div><div class="k">入库仓库</div><div class="v">{{ detail.warehouseName }}</div></div>
          <div><div class="k">下单日期</div><div class="v">{{ dateText(detail.orderDate) }}</div></div>
          <div><div class="k">预计到货日期</div><div class="v">{{ dateText(detail.expectedDate) }}</div></div>
          <div><div class="k">采购员</div><div class="v">{{ detail.buyer || '—' }}</div></div>
          <div><div class="k">含税金额</div><div class="v money">{{ yuan(detail.totalAmount) }}</div></div>
          <div><div class="k">不含税金额（计入存货）</div><div class="v money">{{ yuan(detail.netAmount) }}</div></div>
          <div><div class="k">进项税额</div><div class="v money">{{ yuan(detail.taxAmount) }}</div></div>
          <div style="grid-column: 1 / -1"><div class="k">备注</div><div class="v" style="font-weight: 500">{{ detail.remark || '—' }}</div></div>
        </div>

        <div class="timeline-box">
          <div class="timeline-item"><b>创建订单</b> · {{ dateTimeText(detail.createdAt) }}</div>
          <div v-if="detail.confirmedAt" class="timeline-item"><b>确认订单</b> · {{ dateTimeText(detail.confirmedAt) }}（等待供应商发货）</div>
          <div v-if="detail.receivedDate" class="timeline-item"><b>到货入库</b> · {{ dateText(detail.receivedDate) }}（增加库存、确认应付与进项税）</div>
          <div v-if="detail.cancelledAt" class="timeline-item"><b>取消订单</b> · {{ dateTimeText(detail.cancelledAt) }}</div>
        </div>

        <div class="card-title" style="font-size: 13.5px; margin-bottom: 8px">采购明细</div>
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
          <el-table-column label="采购单价" width="95" align="right">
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
    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑采购订单' : '新建采购订单'" width="880px" top="5vh" :close-on-click-modal="false">
      <el-form label-position="top">
        <div class="three-col-form">
          <el-form-item label="供应商" required>
            <el-select v-model="form.supplierId" placeholder="请选择供应商" filterable style="width: 100%">
              <el-option v-for="s in suppliers" :key="s.id" :label="`${s.name}（${s.code}）`" :value="s.id">
                <div class="flex-between" style="gap: 12px">
                  <span>{{ s.name }}</span>
                  <span class="faint" style="font-size: 11.5px">账期 {{ s.settlementDays }} 天 · 评级 {{ s.rating }}</span>
                </div>
              </el-option>
            </el-select>
          </el-form-item>
          <el-form-item label="入库仓库" required>
            <el-select v-model="form.warehouseId" placeholder="请选择仓库" style="width: 100%">
              <el-option v-for="w in warehouses" :key="w.id" :label="`${w.name}（${w.code}）`" :value="w.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="采购员">
            <el-input v-model="form.buyer" placeholder="采购员姓名" />
          </el-form-item>
          <el-form-item label="下单日期">
            <el-date-picker v-model="form.orderDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
          </el-form-item>
          <el-form-item label="预计到货日期">
            <el-date-picker v-model="form.expectedDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
          </el-form-item>
          <el-form-item label="备注">
            <el-input v-model="form.remark" placeholder="选填，如交期约定、质量标准" />
          </el-form-item>
        </div>

        <div class="line-editor">
          <div class="line-editor-head">
            <span>采购明细（{{ form.lines.length }} 行）</span>
            <el-button size="small" type="primary" plain @click="addLine"><el-icon><Plus /></el-icon> 添加商品</el-button>
          </div>
          <div v-if="!form.lines.length" class="empty-note" style="padding: 18px">请点击「添加商品」</div>
          <div v-for="(line, idx) in form.lines" :key="idx" class="line-row">
            <el-select v-model="line.productId" placeholder="选择商品" filterable @change="onProductChange(line)">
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
            <span>进项税 <b>{{ yuan(formTotals.tax) }}</b></span>
            <span>价税合计 <b style="color: var(--primary-700)">{{ yuan(formTotals.gross) }}</b></span>
          </div>
        </div>
        <div class="faint" style="font-size: 11.5px; margin-top: 8px">
          第 3 列填写含税采购单价，第 4 列填写税率百分比（如 13）。到货入库时按不含税金额计入存货成本，进项税单独入账。
        </div>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">{{ editingId ? '保存修改' : '创建订单' }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>
