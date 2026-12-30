import { http } from '@/utils/request'
import type { PageQuery, PageResult } from './user'

export type OnlineAuthType = 1 | 2 | 3

export interface OnlineSession {
  sessionId: string
  userId?: number | null
  username?: string | null
  nickname?: string | null
  loginIp?: string | null
  userAgent?: string | null
  loginTime?: string | null
  expireTime?: string | null
  authType?: OnlineAuthType | null
  current: boolean
  sessionCount: number
}

export interface OnlineSessionQuery extends PageQuery {
  username?: string
  ip?: string
}

export const pageOnlineSessionsApi = (params: OnlineSessionQuery): Promise<PageResult<OnlineSession>> =>
  http.get('/online/sessions', { ...params })

export const kickoutSessionApi = (sessionId: string): Promise<boolean> =>
  http.delete(`/online/sessions/${encodeURIComponent(sessionId)}`)

export const kickoutUserSessionsApi = (userId: number): Promise<number> =>
  http.delete(`/online/users/${userId}/sessions`)
