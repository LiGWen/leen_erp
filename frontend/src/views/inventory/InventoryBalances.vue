<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { inventoryApi, productApi, warehouseApi, type InventorySummary } from '@/api/erp'
import type { Product, StockBalance, Warehouse } from '@/types'
import { compactMoney, dateTimeText, money, percent, qty, yuan, toNumber } from '@/utils/format'
import { useAuthStore } from '@/stores/auth'
import { usePager } from '@/composables/usePager'
import PageHeader from '@/components/PageHeader.vue'
import PagerBar from '@/components/PagerBar.vue'
import StatCard from '@/components/StatCard.vue'
import StatusTag from '@/components/StatusTag.vue'

const auth = useAuthStore()
const canManage = computed(() => auth.can('inventory:manage'))

const loading = ref(false)
const rows = ref<StockBalance[]>([])
const summary = ref<InventorySummary | null>(null)
const products = ref<Product[]>([])
const warehouses = ref<Warehouse[]>([])
const keyword = ref('')
const warehouseId = ref<number | null>(null)
const onlyWarning = ref(false)

const filtered = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  return rows.value.filter((r) => {
    if (warehouseId.value && r.warehouseId !== warehouseId.value) return false
    if (onlyWarning.value && r.stockStatus === 'NORMAL') return false
    if (!kw) return true
    return [r.sku, r.productName, r.category || '', r.warehouseName].some((v) => String(v).toLowerCase().includes(kw))
  })
})

const { page, pageSize, total: totalRows, paged } = usePager(filtered, { resetOn: [keyword, warehouseId, onlyWarning] })

// 筛选金额按全部筛选结果统计，不受当前页影响
const filteredValue = computed(() => filtered.value.reduce((s, r) => s + toNumber(r.stockValue), 0))

/* ---------- 盘点调整 ---------- */
const adjustVisible = ref(false)
const adjustSaving = ref(false)
const adjustForm = reactive({ productId: null as number | null, warehouseId: null as number | null, targetQuantity: 0, reason: '' })

const currentBalance = computed(() =>
  rows.value.find((r) => r.productId === adjustForm.productId && r.warehouseId === adjustForm.warehouseId) || null
)
const adjustDelta = computed(() => toNumber(adjustForm.targetQuantity) - toNumber(currentBalance.value?.quantity || 0))
const goodsProducts = computed(() => products.value.filter((p) => p.productType !== 'SERVICE' && p.status === 'ACTIVE'))

function openAdjust(row?: StockBalance) {
  adjustForm.productId = row?.productId || null
  adjustForm.warehouseId = row?.warehouseId || warehouses.value.find((w) => w.defaultFlag)?.id || warehouses.value[0]?.id || null
  adjustForm.targetQuantity = row?.quantity ?? 0
  adjustForm.reason = ''
  adjustVisible.value = true
}

function onAdjustTargetChange() {
  // 切换商品或仓库时，带出当前账面数量作为默认盘点结果
  const b = currentBalance.value
  if (b && !adjustForm.reason) adjustForm.targetQuantity = toNumber(b.quantity)
}

function onAdjustProductChange() {
  const b = currentBalance.value
  adjustForm.targetQuantity = b ? toNumber(b.quantity) : 0
}

async function submitAdjust() {
  if (!adjustForm.productId) return ElMessage.warning('请选择商品')
  if (!adjustForm.warehouseId) return ElMessage.warning('请选择仓库')
  if (!adjustForm.reason.trim()) return ElMessage.warning('请填写调整原因')
  adjustSaving.value = true
  try {
    const result = await inventoryApi.adjust({
      productId: adjustForm.productId,
      warehouseId: adjustForm.warehouseId,
      targetQuantity: adjustForm.targetQuantity,
      reason: adjustForm.reason.trim()
    })
    const delta = toNumber(result.deltaQuantity)
    ElMessage.success(
      delta === 0
        ? `账实一致，无需调整（单号 ${result.adjustmentNo}）`
        : `盘点调整完成：${delta > 0 ? '盘盈' : '盘亏'} ${qty(Math.abs(delta))}，影响金额 ${yuan(result.deltaValue)}，已自动过账`
    )
    adjustVisible.value = false
    await load()
  } catch (_) {
    // 拦截器已提示
  } finally {
    adjustSaving.value = false
  }
}

/* ---------- 库存调拨 ---------- */
const transferVisible = ref(false)
const transferSaving = ref(false)
const transferForm = reactive({ productId: null as number | null, fromWarehouseId: null as number | null, toWarehouseId: null as number | null, quantity: 1, remark: '' })

const fromBalance = computed(() =>
  rows.value.find((r) => r.productId === transferForm.productId && r.warehouseId === transferForm.fromWarehouseId) || null
)

function openTransfer(row?: StockBalance) {
  transferForm.productId = row?.productId || null
  transferForm.fromWarehouseId = row?.warehouseId || warehouses.value[0]?.id || null
  transferForm.toWarehouseId = warehouses.value.find((w) => w.id !== transferForm.fromWarehouseId)?.id || null
  transferForm.quantity = 1
  transferForm.remark = ''
  transferVisible.value = true
}

function onFromChange() {
  if (transferForm.fromWarehouseId === transferForm.toWarehouseId) {
    transferForm.toWarehouseId = warehouses.value.find((w) => w.id !== transferForm.fromWarehouseId)?.id || null
  }
}

async function submitTransfer() {
  if (!transferForm.productId) return ElMessage.warning('请选择商品')
  if (!transferForm.fromWarehouseId || !transferForm.toWarehouseId) return ElMessage.warning('请选择调出与调入仓库')
  if (transferForm.fromWarehouseId === transferForm.toWarehouseId) return ElMessage.warning('调出仓库与调入仓库不能相同')
  if (toNumber(transferForm.quantity) <= 0) return ElMessage.warning('调拨数量必须大于 0')
  transferSaving.value = true
  try {
    const result = await inventoryApi.transfer({
      productId: transferForm.productId,
      fromWarehouseId: transferForm.fromWarehouseId,
      toWarehouseId: transferForm.toWarehouseId,
      quantity: transferForm.quantity,
      remark: transferForm.remark || undefined
    })
    ElMessage.success(`调拨完成，调拨单号 ${result.transferNo}`)
    transferVisible.value = false
    await load()
  } catch (_) {
    // 拦截器已提示
  } finally {
    transferSaving.value = false
  }
}

async function load() {
  loading.value = true
  try {
    const [list, sum] = await Promise.all([inventoryApi.balances(), inventoryApi.summary()])
    rows.value = list
    summary.value = sum
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  await Promise.all([
    load(),
    productApi.list().then((p) => (products.value = p)).catch(() => undefined),
    warehouseApi.list().then((w) => (warehouses.value = w)).catch(() => undefined)
  ])
})
</script>

<template>
  <div>
    <PageHeader title="库存余额" subtitle="按商品与仓库实时汇总现存、预占、可用数量与移动加权平均成本，预警低库存、缺货与超储">
      <el-button @click="load"><el-icon><Refresh /></el-icon> 刷新</el-button>
      <el-button v-if="canManage" @click="openTransfer()"><el-icon><Switch /></el-icon> 库存调拨</el-button>
      <el-button v-if="canManage" type="primary" @click="openAdjust()"><el-icon><EditPen /></el-icon> 盘点调整</el-button>
    </PageHeader>

    <div class="grid-12 mb-16">
      <div class="col-3">
        <StatCard label="库存资产总值" :value="compactMoney(summary?.totalValue || 0)" icon="Coin" tone="indigo" :sub="`${summary?.warehouseCount || 0} 个仓库 · ${summary?.skuCount || 0} 个在库 SKU`" />
      </div>
      <div class="col-3">
        <StatCard label="低库存 / 缺货" :value="`${summary?.lowOnlyCount || 0} / ${summary?.outOfStockCount || 0}`" icon="Warning" tone="amber" :sub="`共 ${summary?.lowStockCount || 0} 个 SKU 触发库存下限预警`" />
      </div>
      <div class="col-3">
        <StatCard label="超储 SKU" :value="String(summary?.overStockCount || 0)" icon="Box" tone="violet" sub="现存数量超过库存上限，资金占用偏高" />
      </div>
      <div class="col-3">
        <StatCard label="当前筛选库存金额" :value="compactMoney(filteredValue)" icon="Filter" tone="cyan" :sub="`筛选结果 ${filtered.length} 条库存记录`" />
      </div>
    </div>

    <div class="app-card flush">
      <div class="toolbar" style="padding: 16px 20px 0; margin-bottom: 12px">
        <el-input v-model="keyword" class="search" placeholder="搜索商品名称 / 编码 / 分类" clearable>
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <el-select v-model="warehouseId" placeholder="全部仓库" clearable style="width: 180px">
          <el-option v-for="w in warehouses" :key="w.id" :label="w.name" :value="w.id" />
        </el-select>
        <div class="filter-pills">
          <button type="button" class="filter-pill" :class="{ active: !onlyWarning }" @click="onlyWarning = false">全部库存</button>
          <button type="button" class="filter-pill" :class="{ active: onlyWarning }" @click="onlyWarning = true">仅看预警</button>
        </div>
        <div class="spacer"></div>
        <span class="faint" style="font-size: 12px">共 {{ filtered.length }} 条</span>
      </div>

      <el-table :data="paged" v-loading="loading" size="large" style="width: 100%" empty-text="暂无库存记录">
        <el-table-column label="商品" min-width="250">
          <template #default="{ row }">
            <div class="table-product">
              <span class="sku-badge">{{ row.sku.slice(0, 2) }}</span>
              <div class="grow">
                <div class="strong" style="font-size: 13px">{{ row.productName }}</div>
                <div class="faint" style="font-size: 11.5px">{{ row.sku }} · {{ row.category || '未分类' }} · {{ row.spec || '—' }}</div>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="仓库" min-width="120">
          <template #default="{ row }"><span class="muted">{{ row.warehouseName }}</span></template>
        </el-table-column>
        <el-table-column label="现存" width="95" align="right">
          <template #default="{ row }"><span class="money strong">{{ qty(row.quantity) }}</span></template>
        </el-table-column>
        <el-table-column label="预占" width="85" align="right">
          <template #default="{ row }"><span class="money" :style="{ color: row.lockedQuantity > 0 ? '#b45309' : 'var(--faint)' }">{{ qty(row.lockedQuantity) }}</span></template>
        </el-table-column>
        <el-table-column label="可用" width="95" align="right">
          <template #default="{ row }"><span class="money strong" style="color: var(--primary-700)">{{ qty(row.availableQuantity) }}</span></template>
        </el-table-column>
        <el-table-column label="安全 / 上限" width="120" align="right">
          <template #default="{ row }">
            <span class="money muted">{{ qty(row.safetyStock) }}</span>
            <span class="faint"> / {{ qty(row.maxStock) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="移动平均成本" width="120" align="right">
          <template #default="{ row }"><span class="money">{{ money(row.avgCost) }}</span></template>
        </el-table-column>
        <el-table-column label="库存金额" width="130" align="right">
          <template #default="{ row }"><span class="money strong">{{ yuan(row.stockValue) }}</span></template>
        </el-table-column>
        <el-table-column label="状态" width="92">
          <template #default="{ row }"><StatusTag :status="row.stockStatus" /></template>
        </el-table-column>
        <el-table-column label="最近变动" width="140">
          <template #default="{ row }"><span class="faint" style="font-size: 12px">{{ dateTimeText(row.lastMovementAt) }}</span></template>
        </el-table-column>
        <el-table-column v-if="canManage" label="操作" width="140" fixed="right">
          <template #default="{ row }">
            <div class="op-cell">
              <button class="link-btn" type="button" @click="openAdjust(row)">盘点</button>
              <button class="link-btn" type="button" @click="openTransfer(row)" :disabled="warehouses.length < 2">调拨</button>
            </div>
          </template>
        </el-table-column>
      </el-table>
      <PagerBar v-model:page="page" v-model:page-size="pageSize" :total="totalRows" />
    </div>

    <!-- 盘点调整 -->
    <el-dialog v-model="adjustVisible" title="库存盘点调整" width="560px" :close-on-click-modal="false">
      <el-form label-position="top">
        <div class="two-col-form">
          <el-form-item label="商品" required>
            <el-select v-model="adjustForm.productId" placeholder="请选择商品" filterable style="width: 100%" @change="onAdjustProductChange">
              <el-option v-for="p in goodsProducts" :key="p.id" :label="`${p.name}（${p.sku}）`" :value="p.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="仓库" required>
            <el-select v-model="adjustForm.warehouseId" placeholder="请选择仓库" style="width: 100%" @change="onAdjustTargetChange">
              <el-option v-for="w in warehouses" :key="w.id" :label="w.name" :value="w.id" />
            </el-select>
          </el-form-item>
        </div>
        <div v-if="adjustForm.productId && adjustForm.warehouseId" class="mb-16" style="padding: 12px 14px; border-radius: 12px; background: #f8faff; border: 1px solid var(--line); display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px">
          <div>
            <div class="faint" style="font-size: 11.5px">账面现存</div>
            <div class="strong money" style="font-size: 16px">{{ qty(currentBalance?.quantity || 0) }}</div>
          </div>
          <div>
            <div class="faint" style="font-size: 11.5px">预占数量</div>
            <div class="strong money" style="font-size: 16px">{{ qty(currentBalance?.lockedQuantity || 0) }}</div>
          </div>
          <div>
            <div class="faint" style="font-size: 11.5px">移动平均成本</div>
            <div class="strong money" style="font-size: 16px">{{ money(currentBalance?.avgCost || 0) }}</div>
          </div>
        </div>
        <div class="two-col-form">
          <el-form-item label="盘点后数量" required>
            <el-input-number v-model="adjustForm.targetQuantity" :min="0" :precision="4" :controls="false" style="width: 100%" />
          </el-form-item>
          <el-form-item label="预计盈亏">
            <div style="height: 32px; display: flex; align-items: center; font-weight: 700" :style="{ color: adjustDelta > 0 ? '#047857' : adjustDelta < 0 ? '#be123c' : 'var(--muted)' }">
              {{ adjustDelta > 0 ? `盘盈 +${qty(adjustDelta)}` : adjustDelta < 0 ? `盘亏 ${qty(adjustDelta)}` : '账实一致' }}
            </div>
          </el-form-item>
        </div>
        <el-form-item label="调整原因" required>
          <el-input v-model="adjustForm.reason" placeholder="例如：月度盘点差异、破损报废、入库漏记" />
        </el-form-item>
        <div class="faint" style="font-size: 12px; line-height: 1.7">
          盘点盈亏将生成库存流水（盘盈入库 / 盘亏出库）；盘亏金额按移动平均成本计入存货调整科目，盘盈冲减调整科目。
        </div>
      </el-form>
      <template #footer>
        <el-button @click="adjustVisible = false">取消</el-button>
        <el-button type="primary" :loading="adjustSaving" @click="submitAdjust">确认调整</el-button>
      </template>
    </el-dialog>

    <!-- 库存调拨 -->
    <el-dialog v-model="transferVisible" title="库存调拨" width="560px" :close-on-click-modal="false">
      <el-form label-position="top">
        <el-form-item label="商品" required>
          <el-select v-model="transferForm.productId" placeholder="请选择商品" filterable style="width: 100%">
            <el-option v-for="p in goodsProducts" :key="p.id" :label="`${p.name}（${p.sku}）`" :value="p.id" />
          </el-select>
        </el-form-item>
        <div class="two-col-form">
          <el-form-item label="调出仓库" required>
            <el-select v-model="transferForm.fromWarehouseId" placeholder="调出仓库" style="width: 100%" @change="onFromChange">
              <el-option v-for="w in warehouses" :key="w.id" :label="w.name" :value="w.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="调入仓库" required>
            <el-select v-model="transferForm.toWarehouseId" placeholder="调入仓库" style="width: 100%">
              <el-option v-for="w in warehouses" :key="w.id" :label="w.name" :value="w.id" :disabled="w.id === transferForm.fromWarehouseId" />
            </el-select>
          </el-form-item>
        </div>
        <div v-if="transferForm.productId && transferForm.fromWarehouseId" class="mb-16 faint" style="font-size: 12.5px">
          调出仓库可用数量：<b class="strong money" style="color: var(--ink)">{{ qty(fromBalance?.availableQuantity || 0) }}</b>
        </div>
        <div class="two-col-form">
          <el-form-item label="调拨数量" required>
            <el-input-number v-model="transferForm.quantity" :min="0.0001" :precision="4" :controls="false" style="width: 100%" />
          </el-form-item>
          <el-form-item label="备注">
            <el-input v-model="transferForm.remark" placeholder="选填，如门店补货、仓间移库" />
          </el-form-item>
        </div>
        <div class="faint" style="font-size: 12px; line-height: 1.7">调拨按调出仓库的移动平均成本结转，同时生成调拨出库与调拨入库两条流水，不产生损益。</div>
      </el-form>
      <template #footer>
        <el-button @click="transferVisible = false">取消</el-button>
        <el-button type="primary" :loading="transferSaving" @click="submitTransfer">确认调拨</el-button>
      </template>
    </el-dialog>
  </div>
</template>
