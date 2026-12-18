import service, { http } from '@/utils/request'
import type { PageQuery, PageResult } from './user'

export type OperLogType = 1 | 2 | 3 | 4 | 5 | 6 | 7
export type AuditLogStatus = 0 | 1

export interface SysOperLog {
  id: number
  userId?: number | null
  username?: string | null
  module?: string | null
  action?: string | null
  operType?: OperLogType | null
  method?: string | null
  requestMethod?: string | null
  requestUrl?: string | null
  requestParams?: string | null
  status?: AuditLogStatus | null
  responseMessage?: string | null
  errorMessage?: string | null
  clientIp?: string | null
  userAgent?: string | null
  durationMs?: number | null
  operTime?: string | null
}

export interface OperLogPageQuery extends PageQuery {
  username?: string
  module?: string
  operType?: number
  status?: number
  startTime?: string
  endTime?: string
}

export type OperLogFilterQuery = Omit<OperLogPageQuery, 'current' | 'size'>

export const pageOperLogsApi = (params: OperLogPageQuery): Promise<PageResult<SysOperLog>> =>
  http.get('/oper-logs/page', { ...params })

export const getOperLogApi = (id: number): Promise<SysOperLog> =>
  http.get(`/oper-logs/${id}`)

export const deleteOperLogApi = (id: number): Promise<boolean> =>
  http.delete(`/oper-logs/${id}`)

export const cleanOperLogsApi = (params: OperLogFilterQuery = {}): Promise<number> =>
  http.delete('/oper-logs/clean', { ...params })

export async function exportOperLogsApi(params: OperLogFilterQuery = {}): Promise<Blob> {
  return await service.get('/oper-logs/export', {
    params,
    responseType: 'blob',
    silentError: true,
  }) as unknown as Blob
}
