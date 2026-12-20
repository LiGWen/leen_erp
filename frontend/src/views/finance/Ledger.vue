<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { financeApi } from '@/api/erp'
import type { AccountBalance, JournalEntry } from '@/types'
import { compactMoney, dateText, money, yuan, toNumber } from '@/utils/format'
import PageHeader from '@/components/PageHeader.vue'

const loading = ref(false)
const accounts = ref<AccountBalance[]>([])
const entries = ref<JournalEntry[]>([])
const keyword = ref('')
const sourceFilter = ref('ALL')
const page = ref(1)
const pageSize = 8

const SOURCE_LABELS: Record<string, string> = {
  SALES_ORDER: '销售发货',
  PURCHASE_ORDER: '采购入库',
  RECEIPT: '销售收款',
  PAYMENT: '采购付款',
  WORK_ORDER: '生产完工',
  STOCK_ADJUST: '库存调整',
  OPENING: '期初余额'
}

const ACCOUNT_TYPE_LABELS: Record<string, string> = {
  ASSET: '资产',
  LIABILITY: '负债',
  EQUITY: '权益',
  REVENUE: '收入',
  EXPENSE: '费用',
  COST: '成本'
}

const sourceOptions = [
  { key: 'ALL', label: '全部凭证' },
  { key: 'SALES_ORDER', label: '销售发货' },
  { key: 'RECEIPT', label: '销售收款' },
  { key: 'PURCHASE_ORDER', label: '采购入库' },
  { key: 'PAYMENT', label: '采购付款' },
  { key: 'WORK_ORDER', label: '生产完工' },
  { key: 'STOCK_ADJUST', label: '库存调整' },
  { key: 'OPENING', label: '期初余额' }
]

const filteredEntries = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  return entries.value.filter((e) => {
    if (sourceFilter.value !== 'ALL' && e.sourceType !== sourceFilter.value) return false
    if (!kw) return true
    const hitHeader = [e.entryNo, e.description, e.sourceNo || ''].some((v) => String(v).toLowerCase().includes(kw))
    const hitLine = (e.lines || []).some((l) => [l.accountCode, l.accountName, l.description || ''].some((v) => String(v).toLowerCase().includes(kw)))
    return hitHeader || hitLine
  })
})

const totalPages = computed(() => Math.max(1, Math.ceil(filteredEntries.value.length / pageSize)))
const pagedEntries = computed(() => {
  const start = (page.value - 1) * pageSize
  return filteredEntries.value.slice(start, start + pageSize)
})

const assetTotal = computed(() =>
  accounts.value.filter((a) => ['ASSET', 'COST', 'EXPENSE'].includes(a.type)).reduce((s, a) => s + Math.abs(toNumber(a.balance)), 0)
)
const bank = computed(() => accounts.value.find((a) => a.code === '1001') || null)
const totalDebit = computed(() => entries.value.reduce((s, e) => s + (e.lines || []).reduce((x, l) => x + toNumber(l.debit), 0), 0))
const totalCredit = computed(() => entries.value.reduce((s, e) => s + (e.lines || []).reduce((x, l) => x + toNumber(l.credit), 0), 0))

function entryDebit(e: JournalEntry) {
  return (e.lines || []).reduce((s, l) => s + toNumber(l.debit), 0)
}
function entryCredit(e: JournalEntry) {
  return (e.lines || []).reduce((s, l) => s + toNumber(l.credit), 0)
}

function resetPage() {
  page.value = 1
}

async function load() {
  loading.value = true
  try {
    const [acc, ent] = await Promise.all([financeApi.accounts(), financeApi.entries(120)])
    accounts.value = acc
    entries.value = ent
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div>
    <PageHeader title="总账凭证" subtitle="所有业务单据自动生成复式记账凭证，借贷必平、来源可追溯，科目余额实时汇总">
      <el-button @click="load"><el-icon><Refresh /></el-icon> 刷新</el-button>
    </PageHeader>

    <div class="summary-strip">
      <div class="mini-stat">
        <div class="l">凭证总数</div>
        <div class="v">{{ entries.length }} <span class="unit">张</span></div>
        <div class="s">每张凭证均满足借贷平衡校验</div>
      </div>
      <div class="mini-stat">
        <div class="l">本期借方发生额合计</div>
        <div class="v">{{ compactMoney(totalDebit) }}</div>
        <div class="s">贷记合计 {{ compactMoney(totalCredit) }}</div>
      </div>
      <div class="mini-stat">
        <div class="l">借贷平衡校验</div>
        <div class="v" :style="{ color: Math.abs(totalDebit - totalCredit) < 0.01 ? '#047857' : '#be123c' }">
          {{ Math.abs(totalDebit - totalCredit) < 0.01 ? '平衡' : '不平衡' }}
        </div>
        <div class="s">差额 ¥{{ money(Math.abs(totalDebit - totalCredit)) }}</div>
      </div>
      <div class="mini-stat">
        <div class="l">银行存款 / 资产占用</div>
        <div class="v">{{ compactMoney(bank?.balance || 0) }}</div>
        <div class="s">资产、成本与费用类科目余额合计 {{ compactMoney(assetTotal) }}</div>
      </div>
    </div>

    <div class="grid-12">
      <div class="col-4">
        <div class="app-card">
          <div class="card-head">
            <div>
              <div class="card-title"><el-icon color="#4f46e5"><Notebook /></el-icon> 科目余额表</div>
              <div class="card-sub">简化科目体系 · 按科目性质余额方向汇总</div>
            </div>
          </div>
          <div v-for="a in accounts" :key="a.code" style="padding: 11px 0; border-bottom: 1px dashed var(--line)">
            <div class="flex-between">
              <div class="flex gap-8">
                <span class="sku-badge" style="width: 42px; font-size: 10.5px">{{ a.code }}</span>
                <div>
                  <div class="strong" style="font-size: 13px">{{ a.name }}</div>
                  <div class="faint" style="font-size: 11.5px; margin-top: 1px">{{ a.type }} · {{ a.normalSide === 'DEBIT' ? '借方余额' : '贷方余额' }}</div>
                </div>
              </div>
              <div style="text-align: right">
                <div class="money strong">{{ yuan(a.balance) }}</div>
                <div class="faint money" style="font-size: 11px; margin-top: 1px">借 {{ money(a.debitTotal, 0) }} / 贷 {{ money(a.creditTotal, 0) }}</div>
              </div>
            </div>
          </div>
          <div class="mt-16 faint" style="font-size: 12px; line-height: 1.7">
            科目余额 = 期初余额 + 本期借方 − 本期贷方（贷方科目相反）。每张业务凭证均可在右侧凭证列表中溯源至来源单据。
          </div>
        </div>
      </div>

      <div class="col-8">
        <div class="toolbar">
          <div class="filter-pills">
            <button
              v-for="s in sourceOptions"
              :key="s.key"
              type="button"
              class="filter-pill"
              :class="{ active: sourceFilter === s.key }"
              @click="sourceFilter = s.key; resetPage()"
            >
              {{ s.label }}
            </button>
          </div>
          <div class="spacer"></div>
          <el-input v-model="keyword" class="search" placeholder="搜索凭证号 / 摘要 / 科目 / 来源单号" clearable @input="resetPage">
            <template #prefix><el-icon><Search /></el-icon></template>
          </el-input>
        </div>

        <div v-loading="loading" style="display: flex; flex-direction: column; gap: 14px">
          <div v-for="e in pagedEntries" :key="e.id" class="app-card" style="padding: 16px 20px">
            <div class="flex-between" style="gap: 12px; flex-wrap: wrap">
              <div class="flex gap-8" style="flex-wrap: wrap">
                <span class="chip soft-primary money">{{ e.entryNo }}</span>
                <span class="chip">{{ SOURCE_LABELS[e.sourceType] || e.sourceType }}</span>
                <span v-if="e.sourceNo" class="chip money">{{ e.sourceNo }}</span>
                <span class="faint" style="font-size: 12.5px; align-self: center">{{ dateText(e.entryDate) }}</span>
              </div>
              <span class="chip soft-success money">借方合计 {{ yuan(entryDebit(e)) }}</span>
            </div>
            <div style="font-size: 13.5px; font-weight: 700; color: var(--ink); margin: 10px 0 8px">{{ e.description }}</div>
            <el-table :data="e.lines" size="small">
              <el-table-column label="科目" min-width="180">
                <template #default="{ row }">
                  <span class="chip money">{{ row.accountCode }}</span>
                  <span class="strong" style="font-size: 12.5px; margin-left: 6px">{{ row.accountName }}</span>
                </template>
              </el-table-column>
              <el-table-column label="摘要" min-width="180" prop="description">
                <template #default="{ row }"><span class="muted" style="font-size: 12.5px">{{ row.description || '—' }}</span></template>
              </el-table-column>
              <el-table-column label="借方金额" width="130" align="right">
                <template #default="{ row }">
                  <span v-if="toNumber(row.debit) > 0" class="money strong" style="color: var(--primary-700)">{{ yuan(row.debit) }}</span>
                  <span v-else class="faint">—</span>
                </template>
              </el-table-column>
              <el-table-column label="贷方金额" width="130" align="right">
                <template #default="{ row }">
                  <span v-if="toNumber(row.credit) > 0" class="money strong" style="color: #b45309">{{ yuan(row.credit) }}</span>
                  <span v-else class="faint">—</span>
                </template>
              </el-table-column>
            </el-table>
          </div>
          <div v-if="!pagedEntries.length && !loading" class="app-card empty-note">暂无符合条件的凭证</div>
        </div>

        <div class="flex-between mt-16">
          <span class="faint" style="font-size: 12.5px">共 {{ filteredEntries.length }} 张凭证</span>
          <el-pagination v-model:current-page="page" :page-size="pageSize" :total="filteredEntries.length" layout="prev, pager, next" background />
        </div>

        <div class="app-card section-gap">
          <div class="card-head">
            <div>
              <div class="card-title"><el-icon color="#0e9f6e"><Guide /></el-icon> 自动过账规则说明</div>
              <div class="card-sub">业务单据与会计科目的映射关系，借贷自动平衡</div>
            </div>
          </div>
          <div class="two-col-form" style="gap: 10px 24px; font-size: 12.5px; color: var(--muted); line-height: 1.8">
            <div><b style="color: var(--ink-2)">销售发货</b>：借 应收账款 / 贷 主营业务收入 + 应交税费（销项税）；同时 借 主营业务成本 / 贷 库存商品。</div>
            <div><b style="color: var(--ink-2)">采购入库</b>：借 库存商品 + 应交税费（进项税）/ 贷 应付账款。</div>
            <div><b style="color: var(--ink-2)">销售收款</b>：借 银行存款 / 贷 应收账款（按结算方式对应科目）。</div>
            <div><b style="color: var(--ink-2)">采购付款</b>：借 应付账款 / 贷 银行存款。</div>
            <div><b style="color: var(--ink-2)">生产完工</b>：借 库存商品（成品）/ 贷 库存商品（组件，按移动平均成本结转）。</div>
            <div><b style="color: var(--ink-2)">盘点调整</b>：盘亏 借 存货调整 / 贷 库存商品；盘盈作相反分录。</div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>
