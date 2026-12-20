<script setup lang="ts">
import { computed } from 'vue'

const props = withDefaults(
  defineProps<{
    label: string
    value: string
    sub?: string
    icon?: string
    tone?: 'indigo' | 'cyan' | 'emerald' | 'amber' | 'rose' | 'violet'
    trend?: number | null
    trendLabel?: string
    invertTrend?: boolean
  }>(),
  { tone: 'indigo', trend: null, trendLabel: '', invertTrend: false }
)

const tones: Record<string, { c: string; s: string }> = {
  indigo: { c: '#4f46e5', s: '#eef2ff' },
  cyan: { c: '#0891b2', s: '#ecfeff' },
  emerald: { c: '#0e9f6e', s: '#ecfdf5' },
  amber: { c: '#d97706', s: '#fffbeb' },
  rose: { c: '#e11d48', s: '#fff1f2' },
  violet: { c: '#7c3aed', s: '#f5f3ff' }
}
const toneStyle = computed(() => ({ '--tone': tones[props.tone].c, '--tone-soft': tones[props.tone].s }))
const trendClass = computed(() => {
  if (props.trend === null || props.trend === undefined) return 'flat'
  const v = props.invertTrend ? -props.trend : props.trend
  if (v > 0.005) return 'up'
  if (v < -0.005) return 'down'
  return 'flat'
})
const trendText = computed(() => {
  if (props.trend === null || props.trend === undefined) return ''
  const n = Number(props.trend)
  return `${n > 0 ? '+' : ''}${n.toFixed(1)}%`
})
</script>

<template>
  <div class="stat-card" :style="toneStyle">
    <div class="stat-top">
      <span class="stat-label">{{ label }}</span>
      <span class="stat-icon"><el-icon><component :is="icon || 'DataLine'" /></el-icon></span>
    </div>
    <div class="stat-value">{{ value }}</div>
    <div class="stat-foot">
      <span v-if="trend !== null && trend !== undefined" class="trend" :class="trendClass">
        <el-icon :size="11"><component :is="trend >= 0 ? 'Top' : 'Bottom'" /></el-icon>{{ trendText }}
      </span>
      <span>{{ trendLabel || sub }}</span>
    </div>
  </div>
</template>
