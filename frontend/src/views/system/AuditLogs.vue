<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { systemApi } from '@/api/erp'
import { dateTimeText } from '@/utils/format'
import { usePager } from '@/composables/usePager'
import PageHeader from '@/components/PageHeader.vue'
import PagerBar from '@/components/PagerBar.vue'

interface AuditRow {
  id: number
  module: string
  action: string
  targetType?: string
  targetId?: number
  summary: string
  detail?: string
  createdBy?: string
  createdAt?: string
}

const loading = ref(false)
const rows = ref<AuditRow[]>([])
const moduleFilter = ref('')
const keyword = ref('')
const limit = ref(200)

const modules = ['基础资料', '库存管理', '生产制造', '用户与权限', '认证中心', '财务核算', '采购管理', '销售管理']

const MODULE_TONES: Record<string, string> = {
  基础资料: 'info',
  库存管理: 'warning',
  生产制造: 'violet',
  用户与权限: 'danger',
  认证中心: 'neutral',
  财务核算: 'success',
  采购管理: 'primary',
  销售管理: 'primary'
}

const filtered = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  return rows.value.filter((r) => {
    if (moduleFilter.value && r.module !== moduleFilter.value) return false
    if (!kw) return true
    return [r.action, r.summary, r.detail || '', r.createdBy || '', r.targetType || ''].some((v) => String(v).toLowerCase().includes(kw))
  })
})

const { page, pageSize, total, paged } = usePager(filtered, { pageSize: 20, resetOn: [moduleFilter, keyword] })

const stats = computed(() => {
  const list = filtered.value
  const today = new Date().toISOString().slice(0, 10)
  const todayCount = list.filter((r) => String(r.createdAt || '').slice(0, 10) === today).length
  const operators = new Set(list.map((r) => r.createdBy).filter(Boolean))
  const moduleSet = new Set(list.map((r) => r.module))
  return { count: list.length, todayCount, operators: operators.size, modules: moduleSet.size }
})

const moduleCounts = computed(() => {
  const map: Record<string, number> = {}
  rows.value.forEach((r) => (map[r.module] = (map[r.module] || 0) + 1))
  return modules
    .map((m) => ({ module: m, count: map[m] || 0 }))
    .filter((x) => x.count > 0)
    .sort((a, b) => b.count - a.count)
})

async function load() {
  loading.value = true
  try {
    rows.value = await systemApi.auditLogs({ limit: limit.value })
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div>
    <PageHeader title="操作审计" subtitle="登录认证、基础建档、单据审核、库存变动、财务结算等关键操作全量留痕，满足内控与追溯要求">
      <el-button @click="load"><el-icon><Refresh /></el-icon> 刷新</el-button>
    </PageHeader>

    <div class="summary-strip">
      <div class="mini-stat">
        <div class="l">当前筛选日志</div>
        <div class="v">{{ stats.count }} <span class="unit">条</span></div>
        <div class="s">最近 {{ limit }} 条日志内统计</div>
      </div>
      <div class="mini-stat">
        <div class="l">今日操作</div>
        <div class="v" style="color: #4f46e5">{{ stats.todayCount }} <span class="unit">条</span></div>
        <div class="s">今日新增的审计记录</div>
      </div>
      <div class="mini-stat">
        <div class="l">操作人数</div>
        <div class="v" style="color: #047857">{{ stats.operators }} <span class="unit">人</span></div>
        <div class="s">范围内涉及的操作账号</div>
      </div>
      <div class="mini-stat">
        <div class="l">覆盖业务模块</div>
        <div class="v" style="color: #0891b2">{{ stats.modules }} <span class="unit">个</span></div>
        <div class="s">认证、销售、采购、库存、生产、财务、基础资料、系统</div>
      </div>
    </div>

    <div class="app-card flush">
      <div class="toolbar" style="padding: 16px 20px 0; margin-bottom: 12px">
        <div class="filter-pills">
          <button type="button" class="filter-pill" :class="{ active: moduleFilter === '' }" @click="moduleFilter = ''">全部模块</button>
          <button
            v-for="m in modules"
            :key="m"
            type="button"
            class="filter-pill"
            :class="{ active: moduleFilter === m }"
            @click="moduleFilter = m"
          >
            {{ m }}
          </button>
        </div>
        <div class="spacer"></div>
        <el-input v-model="keyword" class="search" placeholder="搜索操作 / 摘要 / 操作人" clearable>
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
      </div>

      <div v-if="moduleCounts.length" class="flex gap-8" style="padding: 0 20px 12px; flex-wrap: wrap">
        <span v-for="m in moduleCounts" :key="m.module" class="chip" :class="moduleFilter === m.module ? 'soft-primary' : ''">
          {{ m.module }} · {{ m.count }} 条
        </span>
      </div>

      <el-table :data="paged" v-loading="loading" size="large" style="width: 100%" empty-text="暂无审计日志">
        <el-table-column label="操作时间" width="160">
          <template #default="{ row }"><span class="money" style="font-size: 12.5px; color: var(--ink-2)">{{ dateTimeText(row.createdAt) }}</span></template>
        </el-table-column>
        <el-table-column label="业务模块" width="110">
          <template #default="{ row }">
            <span class="pill" :class="MODULE_TONES[row.module] || 'neutral'">{{ row.module }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="140">
          <template #default="{ row }"><span class="strong" style="font-size: 13px">{{ row.action }}</span></template>
        </el-table-column>
        <el-table-column label="操作摘要" min-width="300">
          <template #default="{ row }">
            <div style="font-size: 13px; color: var(--ink-2); line-height: 1.55">{{ row.summary }}</div>
            <div v-if="row.detail" class="faint" style="font-size: 12px; margin-top: 2px; line-height: 1.55; white-space: pre-wrap">{{ row.detail }}</div>
          </template>
        </el-table-column>
        <el-table-column label="对象" width="150">
          <template #default="{ row }">
            <template v-if="row.targetType">
              <span class="chip money">{{ row.targetType }}{{ row.targetId ? ` #${row.targetId}` : '' }}</span>
            </template>
            <span v-else class="faint">—</span>
          </template>
        </el-table-column>
        <el-table-column label="操作人" width="110">
          <template #default="{ row }">
            <span class="chip soft-primary">{{ row.createdBy || 'system' }}</span>
          </template>
        </el-table-column>
      </el-table>
      <PagerBar v-model:page="page" v-model:page-size="pageSize" :total="total" />
    </div>
  </div>
</template>
