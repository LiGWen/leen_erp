import { computed, ref, watch, type ComputedRef, type Ref, type WatchSource } from 'vue'

export interface PagerOptions {
  /** 每页条数，默认 10 */
  pageSize?: number
  /** 筛选条件（ref 或 getter）：任意一项变化时自动回到第一页 */
  resetOn?: WatchSource[]
}

/**
 * 前端列表分页：对已经过筛选 / 搜索的数组做切片，不改变接口与统计口径。
 * 统计卡、合计金额仍基于完整筛选结果，只有表格展示当前页数据。
 */
export function usePager<T>(source: Ref<T[]> | ComputedRef<T[]>, options: PagerOptions = {}) {
  const page = ref(1)
  const pageSize = ref(options.pageSize ?? 10)

  const total = computed(() => source.value.length)
  const pageCount = computed(() => Math.max(1, Math.ceil(total.value / pageSize.value)))

  // 始终按有效页码切片：数据减少（删除 / 筛选）后不会停留在越界页码出现空白页
  const paged = computed(() => {
    const current = Math.min(Math.max(1, page.value), pageCount.value)
    const start = (current - 1) * pageSize.value
    return source.value.slice(start, start + pageSize.value)
  })

  watch(pageCount, (count) => {
    if (page.value > count) page.value = count
  })

  if (options.resetOn?.length) {
    watch(options.resetOn, () => {
      page.value = 1
    })
  }

  function resetPage() {
    page.value = 1
  }

  return { page, pageSize, total, pageCount, paged, resetPage }
}
