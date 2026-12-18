import service, { http } from '@/utils/request'
import type { PageQuery, PageResult } from './user'
import type { AuditLogStatus } from './operLog'

export type LoginEventType = 1 | 2
export type LoginAuthType = 1 | 2 | 3

export interface SysLoginLog {
  id: number
  userId?: number | null
  username?: string | null
  eventType?: LoginEventType | null
  authType?: LoginAuthType | null
  status?: AuditLogStatus | null
  message?: string | null
  clientIp?: string | null
  userAgent?: string | null
  loginTime?: string | null
}

export interface LoginLogPageQuery extends PageQuery {
  username?: string
  eventType?: number
  authType?: number
  status?: number
  startTime?: string
  endTime?: string
}

export type LoginLogFilterQuery = Omit<LoginLogPageQuery, 'current' | 'size'>

export const pageLoginLogsApi = (params: LoginLogPageQuery): Promise<PageResult<SysLoginLog>> =>
  http.get('/login-logs/page', { ...params })

export const getLoginLogApi = (id: number): Promise<SysLoginLog> =>
  http.get(`/login-logs/${id}`)

export const deleteLoginLogApi = (id: number): Promise<boolean> =>
  http.delete(`/login-logs/${id}`)

export const cleanLoginLogsApi = (params: LoginLogFilterQuery = {}): Promise<number> =>
  http.delete('/login-logs/clean', { ...params })

export async function exportLoginLogsApi(params: LoginLogFilterQuery = {}): Promise<Blob> {
  return await service.get('/login-logs/export', {
    params,
    responseType: 'blob',
    silentError: true,
  }) as unknown as Blob
}
