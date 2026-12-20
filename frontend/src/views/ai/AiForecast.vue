<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { aiApi } from '@/api/erp'
import type { ReplenishmentPlan, SalesForecast } from '@/types'
import { compactMoney, dateTimeText, money, monthShort, percent, qty, toNumber, yuan } from '@/utils/format'
import PageHeader from '@/components/PageHeader.vue'
import StatCard from '@/components/StatCard.vue'
import StatusTag from '@/components/StatusTag.vue'
import BaseChart from '@/components/BaseChart.vue'

const route = useRoute()
const router = useRouter()

const loading = ref(true)
const forecast = ref<SalesForecast | null>(null)
const plan = ref<ReplenishmentPlan | null>(null)
const tab = ref((route.query.tab as string) === 'replenish' ? 'replenish' : 'sales')

const forecastTotalAmount = computed(() => (plan.value?.items || []).reduce((sum, i) => sum + toNumber(i.estimatedAmount), 0))
const totalHistory = computed(() => (forecast.value?.history || []).reduce((sum, h) => sum + toNumber(h.revenue), 0) || 1)

const chartOption = computed(() => {
  const f = forecast.value
  if (!f) return {}
  const history = f.history || []
  const future = f.forecast || []
  const labels = [...history.map((h) => monthShort(h.month)), ...future.map((x) => `${monthShort(x.month)}·预测`)]
  const n = history.length
  const total = labels.length
  const historyData: (number | null)[] = []
  const predictedData: (number | null)[] = []
  const lowerData: (number | null)[] = []
  const bandData: (number | null)[] = []
  for (let i = 0; i < total; i++) {
    if (i < n) {
      historyData.push(history[i].revenue)
      predictedData.push(i === n - 1 ? history[i].revenue : null)
      lowerData.push(null)
      bandData.push(null)
    } else {
      const item = future[i - n]
      historyData.push(null)
      predictedData.push(item.predicted)
      lowerData.push(item.lower)
      bandData.push(Math.max(0, item.upper - item.lower))
    }
  }
  return {
    grid: { left: 8, right: 16, top: 38, bottom: 4, containLabel: true },
    tooltip: {
      trigger: 'axis',
      formatter: (params: any[]) => {
        const idx = params[0].dataIndex
        if (idx < n) {
          const row = history[idx]
          return `<b>${row.month}</b>（实际）<br/>营业收入：¥${money(row.revenue)}`
        }
        const item = future[idx - n]
        return `<b>${item.month}</b>（预测）<br/>预测收入：¥${money(item.predicted)}<br/>80% 置信区间：¥${money(item.lower)} ~ ¥${money(item.upper)}<br/>环比增长：${item.growthRate > 0 ? '+' : ''}${item.growthRate.toFixed(1)}%`
      }
    },
    legend: { top: 0, right: 0, data: ['历史收入', '预测收入'], itemWidth: 10, itemHeight: 10, textStyle: { color: '#64748b', fontSize: 11 } },
    xAxis: { type: 'category', data: labels, axisTick: { show: false }, axisLine: { lineStyle: { color: '#e2e8f0' } }, axisLabel: { color: '#64748b' } },
    yAxis: { type: 'value', axisLabel: { color: '#94a3b8', formatter: (v: number) => (v >= 10000 ? `${Math.round(v / 10000)}万` : v) }, splitLine: { lineStyle: { color: '#eef2f7' } } },
    series: [
      {
        name: '80% 置信区间',
        type: 'line',
        stack: 'band',
        symbol: 'none',
        silent: true,
        lineStyle: { opacity: 0 },
        areaStyle: { opacity: 0 },
        data: lowerData
      },
      {
        name: '80% 置信区间',
        type: 'line',
        stack: 'band',
        symbol: 'none',
        silent: true,
        lineStyle: { opacity: 0 },
        areaStyle: { color: 'rgba(99, 102, 241, 0.14)' },
        data: bandData,
        tooltip: { show: false }
      },
      {
        name: '历史收入',
        type: 'bar',
        barWidth: 24,
        data: historyData,
        itemStyle: {
          borderRadius: [6, 6, 0, 0],
          color: {
            type: 'linear', x: 0, y: 0, x2: 0, y2: 1,
            colorStops: [
              { offset: 0, color: '#334155' },
              { offset: 1, color: '#94a3b8' }
            ]
          }
        }
      },
      {
        name: '预测收入',
        type: 'line',
        smooth: true,
        symbolSize: 8,
        connectNulls: false,
        data: predictedData,
        lineStyle: { width: 3, color: '#6366f1', type: 'dashed' },
        itemStyle: { color: '#6366f1' }
      }
    ]
  }
})

async function load() {
  loading.value = true
  try {
    const [f, p] = await Promise.all([aiApi.forecast(), aiApi.replenishment()])
    forecast.value = f
    plan.value = p
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div v-loading="loading">
    <PageHeader title="智能预测" subtitle="基于历史经营数据的销售预测、智能补货计划与补货金额测算，让供应链先行一步">
      <el-button @click="load"><el-icon><Refresh /></el-icon> 重新测算</el-button>
      <el-button type="primary" @click="router.push('/purchase/orders?create=1')">
        <el-icon><ShoppingCart /></el-icon> 按计划下单
      </el-button>
    </PageHeader>

    <div class="forecast-banner">
      <div>
        <h3>下月预测营业收入 · {{ forecast?.forecast?.[0]?.month || '—' }}</h3>
        <p>{{ forecast?.explanation || '基于近 6 个月已确认收入的线性趋势拟合，并给出 80% 置信区间。' }}</p>
        <div class="flex gap-8 mt-8" style="flex-wrap: wrap">
          <span class="chip" style="background: rgba(255, 255, 255, 0.12); color: #e0e7ff">方法：{{ forecast?.method || '—' }}</span>
          <span class="chip" style="background: rgba(255, 255, 255, 0.12); color: #e0e7ff">拟合优度 R² = {{ forecast?.r2?.toFixed(2) || '—' }}</span>
        </div>
      </div>
      <div style="text-align: right">
        <div class="big">{{ compactMoney(forecast?.nextMonthForecast || 0) }}</div>
        <div style="font-size: 12px; color: #a5b4fc; margin-top: 4px">未来 {{ forecast?.forecast?.length || 0 }} 个月合计 {{ compactMoney(forecast?.totalForecast || 0) }}</div>
      </div>
    </div>

    <div class="grid-12 mb-16">
      <div class="col-3">
        <StatCard label="下月预测收入" :value="yuan(forecast?.nextMonthForecast || 0)" icon="TrendCharts" tone="indigo" :sub="`环比 ${(forecast?.forecast?.[0]?.growthRate || 0) >= 0 ? '+' : ''}${(forecast?.forecast?.[0]?.growthRate || 0).toFixed(1)}%`" />
      </div>
      <div class="col-3">
        <StatCard label="未来预测合计" :value="compactMoney(forecast?.totalForecast || 0)" icon="DataLine" tone="cyan" :sub="`覆盖 ${forecast?.forecast?.length || 0} 个月`" />
      </div>
      <div class="col-3">
        <StatCard label="预测拟合优度 R²" :value="forecast?.r2?.toFixed(2) || '0.00'" icon="Aim" tone="emerald" :sub="(forecast?.r2 || 0) >= 0.7 ? '趋势解释力较强' : (forecast?.r2 || 0) >= 0.4 ? '趋势中等，建议结合人工判断' : '波动较大，仅供参考'" />
      </div>
      <div class="col-3">
        <StatCard label="建议补货金额" :value="compactMoney(forecastTotalAmount)" icon="ShoppingCart" tone="amber" :sub="`${plan?.items?.length || 0} 个 SKU 需要补货`" />
      </div>
    </div>

    <el-tabs v-model="tab">
      <el-tab-pane label="销售预测" name="sales">
        <div class="grid-12">
          <div class="col-8">
            <div class="app-card">
              <div class="card-head">
                <div>
                  <div class="card-title"><el-icon color="#4f46e5"><DataAnalysis /></el-icon> 收入趋势与预测曲线</div>
                  <div class="card-sub">灰色柱为历史实际收入，虚线为模型预测值，浅色带为 80% 置信区间</div>
                </div>
              </div>
              <BaseChart :option="chartOption" :height="340" />
            </div>
          </div>
          <div class="col-4">
            <div class="app-card" style="height: 100%">
              <div class="card-head">
                <div>
                  <div class="card-title"><el-icon color="#0891b2"><Calendar /></el-icon> 预测明细</div>
                  <div class="card-sub">预测值、置信区间与环比增速</div>
                </div>
              </div>
              <div v-for="item in forecast?.forecast || []" :key="item.month" style="padding: 12px 0; border-bottom: 1px dashed var(--line)">
                <div class="flex-between">
                  <span class="strong" style="font-size: 13.5px">{{ item.month }}</span>
                  <span class="trend" :class="item.growthRate > 0.05 ? 'up' : item.growthRate < -0.05 ? 'down' : 'flat'">
                    {{ item.growthRate > 0 ? '+' : '' }}{{ item.growthRate.toFixed(1) }}%
                  </span>
                </div>
                <div class="money" style="font-size: 20px; font-weight: 800; margin: 4px 0 2px">{{ yuan(item.predicted) }}</div>
                <div class="faint" style="font-size: 12px">80% 置信区间：{{ yuan(item.lower, 0) }} ~ {{ yuan(item.upper, 0) }}</div>
              </div>
              <div class="mt-16" style="font-size: 12px; color: var(--muted); line-height: 1.7; padding: 10px 12px; background: #f8faff; border-radius: 10px">
                <b style="color: var(--ink-2)">如何解读：</b>
                {{ forecast?.explanation }}
              </div>
            </div>
          </div>
        </div>

        <div class="app-card section-gap">
          <div class="card-head">
            <div>
              <div class="card-title"><el-icon color="#94a3b8"><Clock /></el-icon> 历史月度收入</div>
              <div class="card-sub">作为预测模型的输入样本</div>
            </div>
          </div>
          <el-table :data="forecast?.history || []" size="large">
            <el-table-column prop="month" label="月份" width="160" />
            <el-table-column label="实际营业收入" align="right">
              <template #default="{ row }">
                <span class="money strong">{{ yuan(row.revenue) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="占 6 个月合计比例" width="260">
              <template #default="{ row }">
                <div class="flex gap-8">
                  <div class="rank-bar grow" style="margin-top: 0"><i :style="{ width: `${Math.min(100, (row.revenue / Math.max(1, totalHistory)) * 100)}%` }"></i></div>
                  <span class="faint nowrap" style="font-size: 12px">{{ percent((row.revenue / Math.max(1, totalHistory)) * 100) }}</span>
                </div>
              </template>
            </el-table-column>
          </el-table>
        </div>
      </el-tab-pane>

      <el-tab-pane label="智能补货计划" name="replenish">
        <div class="summary-strip" style="grid-template-columns: repeat(3, minmax(0, 1fr))">
          <div class="mini-stat">
            <div class="l">补货测算参数</div>
            <div class="v" style="font-size: 15px">{{ plan?.summary || '—' }}</div>
          </div>
          <div class="mini-stat">
            <div class="l">建议补货 SKU 数 / 预计金额</div>
            <div class="v">{{ plan?.items?.length || 0 }} 个 / {{ compactMoney(forecastTotalAmount) }}</div>
          </div>
          <div class="mini-stat">
            <div class="l">测算生成时间</div>
            <div class="v" style="font-size: 15px">{{ dateTimeText(plan?.generatedAt) }}</div>
          </div>
        </div>

        <div class="app-card flush">
          <div class="card-head" style="padding: 18px 22px 0; margin-bottom: 8px">
            <div>
              <div class="card-title"><el-icon color="#0e9f6e"><Box /></el-icon> 补货建议清单</div>
              <div class="card-sub">{{ plan?.method }}</div>
            </div>
            <div class="flex gap-8">
              <span class="chip soft-primary">提前期 {{ plan?.leadTimeDays || 0 }} 天</span>
              <span class="chip soft-primary">覆盖 {{ plan?.coverDays || 0 }} 天</span>
              <span class="chip soft-primary">回看 {{ plan?.lookbackDays || 0 }} 天</span>
            </div>
          </div>
          <el-table :data="plan?.items || []" size="large" empty-text="当前库存充足，暂无补货建议">
            <el-table-column label="商品" min-width="240">
              <template #default="{ row }">
                <div class="table-product">
                  <span class="sku-badge">{{ row.sku.slice(0, 2) }}</span>
                  <div class="grow">
                    <div class="strong" style="font-size: 13px">{{ row.name }}</div>
                    <div class="faint" style="font-size: 11.5px">{{ row.sku }} · 单位 {{ row.unit || '个' }}</div>
                  </div>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="紧急度" width="90">
              <template #default="{ row }"><StatusTag :status="row.urgency" /></template>
            </el-table-column>
            <el-table-column label="现存 / 可用" width="130" align="right">
              <template #default="{ row }"><span class="money">{{ qty(row.onHand) }} / {{ qty(row.available) }}</span></template>
            </el-table-column>
            <el-table-column label="安全库存" width="95" align="right">
              <template #default="{ row }"><span class="money">{{ qty(row.safetyStock) }}</span></template>
            </el-table-column>
            <el-table-column label="日均出库" width="95" align="right">
              <template #default="{ row }"><span class="money">{{ qty(row.avgDailyOut) }}</span></template>
            </el-table-column>
            <el-table-column label="目标库存" width="95" align="right">
              <template #default="{ row }"><span class="money">{{ qty(row.targetStock) }}</span></template>
            </el-table-column>
            <el-table-column label="建议补货" width="105" align="right">
              <template #default="{ row }"><span class="money strong" style="color: var(--primary-700)">{{ qty(row.suggestedQty) }}</span></template>
            </el-table-column>
            <el-table-column label="预计金额" width="120" align="right">
              <template #default="{ row }"><span class="money strong">{{ yuan(row.estimatedAmount) }}</span></template>
            </el-table-column>
            <el-table-column label="建议理由" min-width="220">
              <template #default="{ row }"><span class="muted" style="font-size: 12.5px; line-height: 1.5">{{ row.reason }}</span></template>
            </el-table-column>
          </el-table>
        </div>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>
