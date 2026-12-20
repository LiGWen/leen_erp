<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'

const props = withDefaults(
  defineProps<{
    page: number
    pageSize: number
    total: number
    pageSizes?: number[]
    unit?: string
  }>(),
  { pageSizes: () => [10, 20, 50], unit: '条' }
)

const emit = defineEmits<{
  (e: 'update:page', value: number): void
  (e: 'update:pageSize', value: number): void
}>()

/* 窄屏（手机）隐藏每页条数选择、减少页码按钮，避免横向溢出 */
const narrow = ref(false)
function syncWidth() {
  narrow.value = window.innerWidth <= 760
}
onMounted(() => {
  syncWidth()
  window.addEventListener('resize', syncWidth)
})
onBeforeUnmount(() => window.removeEventListener('resize', syncWidth))

const rangeText = computed(() => {
  if (!props.total) return '暂无数据'
  if (props.total <= props.pageSize) return `共 ${props.total} ${props.unit}`
  const start = (props.page - 1) * props.pageSize + 1
  const end = Math.min(props.total, props.page * props.pageSize)
  return `第 ${start}–${end} ${props.unit}，共 ${props.total} ${props.unit}`
})

function onSizeChange(size: number) {
  emit('update:pageSize', size)
  emit('update:page', 1)
}
</script>

<template>
  <div v-if="total > 0" class="table-pager">
    <span class="pager-info">{{ rangeText }}</span>
    <el-pagination
      :current-page="page"
      :page-size="pageSize"
      :page-sizes="pageSizes"
      :total="total"
      :pager-count="narrow ? 5 : 7"
      :size="narrow ? 'small' : 'default'"
      :layout="narrow ? 'prev, pager, next' : 'sizes, prev, pager, next'"
      background
      @update:current-page="emit('update:page', $event)"
      @update:page-size="onSizeChange"
    />
  </div>
</template>
