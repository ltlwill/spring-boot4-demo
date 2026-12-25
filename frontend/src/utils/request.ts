import axios from 'axios'
import type { AxiosInstance, AxiosRequestConfig, AxiosResponse, InternalAxiosRequestConfig } from 'axios'
import { toast } from 'vue-sonner'
import { clearToken, getTokenName, getTokenValue, hasToken } from '@/utils/auth'
import {
  AuthRecoveryCancelledError,
  SessionRedirectedError,
  canPromptRelogin,
  isAppReady,
  isReplayableRequest,
  requestAuthRecovery,
} from '@/utils/auth-recovery'
import type { ApiResult } from '@/api/types'
import { t } from '@/i18n'

declare module 'axios' {
  export interface AxiosRequestConfig {
    /** 为 true 时不弹全局错误提示，由调用方就地展示错误 */
    silentError?: boolean
    /** 401 时是否允许重新登录后自动重放；默认仅 GET 查询类请求允许重放 */
    authReplay?: boolean
    /** 跳过 401 会话恢复与跳转登录（如登录、登出接口本身） */
    skipAuthRecovery?: boolean
  }
}

interface RetryableRequestConfig extends InternalAxiosRequestConfig {
  _authRecovered?: boolean
  _sentToken?: string
}

interface BlobUnauthorized {
  message?: string
}

const service: AxiosInstance = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL,
  timeout: 15000,
})

// 请求拦截：动态携带 Sa-Token 令牌（请求头名称取自登录时返回的 tokenName）
service.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const retryable = config as RetryableRequestConfig
  const tokenValue = getTokenValue()
  retryable._sentToken = tokenValue
  if (tokenValue) {
    config.headers.set(getTokenName(), tokenValue)
  }
  return config
})

function unauthorizedMessage(message?: string): string {
  return message || t('error.unauthorized')
}

function redirectToLogin(message?: string): Promise<never> {
  clearToken()
  const text = unauthorizedMessage(message)
  toast.error(text)
  if (typeof window !== 'undefined' && window.location.pathname !== '/login') {
    window.location.assign('/login')
  }
  return Promise.reject(new SessionRedirectedError(text))
}

function canRecoverSession(config: RetryableRequestConfig): boolean {
  return typeof window !== 'undefined' && canPromptRelogin({
    appReady: isAppReady(),
    onLoginPage: window.location.pathname === '/login',
    hasToken: hasToken(),
    skipAuthRecovery: config.skipAuthRecovery === true,
    alreadyRecovered: config._authRecovered === true,
  })
}

function replayWithFreshToken(config: RetryableRequestConfig): Promise<unknown> {
  if (!isReplayableRequest(config.method, config.authReplay)) {
    const text = t('relogin.actionSkipped')
    if (!config.silentError) toast.info(text)
    return Promise.reject(new Error(text))
  }
  config._authRecovered = true
  return service.request(config)
}

async function handleUnauthorized(config: RetryableRequestConfig, message?: string): Promise<unknown> {
  // 登录/登出等接口自行处理 401，不触发重新登录弹窗
  if (config.skipAuthRecovery) {
    return Promise.reject(new Error(unauthorizedMessage(message)))
  }
  // 请求发出时携带的是旧令牌，而当前已有更新后的令牌：说明另一个请求已完成重新登录
  const sentToken = config._sentToken
  if (typeof sentToken === 'string' && sentToken !== getTokenValue() && hasToken()) {
    return replayWithFreshToken(config)
  }
  if (!canRecoverSession(config)) {
    return redirectToLogin(message)
  }
  try {
    await requestAuthRecovery()
  } catch (error) {
    if (error instanceof AuthRecoveryCancelledError) {
      throw new AuthRecoveryCancelledError(unauthorizedMessage(message))
    }
    throw error
  }
  return replayWithFreshToken(config)
}

async function parseBlobUnauthorized(data: unknown): Promise<BlobUnauthorized | null> {
  if (typeof Blob === 'undefined' || !(data instanceof Blob) || !data.type.includes('json')) {
    return null
  }
  try {
    const body = JSON.parse(await data.text()) as ApiResult<unknown>
    return body?.code === 401 ? { message: body.message } : null
  } catch {
    return null
  }
}

// 响应拦截：统一解包后端 { code, message, data, timestamp } 结构
service.interceptors.response.use(
  async (response: AxiosResponse) => {
    const body = response.data as ApiResult<unknown>
    // 非标准响应（如文件流）原样返回；JSON 文本形式的 Blob 若是 401 则需要先解出错误
    if (body == null || typeof body.code !== 'number') {
      const blobUnauthorized = await parseBlobUnauthorized(response.data)
      if (blobUnauthorized) {
        return handleUnauthorized(response.config as RetryableRequestConfig, blobUnauthorized.message)
      }
      return response.data
    }
    if (body.code === 200) {
      return body.data
    }
    if (body.code === 401) {
      return handleUnauthorized(response.config as RetryableRequestConfig, body.message)
    }
    if (!response.config?.silentError) {
      toast.error(body.message || t('error.requestFailed'))
    }
    return Promise.reject(new Error(body.message || t('error.requestFailed')))
  },
  (error) => {
    const status = error?.response?.status as number | undefined
    const config = error?.config as RetryableRequestConfig | undefined
    const silent = config?.silentError === true
    if (status === 401) {
      if (config) {
        return handleUnauthorized(config, error?.response?.data?.message)
      }
      return redirectToLogin()
    }
    const fallback = error?.code === 'ECONNABORTED' || error?.code === 'ETIMEDOUT'
      ? t('error.timeout')
      : status !== undefined && status >= 500
        ? t('error.server')
        : error?.response
          ? t('error.requestFailed')
          : t('error.network')
    const message = error?.response?.data?.message || fallback
    if (!silent) {
      toast.error(message)
    }
    return Promise.reject(silent ? new Error(message) : error)
  },
)

export const http = {
  get<T>(url: string, params?: Record<string, unknown>, config?: AxiosRequestConfig): Promise<T> {
    return service.get(url, { ...config, params }) as unknown as Promise<T>
  },
  post<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
    return service.post(url, data, config) as unknown as Promise<T>
  },
  put<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
    return service.put(url, data, config) as unknown as Promise<T>
  },
  delete<T>(url: string, params?: Record<string, unknown>, config?: AxiosRequestConfig): Promise<T> {
    return service.delete(url, { ...config, params }) as unknown as Promise<T>
  },
}

export default service
