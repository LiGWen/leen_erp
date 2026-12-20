export function toNumber(value: any, fallback = 0): number {
  const n = Number(value)
  return Number.isFinite(n) ? n : fallback
}

export function money(value: any, digits = 2): string {
  const n = toNumber(value)
  return n.toLocaleString('zh-CN', { minimumFractionDigits: digits, maximumFractionDigits: digits })
}

export function yuan(value: any, digits = 2): string {
  return `¥${money(value, digits)}`
}

export function compactMoney(value: any): string {
  const n = toNumber(value)
  const abs = Math.abs(n)
  if (abs >= 100000000) return `¥${(n / 100000000).toFixed(2)}亿`
  if (abs >= 100000) return `¥${(n / 10000).toFixed(2)}万`
  return yuan(n)
}

export function number(value: any, digits = 2): string {
  const n = toNumber(value)
  return n.toLocaleString('zh-CN', { minimumFractionDigits: 0, maximumFractionDigits: digits })
}

export function qty(value: any): string {
  const n = toNumber(value)
  return n.toLocaleString('zh-CN', { maximumFractionDigits: 4 })
}

export function percent(value: any, digits = 1): string {
  return `${toNumber(value).toFixed(digits)}%`
}

export function signedPercent(value: any, digits = 1): string {
  const n = toNumber(value)
  return `${n > 0 ? '+' : ''}${n.toFixed(digits)}%`
}

export function dateText(value?: string | null): string {
  if (!value) return '—'
  return String(value).slice(0, 10)
}

export function dateTimeText(value?: string | null): string {
  if (!value) return '—'
  return String(value).replace('T', ' ').slice(0, 16)
}

export function monthShort(value?: string): string {
  if (!value) return ''
  const parts = value.split('-')
  return parts.length >= 2 ? `${Number(parts[1])}月` : value
}

export function todayIso(): string {
  const d = new Date()
  const offset = d.getTimezoneOffset()
  return new Date(d.getTime() - offset * 60000).toISOString().slice(0, 10)
}

export function addDaysIso(days: number): string {
  const d = new Date()
  d.setDate(d.getDate() + days)
  const offset = d.getTimezoneOffset()
  return new Date(d.getTime() - offset * 60000).toISOString().slice(0, 10)
}

export interface StatusMeta {
  label: string
  tone: 'neutral' | 'info' | 'primary' | 'success' | 'warning' | 'danger' | 'violet'
}

const STATUS_MAP: Record<string, StatusMeta> = {
  ACTIVE: { label: '启用', tone: 'success' },
  INACTIVE: { label: '停用', tone: 'neutral' },
  DRAFT: { label: '草稿', tone: 'neutral' },
  CONFIRMED: { label: '已确认', tone: 'info' },
  SHIPPED: { label: '已发货', tone: 'success' },
  RECEIVED: { label: '已入库', tone: 'success' },
  CANCELLED: { label: '已取消', tone: 'danger' },
  RELEASED: { label: '已下达', tone: 'primary' },
  IN_PROGRESS: { label: '生产中', tone: 'warning' },
  COMPLETED: { label: '已完工', tone: 'success' },
  UNPAID: { label: '未结清', tone: 'warning' },
  PARTIAL: { label: '部分结清', tone: 'info' },
  PAID: { label: '已结清', tone: 'success' },
  OVERDUE: { label: '已逾期', tone: 'danger' },
  NORMAL: { label: '正常', tone: 'success' },
  LOW: { label: '低库存', tone: 'warning' },
  OUT: { label: '缺货', tone: 'danger' },
  OVER: { label: '超储', tone: 'violet' },
  SERVICE: { label: '服务', tone: 'info' },
  CRITICAL: { label: '紧急', tone: 'danger' },
  HIGH: { label: '高', tone: 'danger' },
  MEDIUM: { label: '中', tone: 'warning' },
  INFO: { label: '提示', tone: 'info' },
  RECEIPT: { label: '收款', tone: 'success' },
  PAYMENT: { label: '付款', tone: 'warning' },
  CUSTOMER: { label: '客户', tone: 'info' },
  SUPPLIER: { label: '供应商', tone: 'violet' },
  BOTH: { label: '客户 / 供应商', tone: 'primary' },
  GOODS: { label: '实物商品', tone: 'info' },
  PURCHASE_IN: { label: '采购入库', tone: 'success' },
  SALES_OUT: { label: '销售出库', tone: 'primary' },
  PRODUCTION_ISSUE: { label: '生产领料', tone: 'warning' },
  PRODUCTION_RECEIPT: { label: '完工入库', tone: 'success' },
  ADJUST_IN: { label: '盘盈入库', tone: 'success' },
  ADJUST_OUT: { label: '盘亏出库', tone: 'danger' },
  TRANSFER_IN: { label: '调拨入库', tone: 'info' },
  TRANSFER_OUT: { label: '调拨出库', tone: 'violet' },
  OPENING: { label: '期初导入', tone: 'neutral' }
}

export function statusInfo(status?: string, overrideLabel?: string): StatusMeta {
  const meta = STATUS_MAP[status || ''] || { label: status || '—', tone: 'neutral' as const }
  return overrideLabel ? { ...meta, label: overrideLabel } : meta
}

export const METHOD_LABELS: Record<string, string> = {
  BANK: '银行转账',
  CASH: '现金',
  WECHAT: '微信',
  ALIPAY: '支付宝',
  OTHER: '其他'
}

export function methodLabel(method?: string): string {
  return METHOD_LABELS[method || ''] || method || '—'
}

export const WAREHOUSE_TYPE_LABELS: Record<string, string> = {
  DUNNING: '催款函',
  SALES_FOLLOWUP: '客户跟进',
  PURCHASE_REMINDER: '采购催货',
  ORDER_SUMMARY: '订单摘要'
}

export function trimZero(value: any): string {
  const n = toNumber(value)
  return Number.isInteger(n) ? String(n) : String(Number(n.toFixed(4)))
}
