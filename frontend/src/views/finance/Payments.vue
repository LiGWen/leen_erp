<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { financeApi } from '@/api/erp'
import type { PaymentRecord } from '@/types'
import { dateText, methodLabel, number, yuan, toNumber } from '@/utils/format'
import { usePager } from '@/composables/usePager'
import PageHeader from '@/components/PageHeader.vue'
import PagerBar from '@/components/PagerBar.vue'
import StatCard from '@/components/StatCard.vue'
import StatusTag from '@/components/StatusTag.vue'

const loading = ref(false)
const rows = ref<PaymentRecord[]>([])
const direction = ref('ALL')
const keyword = ref('')
const limit = ref(300)

const directions = [
  { key: 'ALL', label: '全部' },
  { key: 'RECEIPT', label: '收款' },
  { key: 'PAYMENT', label: '付款' }
]

const SOURCE_LABELS: Record<string, string> = {
  RECEIVABLE: '应收核销',
  PAYABLE: '应付核销',
  SALES_ORDER: '销售订单',
  PURCHASE_ORDER: '采购订单'
}

const filtered = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  return rows.value.filter((r) => {
    if (direction.value !== 'ALL' && r.direction !== direction.value) return false
    if (!kw) return true
    return [r.paymentNo, r.partyName, r.sourceNo || '', r.referenceNo || '', r.operator || ''].some((v) => String(v).toLowerCase().includes(kw))
  })
})

const { page, pageSize, total, paged } = usePager(filtered, { resetOn: [direction, keyword] })

const summary = computed(() => {
  const list = filtered.value
  const inflow = list.filter((r) => r.direction === 'RECEIPT').reduce((s, r) => s + toNumber(r.amount), 0)
  const outflow = list.filter((r) => r.direction === 'PAYMENT').reduce((s, r) => s + toNumber(r.amount), 0)
  return {
    count: list.length,
    receiptCount: list.filter((r) => r.direction === 'RECEIPT').length,
    paymentCount: list.filter((r) => r.direction === 'PAYMENT').length,
    inflow,
    outflow,
    net: inflow - outflow
  }
})

async function load() {
  loading.value = true
  try {
    rows.value = await financeApi.payments({ limit: limit.value })
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div>
    <PageHeader title="收付款记录" subtitle="记录每一笔销售回款与采购付款，自动核销应收应付并生成银行收付凭证">
      <el-button @click="load"><el-icon><Refresh /></el-icon> 刷新</el-button>
    </PageHeader>

    <div class="grid-12 mb-16">
      <div class="col-3">
        <StatCard label="收款合计" :value="`¥${number(summary.inflow, 2)}`" icon="Wallet" tone="emerald" :sub="`共 ${summary.receiptCount} 笔销售回款`" />
      </div>
      <div class="col-3">
        <StatCard label="付款合计" :value="`¥${number(summary.outflow, 2)}`" icon="CreditCard" tone="amber" :sub="`共 ${summary.paymentCount} 笔采购付款`" />
      </div>
      <div class="col-3">
        <StatCard label="净现金流" :value="`¥${number(summary.net, 2)}`" icon="DataLine" :tone="summary.net >= 0 ? 'cyan' : 'rose'" sub="当前筛选范围内收款减付款" />
      </div>
      <div class="col-3">
        <StatCard label="记录笔数" :value="`${summary.count} 笔`" icon="Tickets" tone="indigo" :sub="`最近 ${limit} 条收付款记录内统计`" />
      </div>
    </div>

    <div class="app-card flush">
      <div class="toolbar" style="padding: 16px 20px 0; margin-bottom: 12px">
        <div class="filter-pills">
          <button
            v-for="d in directions"
            :key="d.key"
            type="button"
            class="filter-pill"
            :class="{ active: direction === d.key }"
            @click="direction = d.key"
          >
            {{ d.label }}
          </button>
        </div>
        <div class="spacer"></div>
        <el-input v-model="keyword" class="search" placeholder="搜索收付款单号 / 往来单位 / 参考号" clearable>
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
      </div>

      <el-table :data="paged" v-loading="loading" size="large" style="width: 100%" empty-text="暂无收付款记录">
        <el-table-column label="单号 / 日期" min-width="185">
          <template #default="{ row }">
            <div class="strong money" style="font-size: 13px; color: var(--ink)">{{ row.paymentNo }}</div>
            <div class="faint" style="font-size: 12px; margin-top: 2px">{{ dateText(row.paymentDate) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="方向" width="86">
          <template #default="{ row }"><StatusTag :status="row.direction" /></template>
        </el-table-column>
        <el-table-column label="往来单位" min-width="200">
          <template #default="{ row }">
            <div class="strong" style="font-size: 13px">{{ row.partyName }}</div>
            <div class="faint" style="font-size: 12px; margin-top: 2px">{{ row.partyType === 'CUSTOMER' ? '客户' : row.partyType === 'SUPPLIER' ? '供应商' : row.partyType }}</div>
          </template>
        </el-table-column>
        <el-table-column label="核销单据" min-width="170">
          <template #default="{ row }">
            <div class="strong money" style="font-size: 12.5px">{{ row.sourceNo || '—' }}</div>
            <div class="faint" style="font-size: 12px; margin-top: 2px">{{ SOURCE_LABELS[row.sourceType] || row.sourceType }}</div>
          </template>
        </el-table-column>
        <el-table-column label="金额" width="130" align="right">
          <template #default="{ row }">
            <span class="money strong" style="font-size: 14px" :style="{ color: row.direction === 'RECEIPT' ? '#047857' : '#b45309' }">
              {{ row.direction === 'RECEIPT' ? '+' : '−' }}{{ yuan(row.amount) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="结算方式" width="100">
          <template #default="{ row }"><span class="chip">{{ methodLabel(row.method) }}</span></template>
        </el-table-column>
        <el-table-column label="参考号 / 备注" min-width="180">
          <template #default="{ row }">
            <div style="font-size: 12.5px; color: var(--ink-2)">{{ row.referenceNo || '—' }}</div>
            <div class="faint" style="font-size: 12px; margin-top: 2px">{{ row.remark || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="经办人" width="100">
          <template #default="{ row }"><span class="muted">{{ row.operator || '—' }}</span></template>
        </el-table-column>
      </el-table>
      <PagerBar v-model:page="page" v-model:page-size="pageSize" :total="total" unit="笔" />
    </div>
  </div>
</template>
