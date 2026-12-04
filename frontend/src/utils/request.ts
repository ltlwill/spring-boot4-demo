import axios from 'axios'
import type { AxiosInstance, AxiosResponse, InternalAxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'
import { clearToken, getTokenName, getTokenValue } from '@/utils/auth'
import type { ApiResult } from '@/api/types'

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
      ElMessage.error(body.message || '登录已失效，请重新登录')
      if (window.location.pathname !== '/login') {
        window.location.assign('/login')
      }
      return Promise.reject(new Error(body.message || 'Unauthorized'))
    }
    ElMessage.error(body.message || '请求失败')
    return Promise.reject(new Error(body.message || 'Request failed'))
  },
  (error) => {
    const status = error?.response?.status as number | undefined
    if (status === 401) {
      clearToken()
      ElMessage.error('登录已失效，请重新登录')
      if (window.location.pathname !== '/login') {
        window.location.assign('/login')
      }
    } else {
      const message = error?.response?.data?.message || error?.message || '网络异常'
      ElMessage.error(message)
    }
    return Promise.reject(error)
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
