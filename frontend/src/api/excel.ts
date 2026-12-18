import service from '@/utils/request'

export const MAX_EXCEL_IMPORT_BYTES = 5 * 1024 * 1024

export interface ExcelImportRowError {
  rowNumber: number
  reason: string
}

export interface ExcelImportResult {
  total: number
  successCount: number
  failureCount: number
  errors: ExcelImportRowError[]
}

export async function downloadExcel(url: string, params?: Record<string, unknown>): Promise<Blob> {
  return await service.get(url, { params, responseType: 'blob', silentError: true }) as unknown as Blob
}

export async function uploadExcel(url: string, file: File): Promise<ExcelImportResult> {
  const form = new FormData()
  form.append('file', file)
  return await service.post(url, form, { silentError: true }) as unknown as ExcelImportResult
}
