<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { financeApi } from '@/api/erp'
import type { FinanceOverview, Receivable } from '@/types'
import { compactMoney, dateText, money, methodLabel, todayIso, yuan, toNumber } from '@/utils/format'
import { useAuthStore } from '@/stores/auth'
import { usePager } from '@/composables/usePager'
import PageHeader from '@/components/PageHeader.vue'
import PagerBar from '@/components/PagerBar.vue'
import StatCard from '@/components/StatCard.vue'
import StatusTag from '@/components/StatusTag.vue'

const router = useRouter()
const auth = useAuthStore()
const canManage = computed(() => auth.can('finance:manage'))

const loading = ref(false)
const rows = ref<Receivable[]>([])
const overview = ref<FinanceOverview | null>(null)
const statusFilter = ref('ALL')
const keyword = ref('')

const statuses = [
  { key: 'ALL', label: '全部' },
  { key: 'UNPAID', label: '未结清' },
  { key: 'PARTIAL', label: '部分结清' },
  { key: 'OVERDUE', label: '已逾期' },
  { key: 'PAID', label: '已结清' }
]

const SOURCE_LABELS: Record<string, string> = {
  SALES_ORDER: '销售发货',
  OPENING: '期初导入',
  RECEIPT: '收款记录',
  PURCHASE_ORDER: '采购入库',
  PAYMENT: '付款记录',
  WORK_ORDER: '生产完工',
  STOCK_ADJUST: '库存调整'
}

const filtered = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  return rows.value.filter((r) => {
    if (statusFilter.value !== 'ALL' && r.displayStatus !== statusFilter.value) return false
    if (!kw) return true
    return [r.arNo, r.customerName, r.sourceNo || '', r.remark || ''].some((v) => String(v).toLowerCase().includes(kw))
  })
})

const { page, pageSize, total, paged } = usePager(filtered, { resetOn: [statusFilter, keyword] })

const filteredRemaining = computed(() => filtered.value.reduce((s, r) => s + toNumber(r.remainingAmount), 0))
const agingRows = computed(() => overview.value?.aging || [])
const agingMax = computed(() => Math.max(1, ...agingRows.value.map((a) => a.amount)))
const agingTotal = computed(() => agingRows.value.reduce((s, a) => s + toNumber(a.amount), 0))

/* ---------- 登记收款 ---------- */
const dialogVisible = ref(false)
const saving = ref(false)
const target = ref<Receivable | null>(null)
const form = reactive({
  amount: 0,
  paymentDate: todayIso(),
  method: 'BANK',
  referenceNo: '',
  remark: ''
})

const methods = [
  { key: 'BANK', label: '银行转账' },
  { key: 'CASH', label: '现金' },
  { key: 'WECHAT', label: '微信' },
  { key: 'ALIPAY', label: '支付宝' },
  { key: 'OTHER', label: '其他' }
]

function openReceive(row: Receivable) {
  target.value = row
  form.amount = toNumber(row.remainingAmount)
  form.paymentDate = todayIso()
  form.method = 'BANK'
  form.referenceNo = ''
  form.remark = ''
  dialogVisible.value = true
}

async function submitReceive() {
  if (!target.value) return
  if (toNumber(form.amount) <= 0) return ElMessage.warning('收款金额必须大于 0')
  if (toNumber(form.amount) > toNumber(target.value.remainingAmount) + 0.0001) {
    return ElMessage.warning(`收款金额不能超过未收余额 ${yuan(target.value.remainingAmount)}`)
  }
  saving.value = true
  try {
    await financeApi.receive(target.value.id, {
      amount: form.amount,
      paymentDate: form.paymentDate || null,
      method: form.method,
      referenceNo: form.referenceNo || null,
      remark: form.remark || null
    })
    ElMessage.success('收款登记成功，已冲减应收并生成银行收款凭证')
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
    const [list, ov] = await Promise.all([financeApi.receivables(), financeApi.overview()])
    rows.value = list
    overview.value = ov
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div>
    <PageHeader title="应收管理" subtitle="销售发货自动生成应收账款，按客户账期跟踪到期与逾期，登记收款自动核销并过账">
      <el-button @click="load"><el-icon><Refresh /></el-icon> 刷新</el-button>
      <el-button v-if="auth.can('ai:use')" type="primary" @click="router.push('/ai/drafts')">
        <el-icon><MagicStick /></el-icon> 生成催款函
      </el-button>
    </PageHeader>

    <div class="grid-12 mb-16">
      <div class="col-3">
        <StatCard label="应收账款余额" :value="compactMoney(overview?.arOutstanding || 0)" icon="Money" tone="indigo" :sub="`共 ${overview?.receivableCount || 0} 张应收单据`" />
      </div>
      <div class="col-3">
        <StatCard label="逾期应收" :value="compactMoney(overview?.overdueAr || 0)" icon="Warning" tone="rose" :sub="`占应收余额 ${overview?.arOutstanding ? ((overview.overdueAr / overview.arOutstanding) * 100).toFixed(1) : '0.0'}%`" />
      </div>
      <div class="col-3">
        <StatCard label="本月回款" :value="compactMoney(overview?.receivedThisMonth || 0)" icon="Wallet" tone="emerald" sub="本月实际收到的销售回款总额" />
      </div>
      <div class="col-3">
        <StatCard label="银行账户余额" :value="compactMoney(overview?.bankBalance || 0)" icon="CreditCard" tone="cyan" sub="总账银行科目余额" />
      </div>
    </div>

    <div class="grid-12">
      <div class="col-9">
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
            <el-input v-model="keyword" class="search" placeholder="搜索应收单号 / 客户 / 来源单号" clearable>
              <template #prefix><el-icon><Search /></el-icon></template>
            </el-input>
          </div>

          <el-table :data="paged" v-loading="loading" size="large" style="width: 100%" empty-text="暂无应收账款">
            <el-table-column label="应收单号 / 来源" min-width="190">
              <template #default="{ row }">
                <div class="strong money" style="font-size: 13px; color: var(--ink)">{{ row.arNo }}</div>
                <div class="faint" style="font-size: 12px; margin-top: 2px">{{ SOURCE_LABELS[row.sourceType] || row.sourceType }} · {{ row.sourceNo || '—' }}</div>
              </template>
            </el-table-column>
            <el-table-column label="客户" min-width="180">
              <template #default="{ row }"><span class="strong" style="font-size: 13px">{{ row.customerName }}</span></template>
            </el-table-column>
            <el-table-column label="开票日 / 到期日" width="160">
              <template #default="{ row }">
                <div class="money" style="font-size: 12.5px">{{ dateText(row.invoiceDate) }}</div>
                <div style="font-size: 12px; margin-top: 2px" :style="{ color: row.overdueDays > 0 ? '#be123c' : 'var(--faint)' }">
                  到期 {{ dateText(row.dueDate) }}
                  <span v-if="row.overdueDays > 0">· 逾期 {{ row.overdueDays }} 天</span>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="应收金额" width="115" align="right">
              <template #default="{ row }"><span class="money">{{ yuan(row.amount) }}</span></template>
            </el-table-column>
            <el-table-column label="已收" width="110" align="right">
              <template #default="{ row }"><span class="money" style="color: #047857">{{ yuan(row.paidAmount) }}</span></template>
            </el-table-column>
            <el-table-column label="未收余额" width="120" align="right">
              <template #default="{ row }">
                <span class="money strong" :style="{ color: toNumber(row.remainingAmount) > 0 ? 'var(--ink)' : 'var(--faint)' }">{{ yuan(row.remainingAmount) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="96">
              <template #default="{ row }"><StatusTag :status="row.displayStatus" /></template>
            </el-table-column>
            <el-table-column label="操作" width="110" fixed="right">
              <template #default="{ row }">
                <button v-if="canManage && row.displayStatus !== 'PAID'" class="link-btn" type="button" @click="openReceive(row)">登记收款</button>
                <span v-else class="faint" style="font-size: 12px; padding-left: 4px">{{ row.displayStatus === 'PAID' ? '已结清' : '仅查看' }}</span>
              </template>
            </el-table-column>
          </el-table>
          <PagerBar v-model:page="page" v-model:page-size="pageSize" :total="total" unit="张" />
          <div class="flex-between" style="padding: 4px 20px 16px; font-size: 12.5px; color: var(--muted)">
            <span>当前筛选 {{ filtered.length }} 张单据</span>
            <span>未收余额合计 <b class="money strong" style="color: var(--ink); font-size: 14px">{{ yuan(filteredRemaining) }}</b></span>
          </div>
        </div>
      </div>

      <div class="col-3">
        <div class="app-card" style="height: 100%">
          <div class="card-head">
            <div>
              <div class="card-title"><el-icon color="#e11d48"><AlarmClock /></el-icon> 应收账龄分布</div>
              <div class="card-sub">按到期日划分 · 合计 {{ compactMoney(agingTotal) }}</div>
            </div>
          </div>
          <div v-for="(a, i) in agingRows" :key="a.label" style="padding: 11px 0; border-bottom: 1px dashed var(--line)">
            <div class="flex-between" style="font-size: 12.5px">
              <span class="strong" style="color: var(--ink-2)">{{ a.label }}</span>
              <span class="money strong">{{ yuan(a.amount, 0) }}</span>
            </div>
            <div class="rank-bar" style="margin-top: 7px"><i :style="{ width: `${Math.max(3, (a.amount / agingMax) * 100)}%`, background: ['linear-gradient(90deg,#34d399,#10b981)', 'linear-gradient(90deg,#fbbf24,#f59e0b)', 'linear-gradient(90deg,#fb923c,#f97316)', 'linear-gradient(90deg,#f87171,#ef4444)', 'linear-gradient(90deg,#e11d48,#be123c)'][i] }"></i></div>
            <div class="faint" style="font-size: 11.5px; margin-top: 5px">{{ a.count }} 笔 · 占比 {{ agingTotal ? ((a.amount / agingTotal) * 100).toFixed(1) : '0.0' }}%</div>
          </div>
          <div class="mt-16" style="padding: 11px 12px; border-radius: 10px; background: #fff7f8; border: 1px solid #ffe4e6; font-size: 12px; color: #9f1239; line-height: 1.7">
            <b>回款建议：</b>优先跟进逾期 30 天以上客户，可前往「AI 文书」一键生成催款函；逾期超 60 天建议暂停赊销。
          </div>
        </div>
      </div>
    </div>

    <!-- 登记收款 -->
    <el-dialog v-model="dialogVisible" title="登记收款" width="540px" :close-on-click-modal="false">
      <template v-if="target">
        <div class="mb-16" style="padding: 13px 15px; border-radius: 12px; background: #f8faff; border: 1px solid var(--line); display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px">
          <div>
            <div class="faint" style="font-size: 11.5px">应收金额</div>
            <div class="strong money">{{ yuan(target.amount) }}</div>
          </div>
          <div>
            <div class="faint" style="font-size: 11.5px">已收金额</div>
            <div class="strong money" style="color: #047857">{{ yuan(target.paidAmount) }}</div>
          </div>
          <div>
            <div class="faint" style="font-size: 11.5px">未收余额</div>
            <div class="strong money" style="color: var(--primary-700)">{{ yuan(target.remainingAmount) }}</div>
          </div>
        </div>
        <el-form label-position="top">
          <div class="two-col-form">
            <el-form-item label="本次收款金额" required>
              <el-input-number v-model="form.amount" :min="0.01" :max="toNumber(target.remainingAmount)" :precision="2" :controls="false" style="width: 100%" />
            </el-form-item>
            <el-form-item label="收款日期">
              <el-date-picker v-model="form.paymentDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
            </el-form-item>
            <el-form-item label="结算方式" required>
              <el-select v-model="form.method" style="width: 100%">
                <el-option v-for="m in methods" :key="m.key" :label="m.label" :value="m.key" />
              </el-select>
            </el-form-item>
            <el-form-item label="银行流水号 / 参考号">
              <el-input v-model="form.referenceNo" placeholder="选填" />
            </el-form-item>
            <el-form-item label="备注" class="full-span">
              <el-input v-model="form.remark" placeholder="选填，如分次回款说明" />
            </el-form-item>
          </div>
        </el-form>
        <div class="faint" style="font-size: 12px; line-height: 1.7">
          收款成功后自动生成收付款记录、借记银行存款 / 贷记应收账款凭证；收款金额等于未收余额时，应收单自动结清为「已结清」。
        </div>
      </template>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitReceive">确认收款</el-button>
      </template>
    </el-dialog>
  </div>
</template>
