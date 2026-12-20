import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { navGroups } from './nav'

const routes: RouteRecordRaw[] = [
  { path: '/login', name: 'Login', component: () => import('@/views/Login.vue'), meta: { public: true, title: '登录' } },
  {
    path: '/',
    component: () => import('@/layouts/AppLayout.vue'),
    redirect: '/dashboard',
    children: [
      { path: 'dashboard', component: () => import('@/views/Dashboard.vue'), meta: { title: '经营总览', group: '经营驾驶舱', permission: 'dashboard:view' } },
      { path: 'ai/assistant', component: () => import('@/views/ai/AiAssistant.vue'), meta: { title: 'AI 助手', group: 'AI 智能中枢', permission: 'ai:use' } },
      { path: 'ai/forecast', component: () => import('@/views/ai/AiForecast.vue'), meta: { title: '智能预测', group: 'AI 智能中枢', permission: 'ai:use' } },
      { path: 'ai/drafts', component: () => import('@/views/ai/AiDrafts.vue'), meta: { title: 'AI 文书', group: 'AI 智能中枢', permission: 'ai:use' } },
      { path: 'sales/orders', component: () => import('@/views/sales/SalesOrders.vue'), meta: { title: '销售订单', group: '客户与销售', permission: 'sales:view' } },
      { path: 'customers', component: () => import('@/views/masterdata/Partners.vue'), props: { type: 'CUSTOMER' }, meta: { title: '客户管理', group: '客户与销售', permission: 'master:view' } },
      { path: 'suppliers', component: () => import('@/views/masterdata/Partners.vue'), props: { type: 'SUPPLIER' }, meta: { title: '供应商管理', group: '采购与供应', permission: 'master:view' } },
      { path: 'purchase/orders', component: () => import('@/views/purchase/PurchaseOrders.vue'), meta: { title: '采购订单', group: '采购与供应', permission: 'purchase:view' } },
      { path: 'inventory', component: () => import('@/views/inventory/InventoryBalances.vue'), meta: { title: '库存余额', group: '库存与仓储', permission: 'inventory:view' } },
      { path: 'inventory/movements', component: () => import('@/views/inventory/InventoryMovements.vue'), meta: { title: '库存流水', group: '库存与仓储', permission: 'inventory:view' } },
      { path: 'warehouses', component: () => import('@/views/inventory/Warehouses.vue'), meta: { title: '仓库管理', group: '库存与仓储', permission: 'master:view' } },
      { path: 'production/work-orders', component: () => import('@/views/production/WorkOrders.vue'), meta: { title: '生产工单', group: '生产制造', permission: 'production:view' } },
      { path: 'production/boms', component: () => import('@/views/production/Boms.vue'), meta: { title: 'BOM 物料清单', group: '生产制造', permission: 'production:view' } },
      { path: 'finance/receivables', component: () => import('@/views/finance/Receivables.vue'), meta: { title: '应收管理', group: '财务管理', permission: 'finance:view' } },
      { path: 'finance/payables', component: () => import('@/views/finance/Payables.vue'), meta: { title: '应付管理', group: '财务管理', permission: 'finance:view' } },
      { path: 'finance/payments', component: () => import('@/views/finance/Payments.vue'), meta: { title: '收付款记录', group: '财务管理', permission: 'finance:view' } },
      { path: 'finance/ledger', component: () => import('@/views/finance/Ledger.vue'), meta: { title: '总账凭证', group: '财务管理', permission: 'finance:view' } },
      { path: 'products', component: () => import('@/views/masterdata/Products.vue'), meta: { title: '商品管理', group: '商品中心', permission: 'master:view' } },
      { path: 'system/users', component: () => import('@/views/system/Users.vue'), meta: { title: '用户与角色', group: '系统与扩展', permission: 'system:manage' } },
      { path: 'system/audit', component: () => import('@/views/system/AuditLogs.vue'), meta: { title: '操作审计', group: '系统与扩展', permission: 'system:manage' } },
      { path: 'about', component: () => import('@/views/system/About.vue'), meta: { title: '关于 Leen ERP', group: '系统与扩展' } }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/dashboard' }
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 })
})

export function firstAllowedPath(permissions: string[]): string {
  for (const group of navGroups) {
    for (const item of group.items) {
      if (!item.permission || permissions.includes(item.permission)) return item.path
    }
  }
  return '/about'
}

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  document.title = `${to.meta.title || '工作台'} · Leen ERP`
  if (to.meta.public) {
    if (auth.isLoggedIn && to.path === '/login') return '/dashboard'
    return true
  }
  if (!auth.isLoggedIn) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (!auth.user) {
    try {
      await auth.fetchMe()
    } catch (_) {
      auth.logout()
      return { path: '/login', query: { redirect: to.fullPath } }
    }
  }
  const permission = to.meta.permission as string | undefined
  if (permission && !auth.can(permission)) {
    ElMessage.warning('当前角色无权访问该页面，已返回可访问的工作台')
    return firstAllowedPath(auth.user?.permissions || [])
  }
  return true
})

export default router
