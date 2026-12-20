<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { aiApi } from '@/api/erp'
import type { AiStatus, DraftOption, DraftOptions, DraftResult } from '@/types'
import { dateTimeText } from '@/utils/format'
import PageHeader from '@/components/PageHeader.vue'
import AiMarkdown from '@/components/AiMarkdown.vue'

const loading = ref(true)
const generating = ref(false)
const options = ref<DraftOptions | null>(null)
const status = ref<AiStatus | null>(null)
const result = ref<DraftResult | null>(null)

const form = reactive({
  type: 'DUNNING',
  targetId: null as number | null,
  tone: 'PROFESSIONAL'
})

const types = [
  { key: 'DUNNING', title: '催款函', desc: '针对逾期应收的正式催收函件', icon: 'Bell', optionKey: 'receivables' },
  { key: 'SALES_FOLLOWUP', title: '客户跟进', desc: '基于成交与应收情况的回访邮件', icon: 'ChatLineSquare', optionKey: 'customers' },
  { key: 'PURCHASE_REMINDER', title: '采购催货', desc: '向供应商催促在途订单交付', icon: 'Van', optionKey: 'purchases' },
  { key: 'ORDER_SUMMARY', title: '订单摘要', desc: '面向客户确认订单明细与交期', icon: 'Document', optionKey: 'salesOrders' }
] as const

const tones = [
  { key: 'PROFESSIONAL', label: '专业正式', desc: '措辞严谨，适合对外公函' },
  { key: 'WARM', label: '温和亲切', desc: '维护长期合作关系' },
  { key: 'CONCISE', label: '简洁直接', desc: '重点突出，快速阅读' }
]

const currentType = computed(() => types.find((t) => t.key === form.type) || types[0])
const currentOptions = computed<DraftOption[]>(() => {
  const src = options.value
  if (!src) return []
  return ((src as any)[currentType.value.optionKey] || []) as DraftOption[]
})

watch(
  () => form.type,
  () => {
    form.targetId = currentOptions.value.length ? currentOptions.value[0].id : null
    result.value = null
  }
)

const toneLabel = computed(() => tones.find((t) => t.key === form.tone)?.label || form.tone)

async function generate() {
  if (!form.targetId) {
    ElMessage.warning('请先选择目标对象')
    return
  }
  generating.value = true
  try {
    result.value = await aiApi.draft({ type: form.type, targetId: form.targetId, tone: form.tone })
    ElMessage.success('文书已生成')
  } catch (_) {
    // 拦截器已提示
  } finally {
    generating.value = false
  }
}

async function copyContent() {
  if (!result.value) return
  const text = `${result.value.subject}\n\n${result.value.content}`
  try {
    await navigator.clipboard.writeText(text)
    ElMessage.success('已复制到剪贴板')
  } catch (_) {
    const el = document.createElement('textarea')
    el.value = text
    document.body.appendChild(el)
    el.select()
    document.execCommand('copy')
    document.body.removeChild(el)
    ElMessage.success('已复制到剪贴板')
  }
}

onMounted(async () => {
  loading.value = true
  try {
    const [opt, st] = await Promise.all([aiApi.draftOptions(), aiApi.status().catch(() => null)])
    options.value = opt
    status.value = st
    if (currentOptions.value.length) form.targetId = currentOptions.value[0].id
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <div v-loading="loading">
    <PageHeader title="AI 文书" subtitle="基于真实单据数据一键生成催款函、客户跟进、采购催货与订单摘要，事实零误差，语气可调">
      <span class="chip" :class="status?.online ? 'soft-success' : 'soft-primary'">
        <el-icon><component :is="status?.online ? 'Connection' : 'Cpu'" /></el-icon>
        {{ status?.online ? `${status.provider} 润色已启用` : '本地模板引擎 · 事实精确' }}
      </span>
    </PageHeader>

    <div class="doc-layout">
      <div class="app-card">
        <div class="card-head">
          <div>
            <div class="card-title"><el-icon color="#4f46e5"><Files /></el-icon> 选择文书类型</div>
            <div class="card-sub">四种高频场景，覆盖应收催收与客户、供应商沟通</div>
          </div>
        </div>
        <div class="type-grid">
          <div
            v-for="t in types"
            :key="t.key"
            class="type-card"
            :class="{ active: form.type === t.key }"
            @click="form.type = t.key"
          >
            <span class="ti"><el-icon><component :is="t.icon" /></el-icon></span>
            <div>
              <div class="tt">{{ t.title }}</div>
              <div class="td">{{ t.desc }}</div>
            </div>
          </div>
        </div>

        <div class="mt-20">
          <div class="card-title" style="font-size: 13.5px; margin-bottom: 8px">目标对象</div>
          <el-select v-model="form.targetId" placeholder="请选择目标对象" filterable style="width: 100%" size="large" :disabled="!currentOptions.length">
            <el-option v-for="o in currentOptions" :key="o.id" :label="o.label" :value="o.id">
              <div class="flex-between" style="gap: 16px">
                <div style="min-width: 0">
                  <div style="font-weight: 600; font-size: 13px">{{ o.label }}</div>
                  <div class="faint" style="font-size: 11.5px">{{ o.sublabel }}</div>
                </div>
                <span class="chip soft-primary">{{ o.tag }}</span>
              </div>
            </el-option>
          </el-select>
          <div v-if="!currentOptions.length" class="faint" style="font-size: 12px; margin-top: 8px">
            当前暂无适用于「{{ currentType.title }}」的业务单据。
          </div>
        </div>

        <div class="mt-20">
          <div class="card-title" style="font-size: 13.5px; margin-bottom: 8px">语气风格</div>
          <div class="filter-pills" style="width: 100%; justify-content: space-between">
            <button
              v-for="t in tones"
              :key="t.key"
              type="button"
              class="filter-pill grow"
              :class="{ active: form.tone === t.key }"
              :title="t.desc"
              @click="form.tone = t.key"
            >
              {{ t.label }}
            </button>
          </div>
          <div class="faint" style="font-size: 12px; margin-top: 8px">{{ tones.find((t) => t.key === form.tone)?.desc }}</div>
        </div>

        <el-button type="primary" size="large" style="width: 100%; margin-top: 22px; height: 44px" :loading="generating" @click="generate">
          <el-icon v-if="!generating"><MagicStick /></el-icon>
          {{ generating ? 'AI 正在撰写…' : '生成 AI 文书' }}
        </el-button>
        <div class="faint" style="font-size: 11.5px; line-height: 1.7; margin-top: 12px">
          金额、单号、日期、逾期天数等关键信息均由系统从业务单据直接取值；配置云端大模型后，AI 会在此基础上润色表达，不会改动事实数据。
        </div>
      </div>

      <div class="doc-paper">
        <div class="doc-paper-head">
          <div class="flex gap-8" style="flex-wrap: wrap">
            <span class="pill primary"><el-icon><Files /></el-icon> {{ currentType.title }}</span>
            <span v-if="result" class="chip">{{ toneLabel }}</span>
            <span v-if="result" class="chip soft-primary">{{ result.provider }} · {{ result.mode }}</span>
          </div>
          <div class="flex gap-8">
            <span v-if="result" class="faint" style="font-size: 11.5px">{{ dateTimeText(result.generatedAt) }}</span>
            <el-button v-if="result" size="small" @click="generate" :loading="generating">
              <el-icon><Refresh /></el-icon> 重新生成
            </el-button>
            <el-button v-if="result" size="small" type="primary" plain @click="copyContent">
              <el-icon><CopyDocument /></el-icon> 复制全文
            </el-button>
          </div>
        </div>

        <template v-if="result">
          <div class="doc-subject">{{ result.subject }}</div>
          <div class="doc-content">
            <AiMarkdown :content="result.content" />
          </div>
        </template>
        <div v-else class="doc-empty">
          <el-icon size="38" color="#c7d2fe"><EditPen /></el-icon>
          <div style="font-weight: 700; color: var(--ink-2); font-size: 15px">选择对象并点击「生成 AI 文书」</div>
          <div style="font-size: 12.5px; max-width: 380px; line-height: 1.7">
            以真实业务数据为底稿，自动带入单号、金额、账期与逾期天数，生成结构完整、可直接发送的专业文书。
          </div>
        </div>
      </div>
    </div>
  </div>
</template>
