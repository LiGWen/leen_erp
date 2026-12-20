<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { aiApi } from '@/api/erp'
import type { AiStatus, ChatMessage, Conversation } from '@/types'
import { dateTimeText, toNumber } from '@/utils/format'
import { useAuthStore } from '@/stores/auth'
import AiMarkdown from '@/components/AiMarkdown.vue'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const status = ref<AiStatus | null>(null)
const conversations = ref<Conversation[]>([])
const currentId = ref<number | null>(null)
const messages = ref<ChatMessage[]>([])
const input = ref('')
const sending = ref(false)
const loadingMessages = ref(false)
const scrollEl = ref<HTMLDivElement | null>(null)
const inputEl = ref<HTMLTextAreaElement | null>(null)
let controller: AbortController | null = null

const promptIcons = [
  { icon: 'DataAnalysis', bg: '#eef2ff', color: '#4f46e5' },
  { icon: 'Coin', bg: '#ecfdf5', color: '#0e9f6e' },
  { icon: 'Box', bg: '#ecfeff', color: '#0891b2' },
  { icon: 'Tickets', bg: '#fff7ed', color: '#ea580c' },
  { icon: 'SetUp', bg: '#f5f3ff', color: '#7c3aed' },
  { icon: 'TrendCharts', bg: '#fdf2f8', color: '#db2777' }
]

function modeLabel(mode?: string) {
  if (!mode) return ''
  if (mode.toUpperCase().includes('CLOUD') || mode.toUpperCase().includes('LLM') || mode.toUpperCase().includes('REMOTE')) return '云端大模型'
  if (mode.toUpperCase().includes('LOCAL')) return '本地智能引擎'
  return mode
}

async function scrollToBottom() {
  await nextTick()
  if (scrollEl.value) scrollEl.value.scrollTop = scrollEl.value.scrollHeight
}

async function loadConversations() {
  try {
    conversations.value = await aiApi.conversations()
  } catch (_) {
    conversations.value = []
  }
}

async function openConversation(id: number) {
  if (sending.value) return
  currentId.value = id
  loadingMessages.value = true
  try {
    messages.value = await aiApi.messages(id)
    await scrollToBottom()
  } catch (_) {
    messages.value = []
  } finally {
    loadingMessages.value = false
  }
}

function newChat() {
  if (controller) controller.abort()
  sending.value = false
  currentId.value = null
  messages.value = []
  input.value = ''
  nextTick(() => inputEl.value?.focus())
}

async function removeConversation(item: Conversation) {
  try {
    await ElMessageBox.confirm(`确定删除对话「${item.title}」吗？`, '删除对话', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消'
    })
  } catch (_) {
    return
  }
  try {
    await aiApi.deleteConversation(item.id)
    if (currentId.value === item.id) newChat()
    await loadConversations()
    ElMessage.success('对话已删除')
  } catch (_) {
    // 拦截器已提示
  }
}

function pickPrompt(text: string) {
  input.value = text
  send()
}

async function send(preset?: string) {
  const text = (preset ?? input.value).trim()
  if (!text || sending.value) return
  input.value = ''
  sending.value = true
  messages.value.push({ role: 'user', content: text, createdAt: new Date().toISOString() })
  messages.value.push({ role: 'assistant', content: '', streaming: true })
  const assistant = messages.value[messages.value.length - 1]
  await scrollToBottom()
  controller = new AbortController()
  let answer = ''
  try {
    await aiApi.chatStream(
      { conversationId: currentId.value, message: text },
      {
        onMeta: (meta) => {
          if (!currentId.value && meta.conversationId) {
            currentId.value = meta.conversationId
          }
          assistant.provider = meta.provider
          assistant.mode = meta.mode
        },
        onDelta: (chunk) => {
          answer += chunk
          assistant.content = answer
          scrollToBottom()
        },
        onDone: (done) => {
          assistant.streaming = false
          assistant.provider = done.provider
          assistant.mode = done.mode
          assistant.suggestions = done.suggestions || []
          if (!answer) assistant.content = '抱歉，这次没有生成有效回答，请换个问法再试。'
          scrollToBottom()
        },
        onError: (message) => {
          assistant.streaming = false
          assistant.content = answer || `⚠️ ${message}`
        }
      },
      controller.signal
    )
  } catch (error: any) {
    assistant.streaming = false
    if (error?.name !== 'AbortError') {
      assistant.content = answer || `⚠️ ${error?.message || 'AI 助手暂时无法回答，请稍后重试'}`
    }
  } finally {
    assistant.streaming = false
    sending.value = false
    controller = null
    loadConversations()
    scrollToBottom()
  }
}

function onKeydown(e: KeyboardEvent) {
  if (e.key === 'Enter' && !e.shiftKey && !e.isComposing) {
    e.preventDefault()
    send()
  }
}

function autoGrow() {
  const el = inputEl.value
  if (!el) return
  el.style.height = 'auto'
  el.style.height = `${Math.min(120, el.scrollHeight)}px`
}

onMounted(async () => {
  try {
    status.value = await aiApi.status()
  } catch (_) {
    status.value = null
  }
  await loadConversations()
  const preset = (route.query.q as string) || ''
  if (preset) {
    router.replace('/ai/assistant')
    send(preset)
  }
  nextTick(() => inputEl.value?.focus())
})

onBeforeUnmount(() => controller?.abort())
</script>

<template>
  <div class="ai-shell">
    <aside class="ai-conv-panel">
      <div class="ai-conv-head">
        <button class="ai-new-btn" type="button" @click="newChat">
          <el-icon><Plus /></el-icon> 开启新对话
        </button>
      </div>
      <div class="ai-conv-list">
        <div v-if="!conversations.length" class="empty-note" style="padding: 24px 8px">暂无历史对话<br />向 AI 提问后会保存在这里</div>
        <div
          v-for="c in conversations"
          :key="c.id"
          class="ai-conv-item"
          :class="{ active: currentId === c.id }"
          @click="openConversation(c.id)"
        >
          <div class="grow">
            <div class="t">{{ c.title }}</div>
            <div class="d">{{ dateTimeText(c.lastMessageAt || c.createdAt) }}</div>
          </div>
          <el-icon class="del" @click.stop="removeConversation(c)"><Delete /></el-icon>
        </div>
      </div>
    </aside>

    <section class="ai-main">
      <div class="ai-main-head">
        <div class="flex gap-12">
          <span class="ai-orb"><el-icon><MagicStick /></el-icon></span>
          <div>
            <div style="font-weight: 800; font-size: 15px; color: var(--ink)">AI 经营助手</div>
            <div class="faint" style="font-size: 12px; margin-top: 2px">
              {{ currentId ? '多轮上下文已关联 · 回答基于当前租户实时业务数据' : '支持销售、库存、财务、生产、预测等经营问题' }}
            </div>
          </div>
        </div>
        <div class="flex gap-8">
          <span class="chip" :class="status?.online ? 'soft-success' : 'soft-primary'">
            <el-icon><component :is="status?.online ? 'Connection' : 'Cpu'" /></el-icon>
            {{ status?.online ? `${status.provider} · ${status.model}` : (status?.provider || '本地智能引擎') }}
          </span>
        </div>
      </div>

      <div ref="scrollEl" class="ai-chat-scroll" v-loading="loadingMessages">
        <div v-if="!messages.length" class="ai-welcome">
          <div class="orb-big"><el-icon><MagicStick /></el-icon></div>
          <h3>{{ auth.displayName }}，想了解哪方面的经营情况？</h3>
          <p>
            {{ status?.online ? '已连接云端大模型，既能查询真实业务数据，也能进行开放式经营分析。' : '当前使用本地确定性引擎：直接读取真实单据与库存数据，给出可解释的回答；配置大模型密钥后可获得更强的开放对话能力。' }}
          </p>
          <div class="ai-prompt-grid">
            <div
              v-for="(s, i) in status?.suggestions || ['本月经营情况怎么样？', '哪些商品需要补货？', '应收账款有多少逾期？', '未来三个月销售预测如何？']"
              :key="s"
              class="ai-prompt"
              @click="pickPrompt(s)"
            >
              <span class="pi" :style="{ background: promptIcons[i % promptIcons.length].bg, color: promptIcons[i % promptIcons.length].color }">
                <el-icon><component :is="promptIcons[i % promptIcons.length].icon" /></el-icon>
              </span>
              <div>
                <div class="pt">{{ s }}</div>
                <div class="pd">点击即可获得基于实时数据的回答</div>
              </div>
            </div>
          </div>
        </div>

        <template v-else>
          <div v-for="(m, idx) in messages" :key="m.id || idx" class="msg-row" :class="m.role">
            <span class="msg-avatar">
              <el-icon v-if="m.role === 'assistant'"><MagicStick /></el-icon>
              <template v-else>{{ auth.displayName.slice(0, 1) }}</template>
            </span>
            <div class="msg-body">
              <template v-if="m.role === 'user'">
                <div class="msg-bubble">{{ m.content }}</div>
              </template>
              <template v-else>
                <div class="msg-bubble">
                  <div v-if="m.streaming && !m.content" class="typing-dots"><i></i><i></i><i></i></div>
                  <template v-else>
                    <AiMarkdown :content="m.content" />
                  </template>
                </div>
                <div class="msg-meta">
                  <span v-if="m.provider">{{ m.provider }}</span>
                  <span v-if="m.mode">· {{ modeLabel(m.mode) }}</span>
                  <span v-if="m.streaming">· 正在生成…</span>
                  <span v-else-if="m.createdAt">· {{ dateTimeText(m.createdAt) }}</span>
                </div>
                <div v-if="m.suggestions?.length && !m.streaming" class="msg-suggestions">
                  <button v-for="s in m.suggestions" :key="s" class="suggest-chip" type="button" @click="pickPrompt(s)">{{ s }}</button>
                </div>
              </template>
            </div>
          </div>
        </template>
      </div>

      <div class="ai-input-area">
        <div class="ai-input-box">
          <textarea
            ref="inputEl"
            v-model="input"
            rows="1"
            placeholder="向 AI 助手提问，例如：帮我分析本月毛利变化的原因…"
            @keydown="onKeydown"
            @input="autoGrow"
          ></textarea>
          <button class="ai-send-btn" type="button" :disabled="sending || !input.trim()" @click="send()" title="发送">
            <el-icon><component :is="sending ? 'Loading' : 'Promotion'" /></el-icon>
          </button>
        </div>
        <div class="ai-input-tip">
          <span>Enter 发送 · Shift + Enter 换行 · 回答由 AI 生成，重要决策请结合人工复核</span>
          <span v-if="sending" class="flex gap-4" style="color: var(--primary)">正在思考中…</span>
        </div>
      </div>
    </section>
  </div>
</template>
