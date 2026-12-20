<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { financeApi } from '@/api/erp'
import type { FinanceOverview, Payable } from '@/types'
import { compactMoney, dateText, todayIso, yuan, toNumber } from '@/utils/format'
import { useAuthStore } from '@/stores/auth'
import { usePager } from '@/composables/usePager'
import PageHeader from '@/components/PageHeader.vue'
import PagerBar from '@/components/PagerBar.vue'
import StatCard from '@/components/StatCard.vue'
import StatusTag from '@/components/StatusTag.vue'

const auth = useAuthStore()
const canManage = computed(() => auth.can('finance:manage'))

const loading = ref(false)
const rows = ref<Payable[]>([])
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
  PURCHASE_ORDER: '采购入库',
  OPENING: '期初导入',
  WORK_ORDER: '委外加工',
  STOCK_ADJUST: '库存调整'
}

const filtered = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  return rows.value.filter((r) => {
    if (statusFilter.value !== 'ALL' && r.displayStatus !== statusFilter.value) return false
    if (!kw) return true
    return [r.apNo, r.supplierName, r.sourceNo || '', r.remark || ''].some((v) => String(v).toLowerCase().includes(kw))
  })
})

const { page, pageSize, total, paged } = usePager(filtered, { resetOn: [statusFilter, keyword] })

const filteredRemaining = computed(() => filtered.value.reduce((s, r) => s + toNumber(r.remainingAmount), 0))

const agingRows = computed(() => overview.value?.aging || [])
const agingTotal = computed(() => agingRows.value.reduce((s, a) => s + toNumber(a.amount), 0))

/* ---------- 登记付款 ---------- */
const dialogVisible = ref(false)
const saving = ref(false)
const target = ref<Payable | null>(null)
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

function openPay(row: Payable) {
  target.value = row
  form.amount = toNumber(row.remainingAmount)
  form.paymentDate = todayIso()
  form.method = 'BANK'
  form.referenceNo = ''
  form.remark = ''
  dialogVisible.value = true
}

async function submitPay() {
  if (!target.value) return
  if (toNumber(form.amount) <= 0) return ElMessage.warning('付款金额必须大于 0')
  if (toNumber(form.amount) > toNumber(target.value.remainingAmount) + 0.0001) {
    return ElMessage.warning(`付款金额不能超过未付余额 ${yuan(target.value.remainingAmount)}`)
  }
  saving.value = true
  try {
    await financeApi.pay(target.value.id, {
      amount: form.amount,
      paymentDate: form.paymentDate || null,
      method: form.method,
      referenceNo: form.referenceNo || null,
      remark: form.remark || null
    })
    ElMessage.success('付款登记成功，已冲减应付并生成银行付款凭证')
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
    const [list, ov] = await Promise.all([financeApi.payables(), financeApi.overview()])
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
    <PageHeader title="应付管理" subtitle="采购到货入库自动形成应付账款，跟踪供应商账期与逾期情况，登记付款自动核销并过账">
      <el-button @click="load"><el-icon><Refresh /></el-icon> 刷新</el-button>
    </PageHeader>

    <div class="grid-12 mb-16">
      <div class="col-3">
        <StatCard label="应付账款余额" :value="compactMoney(overview?.apOutstanding || 0)" icon="Wallet" tone="indigo" :sub="`共 ${overview?.payableCount || 0} 张应付单据`" />
      </div>
      <div class="col-3">
        <StatCard label="逾期应付" :value="compactMoney(overview?.overdueAp || 0)" icon="Warning" tone="rose" :sub="`占应付余额 ${overview?.apOutstanding ? ((overview.overdueAp / overview.apOutstanding) * 100).toFixed(1) : '0.0'}%`" />
      </div>
      <div class="col-3">
        <StatCard label="本月付款" :value="compactMoney(overview?.paidThisMonth || 0)" icon="CreditCard" tone="amber" sub="本月实际支付的采购付款总额" />
      </div>
      <div class="col-3">
        <StatCard label="银行账户余额" :value="compactMoney(overview?.bankBalance || 0)" icon="Bank" tone="cyan" sub="总账银行科目余额" />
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
            <el-input v-model="keyword" class="search" placeholder="搜索应付单号 / 供应商 / 来源单号" clearable>
              <template #prefix><el-icon><Search /></el-icon></template>
            </el-input>
          </div>

          <el-table :data="paged" v-loading="loading" size="large" style="width: 100%" empty-text="暂无应付账款">
            <el-table-column label="应付单号 / 来源" min-width="190">
              <template #default="{ row }">
                <div class="strong money" style="font-size: 13px; color: var(--ink)">{{ row.apNo }}</div>
                <div class="faint" style="font-size: 12px; margin-top: 2px">{{ SOURCE_LABELS[row.sourceType] || row.sourceType }} · {{ row.sourceNo || '—' }}</div>
              </template>
            </el-table-column>
            <el-table-column label="供应商" min-width="180">
              <template #default="{ row }"><span class="strong" style="font-size: 13px">{{ row.supplierName }}</span></template>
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
            <el-table-column label="应付金额" width="115" align="right">
              <template #default="{ row }"><span class="money">{{ yuan(row.amount) }}</span></template>
            </el-table-column>
            <el-table-column label="已付" width="110" align="right">
              <template #default="{ row }"><span class="money" style="color: #047857">{{ yuan(row.paidAmount) }}</span></template>
            </el-table-column>
            <el-table-column label="未付余额" width="120" align="right">
              <template #default="{ row }">
                <span class="money strong" :style="{ color: toNumber(row.remainingAmount) > 0 ? 'var(--ink)' : 'var(--faint)' }">{{ yuan(row.remainingAmount) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="96">
              <template #default="{ row }"><StatusTag :status="row.displayStatus" /></template>
            </el-table-column>
            <el-table-column label="操作" width="110" fixed="right">
              <template #default="{ row }">
                <button v-if="canManage && row.displayStatus !== 'PAID'" class="link-btn" type="button" @click="openPay(row)">登记付款</button>
                <span v-else class="faint" style="font-size: 12px; padding-left: 4px">{{ row.displayStatus === 'PAID' ? '已结清' : '仅查看' }}</span>
              </template>
            </el-table-column>
          </el-table>
          <PagerBar v-model:page="page" v-model:page-size="pageSize" :total="total" unit="张" />
          <div class="flex-between" style="padding: 4px 20px 16px; font-size: 12.5px; color: var(--muted)">
            <span>当前筛选 {{ filtered.length }} 张单据</span>
            <span>未付余额合计 <b class="money strong" style="color: var(--ink); font-size: 14px">{{ yuan(filteredRemaining) }}</b></span>
          </div>
        </div>
      </div>

      <div class="col-3">
        <div class="app-card" style="height: 100%">
          <div class="card-head">
            <div>
              <div class="card-title"><el-icon color="#0891b2"><PieChart /></el-icon> 应付账龄分布</div>
              <div class="card-sub">按到期日划分 · 合计 {{ compactMoney(agingTotal) }}</div>
            </div>
          </div>
          <div v-for="(a, i) in agingRows" :key="a.label" style="padding: 11px 0; border-bottom: 1px dashed var(--line)">
            <div class="flex-between" style="font-size: 12.5px">
              <span class="strong" style="color: var(--ink-2)">{{ a.label }}</span>
              <span class="money strong">{{ yuan(a.amount, 0) }}</span>
            </div>
            <div class="rank-bar" style="margin-top: 7px"><i :style="{ width: `${Math.max(3, agingTotal ? (a.amount / agingTotal) * 100 : 0)}%`, background: ['linear-gradient(90deg,#38bdf8,#0ea5e9)', 'linear-gradient(90deg,#fbbf24,#f59e0b)', 'linear-gradient(90deg,#fb923c,#f97316)', 'linear-gradient(90deg,#f87171,#ef4444)', 'linear-gradient(90deg,#e11d48,#be123c)'][i] }"></i></div>
            <div class="faint" style="font-size: 11.5px; margin-top: 5px">{{ a.count }} 笔 · 占比 {{ agingTotal ? ((a.amount / agingTotal) * 100).toFixed(1) : '0.0' }}%</div>
          </div>
          <div class="mt-16" style="padding: 11px 12px; border-radius: 10px; background: #f0f9ff; border: 1px solid #bae6fd; font-size: 12px; color: #075985; line-height: 1.7">
            <b>付款建议：</b>优先安排逾期应付款项，维护供应商信用；结合现金流预测错峰付款，保留安全资金余额。
          </div>
        </div>
      </div>
    </div>

    <!-- 登记付款 -->
    <el-dialog v-model="dialogVisible" title="登记付款" width="540px" :close-on-click-modal="false">
      <template v-if="target">
        <div class="mb-16" style="padding: 13px 15px; border-radius: 12px; background: #f8faff; border: 1px solid var(--line); display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px">
          <div>
            <div class="faint" style="font-size: 11.5px">应付金额</div>
            <div class="strong money">{{ yuan(target.amount) }}</div>
          </div>
          <div>
            <div class="faint" style="font-size: 11.5px">已付金额</div>
            <div class="strong money" style="color: #047857">{{ yuan(target.paidAmount) }}</div>
          </div>
          <div>
            <div class="faint" style="font-size: 11.5px">未付余额</div>
            <div class="strong money" style="color: var(--primary-700)">{{ yuan(target.remainingAmount) }}</div>
          </div>
        </div>
        <el-form label-position="top">
          <div class="two-col-form">
            <el-form-item label="本次付款金额" required>
              <el-input-number v-model="form.amount" :min="0.01" :max="toNumber(target.remainingAmount)" :precision="2" :controls="false" style="width: 100%" />
            </el-form-item>
            <el-form-item label="付款日期">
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
              <el-input v-model="form.remark" placeholder="选填，如分期付款说明" />
            </el-form-item>
          </div>
        </el-form>
        <div class="faint" style="font-size: 12px; line-height: 1.7">
          付款成功后自动生成收付款记录、借记应付账款 / 贷记银行存款凭证；付款金额等于未付余额时，应付单自动结清为「已结清」。
        </div>
      </template>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitPay">确认付款</el-button>
      </template>
    </el-dialog>
  </div>
</template>
