import dayjs from 'dayjs'

export const AUDIT_TIME_FORMAT = 'YYYY-MM-DD HH:mm:ss'
export const AUDIT_PICKER_FORMAT = 'yyyy-MM-dd HH:mm:ss'

export interface OperLogFilterInput {
  username?: string
  module?: string
  operType?: string | number
  status?: string | number
}

export interface LoginLogFilterInput {
  username?: string
  eventType?: string | number
  authType?: string | number
  status?: string | number
}

export interface AuditTimeQuery {
  startTime?: string
  endTime?: string
}

export interface OperLogFilterParams extends AuditTimeQuery {
  username?: string
  module?: string
  operType?: number
  status?: number
}

export interface LoginLogFilterParams extends AuditTimeQuery {
  username?: string
  eventType?: number
  authType?: number
  status?: number
}

export function timeRangeQuery(range: readonly number[] | null | undefined): AuditTimeQuery {
  if (!range || range.length !== 2) return {}
  const [start, end] = range
  if (!Number.isFinite(start) || !Number.isFinite(end)) return {}
  return {
    startTime: dayjs(start).format(AUDIT_TIME_FORMAT),
    endTime: dayjs(end).format(AUDIT_TIME_FORMAT),
  }
}

function optionalNumber(value: string | number | undefined): number | undefined {
  if (value === undefined || value === '') return undefined
  const parsed = typeof value === 'number' ? value : Number(value)
  return Number.isInteger(parsed) && parsed >= 0 ? parsed : undefined
}

function trimmed(value: string | undefined): string | undefined {
  const result = value?.trim()
  return result || undefined
}

function compact<T extends object>(source: T): T {
  return Object.fromEntries(Object.entries(source).filter(([, value]) => value !== undefined)) as T
}

export function buildOperLogQuery(
  filters: OperLogFilterInput,
  range: readonly number[] | null | undefined,
): OperLogFilterParams {
  return compact({
    username: trimmed(filters.username),
    module: trimmed(filters.module),
    operType: optionalNumber(filters.operType),
    status: optionalNumber(filters.status),
    ...timeRangeQuery(range),
  })
}

export function buildLoginLogQuery(
  filters: LoginLogFilterInput,
  range: readonly number[] | null | undefined,
): LoginLogFilterParams {
  return compact({
    username: trimmed(filters.username),
    eventType: optionalNumber(filters.eventType),
    authType: optionalNumber(filters.authType),
    status: optionalNumber(filters.status),
    ...timeRangeQuery(range),
  })
}

/** 导出鉴权失败仍是 HTTP 200 + JSON；返回 null 表示是正常 CSV Blob。 */
export async function readExportError(blob: Blob): Promise<string | null> {
  if (!blob.type.includes('json')) return null
  try {
    const body = JSON.parse(await blob.text()) as { message?: string }
    return typeof body.message === 'string' ? body.message : ''
  } catch {
    return ''
  }
}

export function saveBlob(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = filename
  document.body.appendChild(anchor)
  anchor.click()
  anchor.remove()
  URL.revokeObjectURL(url)
}
