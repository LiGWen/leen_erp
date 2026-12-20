import { http } from './http'
import type {
  AccountBalance, AiInsight, AiStatus, Bom, ChatMessage, Conversation, DashboardOverview, DraftOptions, DraftResult,
  FinanceOverview, JournalEntry, Partner, Payable, PaymentRecord, Product, PurchaseOrder, Receivable, ReplenishmentPlan,
  SalesForecast, SalesOrder, StockBalance, StockMovement, UserInfo, Warehouse, WorkOrder
} from '@/types'

const clean = (params: Record<string, any>) => {
  const out: Record<string, any> = {}
  Object.entries(params || {}).forEach(([k, v]) => {
    if (v !== '' && v !== undefined && v !== null && v !== false) out[k] = v
  })
  return out
}

export const authApi = {
  login: (username: string, password: string) => http.post<{ token: string; expiresIn: number; user: UserInfo }>('/auth/login', { username, password }),
  me: () => http.get<UserInfo>('/auth/me')
}

export const dashboardApi = {
  overview: () => http.get<DashboardOverview>('/dashboard/overview')
}

export const partnerApi = {
  list: (params: { type?: string; keyword?: string; status?: string } = {}) => http.get<Partner[]>('/partners', clean(params)),
  create: (data: any) => http.post<Partner>('/partners', data),
  update: (id: number, data: any) => http.put<Partner>(`/partners/${id}`, data)
}

export const productApi = {
  list: (params: { keyword?: string; category?: string; type?: string; status?: string } = {}) => http.get<Product[]>('/products', clean(params)),
  categories: () => http.get<string[]>('/products/categories'),
  create: (data: any) => http.post<Product>('/products', data),
  update: (id: number, data: any) => http.put<Product>(`/products/${id}`, data)
}

export const warehouseApi = {
  list: () => http.get<Warehouse[]>('/warehouses'),
  create: (data: any) => http.post<Warehouse>('/warehouses', data),
  update: (id: number, data: any) => http.put<Warehouse>(`/warehouses/${id}`, data)
}

export const salesApi = {
  list: (params: { status?: string; keyword?: string; customerId?: number } = {}) => http.get<SalesOrder[]>('/sales/orders', clean(params)),
  get: (id: number) => http.get<SalesOrder>(`/sales/orders/${id}`),
  create: (data: any) => http.post<SalesOrder>('/sales/orders', data),
  update: (id: number, data: any) => http.put<SalesOrder>(`/sales/orders/${id}`, data),
  confirm: (id: number) => http.post<SalesOrder>(`/sales/orders/${id}/confirm`),
  ship: (id: number) => http.post<SalesOrder>(`/sales/orders/${id}/ship`),
  cancel: (id: number) => http.post<SalesOrder>(`/sales/orders/${id}/cancel`)
}

export const purchaseApi = {
  list: (params: { status?: string; keyword?: string; supplierId?: number } = {}) => http.get<PurchaseOrder[]>('/purchase/orders', clean(params)),
  get: (id: number) => http.get<PurchaseOrder>(`/purchase/orders/${id}`),
  create: (data: any) => http.post<PurchaseOrder>('/purchase/orders', data),
  update: (id: number, data: any) => http.put<PurchaseOrder>(`/purchase/orders/${id}`, data),
  confirm: (id: number) => http.post<PurchaseOrder>(`/purchase/orders/${id}/confirm`),
  receive: (id: number) => http.post<PurchaseOrder>(`/purchase/orders/${id}/receive`),
  cancel: (id: number) => http.post<PurchaseOrder>(`/purchase/orders/${id}/cancel`)
}

export interface InventorySummary {
  totalValue: number
  skuCount: number
  lowStockCount: number
  lowOnlyCount: number
  outOfStockCount: number
  overStockCount: number
  warehouseCount: number
}

export const inventoryApi = {
  balances: (params: { keyword?: string; warehouseId?: number; lowStock?: boolean } = {}) => http.get<StockBalance[]>('/inventory/balances', clean(params)),
  summary: () => http.get<InventorySummary>('/inventory/summary'),
  movements: (params: { productId?: number; warehouseId?: number; type?: string; keyword?: string; limit?: number } = {}) =>
    http.get<StockMovement[]>('/inventory/movements', clean(params)),
  adjust: (data: { productId: number; warehouseId: number; targetQuantity: number; reason: string }) =>
    http.post<{ adjustmentNo: string; deltaQuantity: number; deltaValue: number }>('/inventory/adjustments', data),
  transfer: (data: { productId: number; fromWarehouseId: number; toWarehouseId: number; quantity: number; remark?: string }) =>
    http.post<{ transferNo: string }>('/inventory/transfers', data)
}

export const financeApi = {
  receivables: (params: { status?: string; keyword?: string } = {}) => http.get<Receivable[]>('/finance/receivables', clean(params)),
  receive: (id: number, data: any) => http.post<Receivable>(`/finance/receivables/${id}/receipts`, data),
  payables: (params: { status?: string; keyword?: string } = {}) => http.get<Payable[]>('/finance/payables', clean(params)),
  pay: (id: number, data: any) => http.post<Payable>(`/finance/payables/${id}/payments`, data),
  payments: (params: { direction?: string; keyword?: string; limit?: number } = {}) => http.get<PaymentRecord[]>('/finance/payments', clean(params)),
  overview: () => http.get<FinanceOverview>('/finance/overview'),
  entries: (limit = 150) => http.get<JournalEntry[]>('/finance/journal-entries', { limit }),
  accounts: () => http.get<AccountBalance[]>('/finance/accounts')
}

export interface ProductionOverview {
  total: number
  draft: number
  released: number
  inProgress: number
  completed: number
  cancelled: number
  completedThisMonth: number
  completedQtyThisMonth: number
  bomCount: number
  activeBomCount: number
}

export const productionApi = {
  overview: () => http.get<ProductionOverview>('/production/overview'),
  boms: () => http.get<Bom[]>('/production/boms'),
  createBom: (data: any) => http.post<Bom>('/production/boms', data),
  updateBom: (id: number, data: any) => http.put<Bom>(`/production/boms/${id}`, data),
  toggleBom: (id: number) => http.post<Bom>(`/production/boms/${id}/toggle`),
  workOrders: (params: { status?: string; keyword?: string } = {}) => http.get<WorkOrder[]>('/production/work-orders', clean(params)),
  createWorkOrder: (data: any) => http.post<WorkOrder>('/production/work-orders', data),
  release: (id: number) => http.post<WorkOrder>(`/production/work-orders/${id}/release`),
  start: (id: number) => http.post<WorkOrder>(`/production/work-orders/${id}/start`),
  complete: (id: number, quantity: number) => http.post<WorkOrder>(`/production/work-orders/${id}/complete`, { quantity }),
  cancel: (id: number) => http.post<WorkOrder>(`/production/work-orders/${id}/cancel`)
}

export const systemApi = {
  users: () => http.get<any[]>('/system/users'),
  roles: () => http.get<{ code: string; label: string; permissions: string[] }[]>('/system/roles'),
  createUser: (data: any) => http.post<any>('/system/users', data),
  toggleUser: (id: number, enabled: boolean) => http.put<any>(`/system/users/${id}/status`, { enabled }),
  resetPassword: (id: number, password: string) => http.put<any>(`/system/users/${id}/password`, { password }),
  auditLogs: (params: { module?: string; keyword?: string; limit?: number } = {}) => http.get<any[]>('/audit-logs', clean(params))
}

export interface SseHandlers {
  onMeta?: (meta: { conversationId: number; title: string; provider: string; mode: string }) => void
  onDelta?: (chunk: string) => void
  onDone?: (data: { messageId: number; provider: string; mode: string; suggestions: string[] }) => void
  onError?: (message: string) => void
}

export const aiApi = {
  status: () => http.get<AiStatus>('/ai/status'),
  insights: () => http.get<AiInsight[]>('/ai/insights'),
  conversations: () => http.get<Conversation[]>('/ai/conversations'),
  messages: (id: number) => http.get<ChatMessage[]>(`/ai/conversations/${id}/messages`),
  deleteConversation: (id: number) => http.delete<void>(`/ai/conversations/${id}`),
  forecast: () => http.get<SalesForecast>('/ai/forecast/sales'),
  replenishment: () => http.get<ReplenishmentPlan>('/ai/replenishment'),
  draftOptions: () => http.get<DraftOptions>('/ai/drafts/options'),
  draft: (data: { type: string; targetId?: number | null; tone: string }) => http.post<DraftResult>('/ai/drafts', data),
  chatStream: async (body: { conversationId?: number | null; message: string }, handlers: SseHandlers, signal?: AbortSignal) => {
    const token = localStorage.getItem('leen_token')
    const tenant = localStorage.getItem('leen_tenant') || 'leen'
    const response = await fetch('/api/ai/chat', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: token ? `Bearer ${token}` : '',
        'X-Tenant-Id': tenant
      },
      body: JSON.stringify(body),
      signal
    })
    if (!response.ok) {
      let message = `请求失败（${response.status}）`
      try {
        const json = await response.json()
        message = json.message || message
      } catch (_) {
        // ignore
      }
      handlers.onError?.(message)
      return
    }
    if (!response.body) {
      handlers.onError?.('浏览器不支持流式响应')
      return
    }
    const reader = response.body.getReader()
    const decoder = new TextDecoder('utf-8')
    let buffer = ''
    const dispatch = (block: string) => {
      const lines = block.split(/\r?\n/)
      let event = 'message'
      const dataLines: string[] = []
      for (const line of lines) {
        if (line.startsWith('event:')) event = line.slice(6).trim()
        else if (line.startsWith('data:')) dataLines.push(line.slice(5).trim())
      }
      if (!dataLines.length) return
      let payload: any
      try {
        payload = JSON.parse(dataLines.join('\n'))
      } catch (_) {
        payload = { content: dataLines.join('\n') }
      }
      if (event === 'meta') handlers.onMeta?.(payload)
      else if (event === 'delta') handlers.onDelta?.(payload.content || '')
      else if (event === 'done') handlers.onDone?.(payload)
      else if (event === 'error') handlers.onError?.(payload.message || 'AI 助手暂时无法回答')
    }
    while (true) {
      const { done, value } = await reader.read()
      if (done) break
      buffer += decoder.decode(value, { stream: true })
      let boundary = buffer.indexOf('\n\n')
      while (boundary >= 0) {
        const block = buffer.slice(0, boundary)
        buffer = buffer.slice(boundary + 2)
        if (block.trim()) dispatch(block)
        boundary = buffer.indexOf('\n\n')
      }
    }
    buffer += decoder.decode()
    if (buffer.trim()) dispatch(buffer)
  }
}
