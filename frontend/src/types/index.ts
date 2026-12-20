export interface UserInfo {
  id: number
  username: string
  displayName: string
  role: string
  roleName: string
  department?: string
  email?: string
  permissions: string[]
}

export interface LoginResult {
  token: string
  expiresIn: number
  user: UserInfo
}

export interface Partner {
  id: number
  type: string
  code: string
  name: string
  shortName?: string
  contactName?: string
  phone?: string
  email?: string
  address?: string
  taxNo?: string
  creditLimit: number
  settlementDays: number
  rating: string
  status: string
  remark?: string
}

export interface Product {
  id: number
  sku: string
  name: string
  category?: string
  spec?: string
  unit?: string
  productType: string
  salePrice: number
  purchasePrice: number
  standardCost: number
  taxRate: number
  safetyStock: number
  maxStock: number
  status: string
  remark?: string
}

export interface Warehouse {
  id: number
  code: string
  name: string
  location?: string
  manager?: string
  phone?: string
  defaultFlag: boolean
  status: string
  remark?: string
}

export interface OrderLine {
  id?: number
  productId: number
  sku: string
  productName: string
  unit?: string
  productType?: string
  quantity: number
  unitPrice: number
  taxRate: number
  netAmount: number
  taxAmount: number
  amount: number
  shippedQuantity?: number
  receivedQuantity?: number
}

export interface SalesOrder {
  id: number
  orderNo: string
  customerId: number
  customerCode: string
  customerName: string
  orderDate: string
  deliveryDate?: string
  status: string
  warehouseId: number
  warehouseName: string
  totalQuantity: number
  netAmount: number
  taxAmount: number
  totalAmount: number
  costAmount: number
  grossProfit: number
  salesperson?: string
  remark?: string
  confirmedAt?: string
  shippedDate?: string
  cancelledAt?: string
  createdAt?: string
  lines: OrderLine[]
}

export interface PurchaseOrder {
  id: number
  orderNo: string
  supplierId: number
  supplierCode: string
  supplierName: string
  orderDate: string
  expectedDate?: string
  status: string
  warehouseId: number
  warehouseName: string
  totalQuantity: number
  netAmount: number
  taxAmount: number
  totalAmount: number
  buyer?: string
  remark?: string
  confirmedAt?: string
  receivedDate?: string
  cancelledAt?: string
  createdAt?: string
  lines: OrderLine[]
}

export interface DashboardOverview {
  date: string
  revenueThisMonth: number
  revenueLastMonth: number
  revenueMoM: number
  grossProfitThisMonth: number
  grossMargin: number
  grossProfitMoM: number
  ordersThisMonth: number
  pendingShipments: number
  pendingReceipts: number
  draftSales: number
  shippedThisMonth: number
  inventoryValue: number
  lowStockCount: number
  skuCount: number
  arOutstanding: number
  overdueAr: number
  apOutstanding: number
  overdueAp: number
  bankBalance: number
  receivedThisMonth: number
  paidThisMonth: number
  salesTrend: { month: string; revenue: number; cost: number; grossProfit: number; orders: number }[]
  topCustomers: { customerId: number; name: string; revenue: number; orders: number; share: number }[]
  topProducts: { productId: number; sku: string; name: string; revenue: number; quantity: number; share: number }[]
  orderFunnel: { status: string; count: number; amount: number }[]
  arAging: { label: string; amount: number; count: number }[]
  cashflow: { month: string; inflow: number; outflow: number; net: number }[]
}

export interface AiInsight {
  id: string
  severity: string
  type: string
  categoryLabel: string
  title: string
  summary: string
  metric: string
  suggestion: string
  actionPath: string
  actionLabel: string
}

export interface AiStatus {
  mode: string
  provider: string
  model: string
  online: boolean
  features: string[]
  suggestions: string[]
}

export interface Conversation {
  id: number
  title: string
  lastMessageAt?: string
  createdAt: string
  updatedAt: string
}

export interface ChatMessage {
  id?: number
  role: 'user' | 'assistant'
  content: string
  provider?: string
  mode?: string
  createdAt?: string
  streaming?: boolean
  suggestions?: string[]
}

export interface StockBalance {
  id: number
  productId: number
  sku: string
  productName: string
  category?: string
  spec?: string
  unit?: string
  warehouseId: number
  warehouseName: string
  quantity: number
  lockedQuantity: number
  availableQuantity: number
  avgCost: number
  stockValue: number
  safetyStock: number
  maxStock: number
  stockStatus: string
  lastMovementAt?: string
}

export interface StockMovement {
  id: number
  movementNo: string
  movementType: string
  productId: number
  sku: string
  productName: string
  unit?: string
  warehouseId: number
  warehouseName: string
  quantity: number
  beforeQty: number
  afterQty: number
  unitCost: number
  amount: number
  sourceType?: string
  sourceNo?: string
  occurredAt: string
  remark?: string
  operator?: string
}

export interface Receivable {
  id: number
  arNo: string
  customerId: number
  customerName: string
  sourceType: string
  sourceNo: string
  invoiceDate: string
  dueDate: string
  amount: number
  paidAmount: number
  remainingAmount: number
  status: string
  displayStatus: string
  overdueDays: number
  remark?: string
  createdAt?: string
}

export interface Payable extends Omit<Receivable, 'arNo' | 'customerId' | 'customerName'> {
  apNo: string
  supplierId: number
  supplierName: string
}

export interface PaymentRecord {
  id: number
  paymentNo: string
  direction: string
  partyType: string
  partyId: number
  partyName: string
  sourceType: string
  sourceNo: string
  amount: number
  method: string
  paymentDate: string
  referenceNo?: string
  remark?: string
  operator?: string
}

export interface FinanceOverview {
  arOutstanding: number
  apOutstanding: number
  overdueAr: number
  overdueAp: number
  receivedThisMonth: number
  paidThisMonth: number
  bankBalance: number
  aging: { label: string; amount: number; count: number }[]
  cashflow: { month: string; inflow: number; outflow: number; net: number }[]
  receivableCount: number
  payableCount: number
}

export interface AccountBalance {
  code: string
  name: string
  type: string
  normalSide: string
  debitTotal: number
  creditTotal: number
  balance: number
}

export interface JournalEntry {
  id: number
  entryNo: string
  entryDate: string
  sourceType: string
  sourceNo?: string
  description: string
  lines: { accountCode: string; accountName: string; description?: string; debit: number; credit: number }[]
}

export interface Bom {
  id: number
  code: string
  productId: number
  sku: string
  productName: string
  unit?: string
  version: string
  active: boolean
  remark?: string
  unitCost: number
  standardCost: number
  salePrice: number
  grossMargin: number
  workOrderCount: number
  lines: { id?: number; productId: number; sku: string; productName: string; unit?: string; quantity: number; unitCost: number; lineCost: number; availableQty: number }[]
}

export interface WorkOrder {
  id: number
  orderNo: string
  bomId: number
  bomCode: string
  productId: number
  sku: string
  productName: string
  plannedQty: number
  completedQty: number
  warehouseId: number
  warehouseName: string
  status: string
  plannedStart?: string
  plannedEnd?: string
  releasedAt?: string
  completedAt?: string
  completedDate?: string
  materialCost: number
  remark?: string
  createdAt?: string
  requirements: { productId: number; sku: string; productName: string; unit?: string; requiredQty: number; issuedQty: number; availableQty: number; reservedQty: number; unitQuantity: number }[]
}

export interface SalesForecast {
  history: { month: string; revenue: number }[]
  forecast: { month: string; predicted: number; lower: number; upper: number; growthRate: number }[]
  method: string
  explanation: string
  r2: number
  nextMonthForecast: number
  totalForecast: number
}

export interface ReplenishmentPlan {
  items: {
    productId: number
    sku: string
    name: string
    unit?: string
    onHand: number
    available: number
    safetyStock: number
    avgDailyOut: number
    leadTimeDays: number
    coverDays: number
    targetStock: number
    suggestedQty: number
    estimatedAmount: number
    urgency: string
    reason: string
  }[]
  leadTimeDays: number
  coverDays: number
  lookbackDays: number
  method: string
  summary: string
  generatedAt: string
}

export interface DraftOption {
  id: number
  label: string
  sublabel: string
  tag: string
}

export interface DraftOptions {
  receivables: DraftOption[]
  customers: DraftOption[]
  purchases: DraftOption[]
  salesOrders: DraftOption[]
}

export interface DraftResult {
  type: string
  subject: string
  content: string
  provider: string
  mode: string
  targetLabel: string
  generatedAt: string
}
