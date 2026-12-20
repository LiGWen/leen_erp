<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { navGroups, type NavItem } from '@/router/nav'
import { useAuthStore } from '@/stores/auth'
import { aiApi } from '@/api/erp'
import BrandMark from '@/components/BrandMark.vue'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const collapsed = ref(localStorage.getItem('leen_nav_collapsed') === '1')
const aiOnline = ref(false)
const isMobile = ref(typeof window !== 'undefined' && window.innerWidth <= 900)
const mobileOpen = ref(false)

function onResize() {
  isMobile.value = window.innerWidth <= 900
  if (!isMobile.value) mobileOpen.value = false
}

const visibleGroups = computed(() =>
  navGroups
    .map((group) => ({ ...group, items: group.items.filter((item) => auth.can(item.permission)) }))
    .filter((group) => group.items.length > 0)
)

const pageTitle = computed(() => (route.meta.title as string) || '工作台')
const groupLabel = computed(() => (route.meta.group as string) || '工作台')
const initial = computed(() => (auth.user?.displayName || 'L').slice(0, 1))

function toggle() {
  if (isMobile.value) {
    mobileOpen.value = !mobileOpen.value
    return
  }
  collapsed.value = !collapsed.value
  localStorage.setItem('leen_nav_collapsed', collapsed.value ? '1' : '0')
}

function isActive(item: NavItem) {
  return route.path === item.path
}

async function logout() {
  try {
    await ElMessageBox.confirm('确定退出当前登录账号吗？', '退出登录', {
      type: 'warning',
      confirmButtonText: '退出',
      cancelButtonText: '取消'
    })
  } catch (_) {
    return
  }
  auth.logout()
  router.push('/login')
}

onMounted(async () => {
  window.addEventListener('resize', onResize)
  if (!auth.user) await auth.fetchMe().catch(() => undefined)
  if (auth.can('ai:use')) {
    aiApi
      .status()
      .then((s) => (aiOnline.value = s.online))
      .catch(() => undefined)
  }
})

onBeforeUnmount(() => window.removeEventListener('resize', onResize))
</script>

<template>
  <div class="app-shell">
    <aside class="sidebar" :class="{ collapsed: collapsed && !isMobile, 'mobile-open': mobileOpen }">
      <div class="sidebar-brand">
        <BrandMark :size="38" />
        <div class="brand-text">
          <span class="brand-name">Leen ERP</span>
          <span class="brand-sub">AI Native Suite</span>
        </div>
      </div>
      <nav class="sidebar-nav">
        <template v-for="group in visibleGroups" :key="group.label">
          <div class="nav-group-label">{{ group.label }}</div>
          <router-link
            v-for="item in group.items"
            :key="item.path"
            :to="item.path"
            class="nav-item"
            :class="{ active: isActive(item) }"
            :title="item.label"
            @click="mobileOpen = false"
          >
            <el-icon><component :is="item.icon" /></el-icon>
            <span class="nav-label">{{ item.label }}</span>
          </router-link>
        </template>
      </nav>
      <div class="sidebar-foot">
        <div class="sidebar-foot-card">
          <div class="v">Leen ERP v1.0.1</div>
          <div class="s">合作 · leen_wh@163.com</div>
        </div>
      </div>
    </aside>
    <div v-if="mobileOpen" class="sidebar-overlay" @click="mobileOpen = false"></div>

    <div class="main-area">
      <header class="topbar">
        <div class="topbar-left">
          <button class="icon-btn" type="button" @click="toggle" :title="isMobile ? '打开菜单' : collapsed ? '展开菜单' : '收起菜单'">
            <el-icon><component :is="isMobile || collapsed ? 'Expand' : 'Fold'" /></el-icon>
          </button>
          <div class="crumb">
            <span>{{ groupLabel }}</span>
            <span class="sep">/</span>
            <span class="current">{{ pageTitle }}</span>
          </div>
        </div>
        <div class="topbar-right">
          <span v-if="auth.can('ai:use')" class="chip" :class="aiOnline ? 'soft-success' : 'soft-primary'">
            <el-icon><component :is="aiOnline ? 'Connection' : 'Cpu'" /></el-icon>
            {{ aiOnline ? 'AI 云端引擎已连接' : 'AI 本地智能引擎' }}
          </span>
          <button v-if="auth.can('ai:use')" class="ai-top-btn" type="button" @click="router.push('/ai/assistant')">
            <el-icon><MagicStick /></el-icon>
            <span>问 AI 助手</span>
          </button>
          <el-dropdown trigger="click">
            <div class="user-chip">
              <span class="avatar">{{ initial }}</span>
              <div class="user-meta">
                <span class="n">{{ auth.displayName }}</span>
                <span class="r">{{ auth.roleName }}</span>
              </div>
              <el-icon size="12" color="#94a3b8"><ArrowDown /></el-icon>
            </div>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item disabled>
                  <div>
                    <div style="font-weight: 700; color: var(--ink)">{{ auth.user?.displayName }}</div>
                    <div style="font-size: 11.5px">{{ auth.user?.department }} · {{ auth.user?.email }}</div>
                  </div>
                </el-dropdown-item>
                <el-dropdown-item divided @click="router.push('/about')">
                  <el-icon><InfoFilled /></el-icon> 关于 Leen ERP
                </el-dropdown-item>
                <el-dropdown-item @click="router.push('/ai/assistant')" v-if="auth.can('ai:use')">
                  <el-icon><MagicStick /></el-icon> AI 助手
                </el-dropdown-item>
                <el-dropdown-item divided @click="logout">
                  <el-icon><SwitchButton /></el-icon> 退出登录
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </header>
      <main class="page-container">
        <router-view :key="route.fullPath" />
      </main>
    </div>
  </div>
</template>
