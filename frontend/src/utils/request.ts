import axios from 'axios'
import type { AxiosInstance, AxiosResponse, InternalAxiosRequestConfig } from 'axios'
import { toast } from 'vue-sonner'
import { clearToken, getTokenName, getTokenValue } from '@/utils/auth'
import type { ApiResult } from '@/api/types'
import { t } from '@/i18n'

declare module 'axios' {
  export interface AxiosRequestConfig {
    /** 为 true 时不弹全局错误提示，由调用方就地展示错误 */
    silentError?: boolean
  }
}

const service: AxiosInstance = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL,
  timeout: 15000,
})

// 请求拦截：动态携带 Sa-Token 令牌（请求头名称取自登录时返回的 tokenName）
service.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const tokenValue = getTokenValue()
  if (tokenValue) {
    config.headers.set(getTokenName(), tokenValue)
  }
  return config
})

// 响应拦截：统一解包后端 { code, message, data, timestamp } 结构
service.interceptors.response.use(
  (response: AxiosResponse) => {
    const body = response.data as ApiResult<unknown>
    // 非标准响应（如文件流）原样返回
    if (body == null || typeof body.code !== 'number') {
      return response.data
    }
    if (body.code === 200) {
      return body.data
    }
    if (body.code === 401) {
      clearToken()
      toast.error(body.message || t('error.unauthorized'))
      if (window.location.pathname !== '/login') {
        window.location.assign('/login')
      }
      return Promise.reject(new Error(body.message || t('error.unauthorized')))
    }
    if (!response.config?.silentError) {
      toast.error(body.message || t('error.requestFailed'))
    }
    return Promise.reject(new Error(body.message || t('error.requestFailed')))
  },
  (error) => {
    const status = error?.response?.status as number | undefined
    const silent = error?.config?.silentError === true
    const fallback = error?.code === 'ECONNABORTED' || error?.code === 'ETIMEDOUT'
      ? t('error.timeout')
      : status !== undefined && status >= 500
        ? t('error.server')
        : error?.response
          ? t('error.requestFailed')
          : t('error.network')
    const message = error?.response?.data?.message || fallback
    if (status === 401) {
      clearToken()
      toast.error(t('error.unauthorized'))
      if (window.location.pathname !== '/login') {
        window.location.assign('/login')
      }
    } else if (!silent) {
      toast.error(message)
    }
    return Promise.reject(silent && status !== 401 ? new Error(message) : error)
  },
)

export const http = {
  get<T>(url: string, params?: Record<string, unknown>): Promise<T> {
    return service.get(url, { params }) as unknown as Promise<T>
  },
  post<T>(url: string, data?: unknown): Promise<T> {
    return service.post(url, data) as unknown as Promise<T>
  },
  put<T>(url: string, data?: unknown): Promise<T> {
    return service.put(url, data) as unknown as Promise<T>
  },
  delete<T>(url: string, params?: Record<string, unknown>): Promise<T> {
    return service.delete(url, { params }) as unknown as Promise<T>
  },
}

export default service
