export interface NavItem {
  label: string
  path: string
  icon: string
  permission?: string
  children?: { label: string; path: string; permission?: string }[]
}

export interface NavGroup {
  label: string
  items: NavItem[]
}

export const navGroups: NavGroup[] = [
  {
    label: '经营驾驶舱',
    items: [{ label: '经营总览', path: '/dashboard', icon: 'Odometer', permission: 'dashboard:view' }]
  },
  {
    label: 'AI 智能中枢',
    items: [
      { label: 'AI 助手', path: '/ai/assistant', icon: 'ChatDotRound', permission: 'ai:use' },
      { label: '智能预测', path: '/ai/forecast', icon: 'TrendCharts', permission: 'ai:use' },
      { label: 'AI 文书', path: '/ai/drafts', icon: 'EditPen', permission: 'ai:use' }
    ]
  },
  {
    label: '客户与销售',
    items: [
      { label: '销售订单', path: '/sales/orders', icon: 'Tickets', permission: 'sales:view' },
      { label: '客户管理', path: '/customers', icon: 'User', permission: 'master:view' }
    ]
  },
  {
    label: '采购与供应',
    items: [
      { label: '采购订单', path: '/purchase/orders', icon: 'ShoppingCart', permission: 'purchase:view' },
      { label: '供应商管理', path: '/suppliers', icon: 'OfficeBuilding', permission: 'master:view' }
    ]
  },
  {
    label: '库存与仓储',
    items: [
      { label: '库存余额', path: '/inventory', icon: 'Box', permission: 'inventory:view' },
      { label: '库存流水', path: '/inventory/movements', icon: 'List', permission: 'inventory:view' },
      { label: '仓库管理', path: '/warehouses', icon: 'House', permission: 'master:view' }
    ]
  },
  {
    label: '生产制造',
    items: [
      { label: '生产工单', path: '/production/work-orders', icon: 'SetUp', permission: 'production:view' },
      { label: 'BOM 物料清单', path: '/production/boms', icon: 'Files', permission: 'production:view' }
    ]
  },
  {
    label: '财务管理',
    items: [
      { label: '应收管理', path: '/finance/receivables', icon: 'Money', permission: 'finance:view' },
      { label: '应付管理', path: '/finance/payables', icon: 'Wallet', permission: 'finance:view' },
      { label: '收付款记录', path: '/finance/payments', icon: 'CreditCard', permission: 'finance:view' },
      { label: '总账凭证', path: '/finance/ledger', icon: 'Notebook', permission: 'finance:view' }
    ]
  },
  {
    label: '商品中心',
    items: [{ label: '商品管理', path: '/products', icon: 'Goods', permission: 'master:view' }]
  },
  {
    label: '系统与扩展',
    items: [
      { label: '用户与角色', path: '/system/users', icon: 'UserFilled', permission: 'system:manage' },
      { label: '操作审计', path: '/system/audit', icon: 'Document', permission: 'system:manage' },
      { label: '关于 Leen ERP', path: '/about', icon: 'InfoFilled' }
    ]
  }
]
