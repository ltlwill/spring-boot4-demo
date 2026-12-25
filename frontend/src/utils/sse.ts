import { clearToken, getTokenName, getTokenValue, hasToken } from '@/utils/auth'
import {
  AuthRecoveryCancelledError,
  canPromptRelogin,
  isAppReady,
  requestAuthRecovery,
} from '@/utils/auth-recovery'
import { t } from '@/i18n'
import { SseParser } from './sse-parser'
import type { SseEvent } from './sse-parser'

export interface PostSseOptions {
  signal?: AbortSignal
  onEvent: (event: SseEvent) => void
}

interface ErrorPayload {
  code?: number
  message?: string
}

async function readErrorPayload(response: Response): Promise<ErrorPayload | null> {
  try {
    const text = await response.text()
    return text ? (JSON.parse(text) as ErrorPayload) : null
  } catch {
    return null
  }
}

/**
 * POST + 流式 SSE。EventSource 无法携带 satoken 请求头，因此用 fetch + ReadableStream。
 * 后端鉴权失败等场景会返回普通 JSON 的 R 结构，这里统一转成异常。
 */
export async function postSse(url: string, body: unknown, options: PostSseOptions): Promise<void> {
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    Accept: 'text/event-stream',
  }
  const tokenValue = getTokenValue()
  if (tokenValue) headers[getTokenName()] = tokenValue

  const response = await fetch(`${import.meta.env.VITE_API_BASE_URL}${url}`, {
    method: 'POST',
    headers,
    body: JSON.stringify(body),
    signal: options.signal,
  })

  const contentType = response.headers.get('content-type') ?? ''
  if (!response.ok || !contentType.includes('text/event-stream')) {
    const payload = await readErrorPayload(response)
    if (payload?.code === 401) {
      const message = payload.message || t('error.unauthorized')
      const recoverable = typeof window !== 'undefined' && canPromptRelogin({
        appReady: isAppReady(),
        onLoginPage: window.location.pathname === '/login',
        hasToken: hasToken(),
      })
      if (recoverable) {
        try {
          await requestAuthRecovery()
        } catch (error) {
          throw new Error(error instanceof AuthRecoveryCancelledError ? message : t('error.requestFailed'))
        }
        // 流式请求不会重放，避免重复发送上一条消息
        throw new Error(t('relogin.actionSkipped'))
      }
      clearToken()
      if (typeof window !== 'undefined' && window.location.pathname !== '/login') {
        window.location.assign('/login')
      }
    }
    throw new Error(payload?.message || t('error.requestFailed'))
  }

  const reader = response.body?.getReader()
  if (!reader) throw new Error(t('error.requestFailed'))

  const parser = new SseParser()
  const decoder = new TextDecoder()
  try {
    while (true) {
      const { done, value } = await reader.read()
      if (done) break
      const events = parser.push(decoder.decode(value, { stream: true }))
      for (const event of events) options.onEvent(event)
    }
    const tail = parser.push(decoder.decode())
    for (const event of tail) options.onEvent(event)
    for (const event of parser.flush()) options.onEvent(event)
  } finally {
    reader.releaseLock()
  }
}
