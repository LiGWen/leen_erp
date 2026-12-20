<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { dashboardApi, aiApi } from '@/api/erp'
import type { AiInsight, AiStatus, DashboardOverview } from '@/types'
import { compactMoney, dateText, money, monthShort, percent, signedPercent, yuan } from '@/utils/format'
import { useAuthStore } from '@/stores/auth'
import PageHeader from '@/components/PageHeader.vue'
import StatCard from '@/components/StatCard.vue'
import StatusTag from '@/components/StatusTag.vue'
import BaseChart from '@/components/BaseChart.vue'

const router = useRouter()
const auth = useAuthStore()

const loading = ref(true)
const data = ref<DashboardOverview | null>(null)
const insights = ref<AiInsight[]>([])
const aiStatus = ref<AiStatus | null>(null)

const greeting = computed(() => {
  const h = new Date().getHours()
  if (h < 6) return '夜深了'
  if (h < 12) return '上午好'
  if (h < 14) return '中午好'
  if (h < 18) return '下午好'
  return '晚上好'
})

const heroLine = computed(() => {
  const d = data.value
  if (!d) return ''
  const mom = d.revenueMoM > 0 ? `环比增长 ${signedPercent(d.revenueMoM)}` : d.revenueMoM < 0 ? `环比下降 ${Math.abs(d.revenueMoM).toFixed(1)}%` : '环比持平'
  return `本月已实现营业收入 ${yuan(d.revenueThisMonth)}，${mom}，毛利率 ${percent(d.grossMargin)}；当前待发货 ${d.pendingShipments} 单、待收货 ${d.pendingReceipts} 单，逾期应收 ${yuan(d.overdueAr)}。`
})

const topInsights = computed(() => insights.value.slice(0, 3))
const maxCustomer = computed(() => Math.max(1, ...(data.value?.topCustomers || []).map((c) => c.revenue)))
const maxProduct = computed(() => Math.max(1, ...(data.value?.topProducts || []).map((p) => p.revenue)))

const salesOption = computed(() => {
  const trend = data.value?.salesTrend || []
  return {
    grid: { left: 8, right: 12, top: 36, bottom: 4, containLabel: true },
    tooltip: {
      trigger: 'axis',
      formatter: (params: any[]) => {
        const idx = params[0].dataIndex
        const row = trend[idx]
        return `<b>${row.month}</b><br/>营业收入：¥${money(row.revenue)}<br/>营业成本：¥${money(row.cost)}<br/>毛利：¥${money(row.grossProfit)}<br/>订单数：${row.orders} 单`
      }
    },
    legend: { top: 0, right: 0, itemWidth: 10, itemHeight: 10, textStyle: { color: '#64748b', fontSize: 11 } },
    xAxis: {
      type: 'category',
      data: trend.map((t) => monthShort(t.month)),
      axisLine: { lineStyle: { color: '#e2e8f0' } },
      axisTick: { show: false },
      axisLabel: { color: '#64748b' }
    },
    yAxis: [
      {
        type: 'value',
        axisLabel: { color: '#94a3b8', formatter: (v: number) => (v >= 10000 ? `${v / 10000}万` : v) },
        splitLine: { lineStyle: { color: '#eef2f7' } }
      }
    ],
    series: [
      {
        name: '营业收入',
        type: 'bar',
        barWidth: 22,
        data: trend.map((t) => t.revenue),
        itemStyle: {
          borderRadius: [6, 6, 0, 0],
          color: {
            type: 'linear', x: 0, y: 0, x2: 0, y2: 1,
            colorStops: [
              { offset: 0, color: '#6366f1' },
              { offset: 1, color: '#c7d2fe' }
            ]
          }
        }
      },
      {
        name: '毛利',
        type: 'line',
        smooth: true,
        symbolSize: 7,
        data: trend.map((t) => t.grossProfit),
        lineStyle: { width: 3, color: '#06b6d4' },
        itemStyle: { color: '#06b6d4' },
        areaStyle: {
          color: {
            type: 'linear', x: 0, y: 0, x2: 0, y2: 1,
            colorStops: [
              { offset: 0, color: 'rgba(6,182,212,0.18)' },
              { offset: 1, color: 'rgba(6,182,212,0)' }
            ]
          }
        }
      }
    ]
  }
})

const cashOption = computed(() => {
  const rows = data.value?.cashflow || []
  return {
    grid: { left: 8, right: 12, top: 34, bottom: 4, containLabel: true },
    tooltip: {
      trigger: 'axis',
      formatter: (params: any[]) => {
        const row = rows[params[0].dataIndex]
        return `<b>${row.month}</b><br/>现金流入：¥${money(row.inflow)}<br/>现金流出：¥${money(row.outflow)}<br/>净现金流：¥${money(row.net)}`
      }
    },
    legend: { top: 0, right: 0, itemWidth: 10, itemHeight: 10, textStyle: { color: '#64748b', fontSize: 11 } },
    xAxis: { type: 'category', data: rows.map((r) => monthShort(r.month)), axisTick: { show: false }, axisLine: { lineStyle: { color: '#e2e8f0' } }, axisLabel: { color: '#64748b' } },
    yAxis: { type: 'value', axisLabel: { color: '#94a3b8', formatter: (v: number) => (Math.abs(v) >= 10000 ? `${Math.round(v / 10000)}万` : v) }, splitLine: { lineStyle: { color: '#eef2f7' } } },
    series: [
      { name: '流入', type: 'bar', barWidth: 14, data: rows.map((r) => r.inflow), itemStyle: { color: '#34d399', borderRadius: [4, 4, 0, 0] } },
      { name: '流出', type: 'bar', barWidth: 14, data: rows.map((r) => r.outflow), itemStyle: { color: '#fbbf24', borderRadius: [4, 4, 0, 0] } },
      { name: '净现金流', type: 'line', smooth: true, symbolSize: 6, data: rows.map((r) => r.net), lineStyle: { width: 2.5, color: '#4f46e5' }, itemStyle: { color: '#4f46e5' } }
    ]
  }
})

const agingOption = computed(() => {
  const rows = data.value?.arAging || []
  return {
    grid: { left: 8, right: 16, top: 10, bottom: 4, containLabel: true },
    tooltip: { trigger: 'axis', formatter: (p: any[]) => `${p[0].name}<br/>应收余额：¥${money(p[0].value)}<br/>单据数：${rows[p[0].dataIndex]?.count || 0} 笔` },
    xAxis: { type: 'value', axisLabel: { color: '#94a3b8', formatter: (v: number) => (v >= 10000 ? `${Math.round(v / 10000)}万` : v) }, splitLine: { lineStyle: { color: '#eef2f7' } } },
    yAxis: { type: 'category', inverse: true, data: rows.map((r) => r.label), axisTick: { show: false }, axisLine: { show: false }, axisLabel: { color: '#475569', fontWeight: 600 } },
    series: [
      {
        type: 'bar',
        barWidth: 16,
        data: rows.map((r, i) => ({ value: r.amount, itemStyle: { color: ['#34d399', '#fbbf24', '#fb923c', '#f43f5e', '#be123c'][i] || '#6366f1', borderRadius: [0, 8, 8, 0] } })),
        label: { show: true, position: 'right', formatter: (p: any) => compactMoney(p.value), color: '#475569', fontSize: 11, fontWeight: 600 }
      }
    ]
  }
})

const quickTiles = [
  { icon: 'Plus', title: '新建销售订单', desc: '报价 → 审核 → 发货', path: '/sales/orders?create=1', bg: '#eef2ff', color: '#4f46e5' },
  { icon: 'ShoppingCart', title: '新建采购订单', desc: '下单 → 到货 → 入库', path: '/purchase/orders?create=1', bg: '#ecfeff', color: '#0891b2', perm: 'purchase:view' },
  { icon: 'EditPen', title: 'AI 文书生成', desc: '催款函 / 跟进邮件', path: '/ai/drafts', bg: '#f5f3ff', color: '#7c3aed', perm: 'ai:use' },
  { icon: 'TrendCharts', title: '智能补货计划', desc: '按出库速度测算', path: '/ai/forecast?tab=replenish', bg: '#ecfdf5', color: '#0e9f6e', perm: 'ai:use' }
]

function canSee(perm?: string) {
  return !perm || auth.can(perm)
}

function openInsight(item: AiInsight) {
  if (item.actionPath) router.push(item.actionPath)
}

async function load() {
  loading.value = true
  try {
    const [ov, ins, st] = await Promise.all([
      dashboardApi.overview(),
      aiApi.insights().catch(() => [] as AiInsight[]),
      aiApi.status().catch(() => null)
    ])
    data.value = ov
    insights.value = ins
    aiStatus.value = st
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div v-loading="loading">
    <PageHeader title="经营驾驶舱" :subtitle="`数据截至 ${dateText(data?.date)} · 实时汇总销售、库存、财务与生产关键指标`">
      <el-button @click="load"><el-icon><Refresh /></el-icon> 刷新</el-button>
      <el-button type="primary" @click="router.push('/ai/assistant')">
        <el-icon><MagicStick /></el-icon> 问 AI 助手
      </el-button>
    </PageHeader>

    <div class="hero-strip">
      <div>
        <span class="eyebrow"><el-icon><Sunny /></el-icon> {{ dateText(data?.date) }} · 经营简报</span>
        <h2>{{ greeting }}，{{ auth.displayName }}。今天的企业正在有序运转。</h2>
        <p>{{ heroLine }}</p>
      </div>
      <div class="hero-actions">
        <button class="hero-btn" type="button" @click="router.push('/ai/forecast')">
          <el-icon><TrendCharts /></el-icon> 销售预测
        </button>
        <button class="hero-btn solid" type="button" @click="router.push('/ai/assistant')">
          <el-icon><MagicStick /></el-icon> 生成经营摘要
        </button>
      </div>
    </div>

    <div class="grid-12 mb-16">
      <div class="col-3">
        <StatCard label="本月营业收入" :value="yuan(data?.revenueThisMonth || 0)" :trend="data?.revenueMoM" icon="TrendCharts" tone="indigo" :trend-label="`上月 ${compactMoney(data?.revenueLastMonth || 0)}`" />
      </div>
      <div class="col-3">
        <StatCard label="本月毛利" :value="yuan(data?.grossProfitThisMonth || 0)" :trend="data?.grossProfitMoM" icon="Coin" tone="emerald" :trend-label="`毛利率 ${percent(data?.grossMargin || 0)}`" />
      </div>
      <div class="col-3">
        <StatCard label="库存资产" :value="compactMoney(data?.inventoryValue || 0)" icon="Box" tone="cyan" :sub="`${data?.skuCount || 0} 个在库 SKU · 低库存 ${data?.lowStockCount || 0}`" />
      </div>
      <div class="col-3">
        <StatCard label="应收账款余额" :value="compactMoney(data?.arOutstanding || 0)" icon="Money" tone="rose" :sub="`其中逾期 ${compactMoney(data?.overdueAr || 0)}`" />
      </div>
    </div>

    <div class="grid-12 mb-16 align-start">
      <div class="col-8">
        <div class="app-card">
          <div class="card-head">
            <div>
              <div class="card-title"><el-icon color="#4f46e5"><DataAnalysis /></el-icon> 近 6 个月销售趋势</div>
              <div class="card-sub">营业收入与毛利走势 · 本月新签订单 {{ data?.ordersThisMonth || 0 }} 单，发货 {{ data?.shippedThisMonth || 0 }} 单</div>
            </div>
            <span class="chip soft-primary">月度汇总</span>
          </div>
          <BaseChart :option="salesOption" :height="320" />
        </div>
      </div>
      <div class="col-4">
        <div class="app-card insight-card">
          <div class="card-head">
            <div>
              <div class="card-title"><el-icon color="#7c3aed"><MagicStick /></el-icon> AI 经营洞察</div>
              <div class="card-sub">{{ aiStatus?.online ? '云端大模型 + 本地规则引擎' : '本地智能引擎 · 零配置可用' }}</div>
            </div>
            <button class="link-btn" type="button" @click="router.push('/ai/assistant')">问 AI →</button>
          </div>
          <div v-if="topInsights.length" class="insight-list fill compact">
            <div v-for="item in topInsights" :key="item.id" class="insight-item" :class="`sev-${item.severity}`" @click="openInsight(item)" style="cursor: pointer">
              <div class="insight-head">
                <span class="pill" :class="{ danger: item.severity === 'HIGH' || item.severity === 'CRITICAL', warning: item.severity === 'MEDIUM', violet: item.severity === 'LOW', info: item.severity === 'INFO' }">{{ item.categoryLabel }}</span>
                <span class="insight-title">{{ item.title }}</span>
                <span class="insight-metric">{{ item.metric }}</span>
              </div>
              <div class="insight-summary">{{ item.summary }}</div>
            </div>
          </div>
          <div v-else class="empty-note">暂无洞察，添加业务数据后 AI 将自动分析</div>
          <div class="insight-more flex-between">
            <span class="faint" style="font-size: 12px">共 {{ insights.length }} 条洞察 · 点击卡片直达对应业务</span>
            <button class="link-btn" type="button" @click="router.push('/ai/assistant')">查看全部 →</button>
          </div>
        </div>
      </div>
    </div>

    <div class="grid-12 mb-16">
      <div class="col-4">
        <div class="app-card" style="height: 100%">
          <div class="card-head">
            <div>
              <div class="card-title"><el-icon color="#0891b2"><Filter /></el-icon> 销售订单漏斗</div>
              <div class="card-sub">按状态统计订单数量与金额</div>
            </div>
          </div>
          <div v-for="stage in data?.orderFunnel || []" :key="stage.status" class="rank-row" style="justify-content: space-between">
            <div class="flex gap-8">
              <StatusTag :status="stage.status" />
              <span class="muted" style="font-size: 12.5px">{{ stage.count }} 单</span>
            </div>
            <span class="rank-val">{{ yuan(stage.amount, 0) }}</span>
          </div>
          <div class="mt-16" style="padding-top: 12px; border-top: 1px dashed var(--line); display: flex; justify-content: space-between; font-size: 12.5px">
            <span class="muted">草稿待确认 / 待发货</span>
            <span class="strong">{{ data?.draftSales || 0 }} 单 / {{ data?.pendingShipments || 0 }} 单</span>
          </div>
        </div>
      </div>

      <div class="col-4">
        <div class="app-card" style="height: 100%">
          <div class="card-head">
            <div>
              <div class="card-title"><el-icon color="#4f46e5"><Trophy /></el-icon> 客户收入 TOP 5</div>
              <div class="card-sub">按已确认及发货订单收入排名</div>
            </div>
            <button class="link-btn" type="button" @click="router.push('/customers')">客户 →</button>
          </div>
          <div v-for="(c, i) in data?.topCustomers || []" :key="c.customerId" class="rank-row">
            <span class="rank-no" :class="{ top: i < 3 }">{{ i + 1 }}</span>
            <div class="grow">
              <div class="flex-between">
                <span class="rank-name">{{ c.name }}</span>
                <span class="rank-val">{{ compactMoney(c.revenue) }}</span>
              </div>
              <div class="rank-bar"><i :style="{ width: `${Math.max(4, (c.revenue / maxCustomer) * 100)}%` }"></i></div>
            </div>
            <span class="faint nowrap" style="font-size: 11.5px; width: 44px; text-align: right">{{ c.orders }} 单</span>
          </div>
          <div v-if="!(data?.topCustomers || []).length" class="empty-note">暂无客户收入数据</div>
        </div>
      </div>

      <div class="col-4">
        <div class="app-card" style="height: 100%">
          <div class="card-head">
            <div>
              <div class="card-title"><el-icon color="#0e9f6e"><Goods /></el-icon> 畅销商品 TOP 5</div>
              <div class="card-sub">按销售收入排名 · 占比为收入贡献度</div>
            </div>
            <button class="link-btn" type="button" @click="router.push('/products')">商品 →</button>
          </div>
          <div v-for="(p, i) in data?.topProducts || []" :key="p.productId" class="rank-row">
            <span class="rank-no" :class="{ top: i < 3 }">{{ i + 1 }}</span>
            <div class="grow">
              <div class="flex-between">
                <span class="rank-name">{{ p.name }}</span>
                <span class="rank-val">{{ compactMoney(p.revenue) }}</span>
              </div>
              <div class="rank-bar"><i :style="{ width: `${Math.max(4, (p.revenue / maxProduct) * 100)}%` }"></i></div>
            </div>
            <span class="faint nowrap" style="font-size: 11.5px; width: 44px; text-align: right">{{ p.share }}%</span>
          </div>
          <div v-if="!(data?.topProducts || []).length" class="empty-note">暂无商品销售数据</div>
        </div>
      </div>
    </div>

    <div class="grid-12 mb-16">
      <div class="col-5">
        <div class="app-card" style="height: 100%">
          <div class="card-head">
            <div>
              <div class="card-title"><el-icon color="#0891b2"><Wallet /></el-icon> 近 6 个月现金流</div>
              <div class="card-sub">收付款实际发生额 · 本月回款 {{ compactMoney(data?.receivedThisMonth || 0) }}，付款 {{ compactMoney(data?.paidThisMonth || 0) }}</div>
            </div>
          </div>
          <BaseChart :option="cashOption" :height="250" />
        </div>
      </div>
      <div class="col-4">
        <div class="app-card" style="height: 100%">
          <div class="card-head">
            <div>
              <div class="card-title"><el-icon color="#e11d48"><AlarmClock /></el-icon> 应收账款账龄</div>
              <div class="card-sub">余额 {{ compactMoney(data?.arOutstanding || 0) }} · 逾期 {{ compactMoney(data?.overdueAr || 0) }}</div>
            </div>
          </div>
          <BaseChart :option="agingOption" :height="250" />
        </div>
      </div>
      <div class="col-3">
        <div class="app-card" style="height: 100%">
          <div class="card-head">
            <div>
              <div class="card-title"><el-icon color="#7c3aed"><Grid /></el-icon> 快捷入口</div>
              <div class="card-sub">常用业务一步直达</div>
            </div>
          </div>
          <div class="quick-grid" style="grid-template-columns: repeat(2, minmax(0, 1fr))">
            <template v-for="t in quickTiles" :key="t.path">
              <div v-if="canSee(t.perm)" class="quick-tile" @click="router.push(t.path)">
                <span class="qi" :style="{ background: t.bg, color: t.color }"><el-icon><component :is="t.icon" /></el-icon></span>
                <div>
                  <div class="qt">{{ t.title }}</div>
                  <div class="qd">{{ t.desc }}</div>
                </div>
              </div>
            </template>
          </div>
          <div class="mt-16" style="padding: 12px 14px; border-radius: 12px; background: #f8faff; border: 1px dashed #dbe3f0; font-size: 12px; line-height: 1.7; color: var(--muted)">
            <div class="flex-between"><span>银行账户余额</span><b class="money" style="color: var(--ink)">{{ yuan(data?.bankBalance || 0) }}</b></div>
            <div class="flex-between mt-8"><span>应付账款余额</span><b class="money" style="color: var(--ink)">{{ yuan(data?.apOutstanding || 0) }}</b></div>
            <div class="flex-between mt-8"><span>其中逾期应付</span><b class="money" style="color: var(--rose)">{{ yuan(data?.overdueAp || 0) }}</b></div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>
