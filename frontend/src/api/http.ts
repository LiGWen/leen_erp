import axios, { type AxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'

const instance = axios.create({
  baseURL: '/api',
  timeout: 60000
})

instance.interceptors.request.use((config) => {
  const token = localStorage.getItem('leen_token')
  const tenant = localStorage.getItem('leen_tenant') || 'leen'
  config.headers = config.headers || ({} as any)
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  config.headers['X-Tenant-Id'] = tenant
  return config
})

instance.interceptors.response.use(
  (response) => {
    const payload = response.data
    if (payload && typeof payload === 'object' && 'code' in payload) {
      if (payload.code === 0) {
        return payload.data as any
      }
      const message = payload.message || '请求失败'
      if (!(response.config as any).silent) {
        ElMessage.error(message)
      }
      return Promise.reject(new Error(message))
    }
    return payload
  },
  (error) => {
    const status = error.response?.status
    const message = error.response?.data?.message || (status ? `请求失败（${status}）` : '网络连接异常，请确认后端服务已启动')
    if (status === 401 && !String(error.config?.url || '').includes('/auth/login')) {
      localStorage.removeItem('leen_token')
      localStorage.removeItem('leen_user')
      if (!window.location.pathname.startsWith('/login')) {
        ElMessage.error('登录已失效，请重新登录')
        window.location.href = '/login'
      }
      return Promise.reject(new Error(message))
    }
    if (!(error.config as any)?.silent) {
      ElMessage.error(message)
    }
    return Promise.reject(new Error(message))
  }
)

function get<T>(url: string, params?: Record<string, any>, config?: AxiosRequestConfig): Promise<T> {
  return instance.get(url, { params, ...(config || {}) }) as unknown as Promise<T>
}

function post<T>(url: string, data?: any, config?: AxiosRequestConfig): Promise<T> {
  return instance.post(url, data, config) as unknown as Promise<T>
}

function put<T>(url: string, data?: any, config?: AxiosRequestConfig): Promise<T> {
  return instance.put(url, data, config) as unknown as Promise<T>
}

function del<T>(url: string, config?: AxiosRequestConfig): Promise<T> {
  return instance.delete(url, config) as unknown as Promise<T>
}

export const http = { get, post, put, delete: del, raw: instance }
