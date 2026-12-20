import { defineStore } from 'pinia'
import { authApi } from '@/api/erp'
import type { UserInfo } from '@/types'

function readUser(): UserInfo | null {
  try {
    const raw = localStorage.getItem('leen_user')
    return raw ? (JSON.parse(raw) as UserInfo) : null
  } catch (_) {
    return null
  }
}

export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: localStorage.getItem('leen_token') || '',
    tenant: localStorage.getItem('leen_tenant') || 'leen',
    user: readUser() as UserInfo | null
  }),
  getters: {
    isLoggedIn: (state) => Boolean(state.token),
    isAdmin: (state) => state.user?.role === 'ADMIN',
    displayName: (state) => state.user?.displayName || '访客',
    roleName: (state) => state.user?.roleName || ''
  },
  actions: {
    can(permission?: string) {
      if (!permission) return true
      return !!this.user?.permissions?.includes(permission)
    },
    async login(username: string, password: string, tenant = 'leen') {
      this.tenant = tenant.trim() || 'leen'
      localStorage.setItem('leen_tenant', this.tenant)
      const result = await authApi.login(username, password)
      this.token = result.token
      this.user = result.user
      localStorage.setItem('leen_token', result.token)
      localStorage.setItem('leen_user', JSON.stringify(result.user))
      return result.user
    },
    async fetchMe() {
      const user = await authApi.me()
      this.user = user
      localStorage.setItem('leen_user', JSON.stringify(user))
      return user
    },
    logout() {
      this.token = ''
      this.user = null
      localStorage.removeItem('leen_token')
      localStorage.removeItem('leen_user')
    }
  }
})
