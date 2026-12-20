<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { inventoryApi, warehouseApi } from '@/api/erp'
import type { StockMovement, Warehouse } from '@/types'
import { dateTimeText, money, number, qty, toNumber } from '@/utils/format'
import { usePager } from '@/composables/usePager'
import PageHeader from '@/components/PageHeader.vue'
import PagerBar from '@/components/PagerBar.vue'
import StatusTag from '@/components/StatusTag.vue'

const loading = ref(false)
const rows = ref<StockMovement[]>([])
const warehouses = ref<Warehouse[]>([])
const typeFilter = ref('ALL')
const warehouseId = ref<number | null>(null)
const keyword = ref('')
const limit = ref(200)

const types = [
  { key: 'ALL', label: '全部' },
  { key: 'PURCHASE_IN', label: '采购入库' },
  { key: 'SALES_OUT', label: '销售出库' },
  { key: 'PRODUCTION_ISSUE', label: '生产领料' },
  { key: 'PRODUCTION_RECEIPT', label: '完工入库' },
  { key: 'ADJUST_IN', label: '盘盈' },
  { key: 'ADJUST_OUT', label: '盘亏' },
  { key: 'TRANSFER_IN', label: '调拨入库' },
  { key: 'TRANSFER_OUT', label: '调拨出库' },
  { key: 'OPENING', label: '期初导入' }
]

const filtered = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  return rows.value.filter((r) => {
    if (typeFilter.value !== 'ALL' && r.movementType !== typeFilter.value) return false
    if (warehouseId.value && r.warehouseId !== warehouseId.value) return false
    if (!kw) return true
    return [r.movementNo, r.sku, r.productName, r.sourceNo || '', r.remark || '', r.operator || ''].some((v) => String(v).toLowerCase().includes(kw))
  })
})

const { page, pageSize, total, paged } = usePager(filtered, { pageSize: 20, resetOn: [typeFilter, warehouseId, keyword] })

const summary = computed(() => {
  const list = filtered.value
  const inbound = list.filter((r) => toNumber(r.quantity) > 0)
  const outbound = list.filter((r) => toNumber(r.quantity) < 0)
  return {
    count: list.length,
    inCount: inbound.length,
    inAmount: inbound.reduce((s, r) => s + Math.abs(toNumber(r.amount)), 0),
    outCount: outbound.length,
    outAmount: outbound.reduce((s, r) => s + Math.abs(toNumber(r.amount)), 0)
  }
})

async function load() {
  loading.value = true
  try {
    rows.value = await inventoryApi.movements({ limit: limit.value })
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  await Promise.all([
    load(),
    warehouseApi.list().then((w) => (warehouses.value = w)).catch(() => undefined)
  ])
})
</script>

<template>
  <div>
    <PageHeader title="库存流水" subtitle="每一次入库、出库、领料、完工、盘点与调拨都有迹可循，完整记录数量与金额的来龙去脉">
      <el-button @click="load"><el-icon><Refresh /></el-icon> 刷新</el-button>
    </PageHeader>

    <div class="summary-strip">
      <div class="mini-stat">
        <div class="l">当前筛选流水</div>
        <div class="v">{{ number(summary.count, 0) }} <span class="unit">条</span></div>
        <div class="s">最近 {{ limit }} 条流水内统计</div>
      </div>
      <div class="mini-stat">
        <div class="l">入库笔数</div>
        <div class="v" style="color: #047857">{{ number(summary.inCount, 0) }} <span class="unit">笔</span></div>
        <div class="s">入库金额 ¥{{ number(summary.inAmount, 2) }}</div>
      </div>
      <div class="mini-stat">
        <div class="l">出库笔数</div>
        <div class="v" style="color: #b45309">{{ number(summary.outCount, 0) }} <span class="unit">笔</span></div>
        <div class="s">出库成本 ¥{{ number(summary.outAmount, 2) }}</div>
      </div>
      <div class="mini-stat">
        <div class="l">净变动金额</div>
        <div class="v" :style="{ color: summary.inAmount - summary.outAmount >= 0 ? '#047857' : '#be123c' }">
          ¥{{ number(summary.inAmount - summary.outAmount, 2) }}
        </div>
        <div class="s">入库金额 − 出库成本</div>
      </div>
    </div>

    <div class="app-card flush">
      <div class="toolbar" style="padding: 16px 20px 0; margin-bottom: 12px">
        <div class="filter-pills">
          <button
            v-for="t in types"
            :key="t.key"
            type="button"
            class="filter-pill"
            :class="{ active: typeFilter === t.key }"
            @click="typeFilter = t.key"
          >
            {{ t.label }}
          </button>
        </div>
        <div class="spacer"></div>
        <el-select v-model="warehouseId" placeholder="全部仓库" clearable style="width: 160px">
          <el-option v-for="w in warehouses" :key="w.id" :label="w.name" :value="w.id" />
        </el-select>
        <el-input v-model="keyword" class="search" placeholder="搜索流水号 / 商品 / 来源单号" clearable>
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
      </div>

      <el-table :data="paged" v-loading="loading" size="large" style="width: 100%" empty-text="暂无库存流水">
        <el-table-column label="流水号 / 发生时间" min-width="190">
          <template #default="{ row }">
            <div class="strong money" style="font-size: 12.5px; color: var(--ink)">{{ row.movementNo }}</div>
            <div class="faint" style="font-size: 12px; margin-top: 2px">{{ dateTimeText(row.occurredAt) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="业务类型" width="104">
          <template #default="{ row }"><StatusTag :status="row.movementType" /></template>
        </el-table-column>
        <el-table-column label="商品" min-width="200">
          <template #default="{ row }">
            <div class="table-product">
              <span class="sku-badge">{{ row.sku.slice(0, 2) }}</span>
              <div class="grow">
                <div class="strong" style="font-size: 13px">{{ row.productName }}</div>
                <div class="faint" style="font-size: 11.5px">{{ row.sku }}</div>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="仓库" min-width="108">
          <template #default="{ row }"><span class="muted">{{ row.warehouseName }}</span></template>
        </el-table-column>
        <el-table-column label="变动数量" width="110" align="right">
          <template #default="{ row }">
            <span class="money strong" :style="{ color: toNumber(row.quantity) >= 0 ? '#047857' : '#be123c' }">
              {{ toNumber(row.quantity) > 0 ? '+' : '' }}{{ qty(row.quantity) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="变动前 → 结存" width="130" align="right">
          <template #default="{ row }">
            <span class="faint money">{{ qty(row.beforeQty) }}</span>
            <span class="faint"> → </span>
            <span class="money strong">{{ qty(row.afterQty) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="单位成本" width="100" align="right">
          <template #default="{ row }"><span class="money">{{ money(row.unitCost) }}</span></template>
        </el-table-column>
        <el-table-column label="金额" width="120" align="right">
          <template #default="{ row }"><span class="money">{{ money(Math.abs(toNumber(row.amount))) }}</span></template>
        </el-table-column>
        <el-table-column label="来源单据" min-width="160">
          <template #default="{ row }">
            <div v-if="row.sourceNo" class="strong money" style="font-size: 12.5px">{{ row.sourceNo }}</div>
            <div class="faint" style="font-size: 12px">{{ row.remark || row.operator || '—' }}</div>
          </template>
        </el-table-column>
      </el-table>
      <PagerBar v-model:page="page" v-model:page-size="pageSize" :total="total" />
    </div>
  </div>
</template>
