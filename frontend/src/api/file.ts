import service, { http } from '@/utils/request'
import { TEXT_PREVIEW_MAX_BYTES } from '@/utils/file'
import type { PageQuery, PageResult } from './user'

export interface SysFile {
  id: number
  originalName: string
  storageKey: string
  contentType?: string | null
  ext?: string | null
  size: number
  bizType?: string | null
  bizId?: string | null
  uploaderId?: number | null
  remark?: string | null
  createTime?: string
  updateTime?: string
}

export interface FilePageQuery extends PageQuery {
  originalName?: string
  ext?: string
  bizType?: string
  bizId?: string
}

export const pageFilesApi = (params: FilePageQuery): Promise<PageResult<SysFile>> =>
  http.get('/files/page', { ...params })

export interface FileUploadConfig {
  maxSize: number
  allowedExts: string[]
}

export const fileConfigApi = (): Promise<FileUploadConfig> =>
  http.get('/files/config')

export interface UploadFileOptions {
  bizType?: string
  bizId?: string
  signal?: AbortSignal
  onProgress?: (percent: number) => void
}

/** 使用 FormData 上传，浏览器自动携带 multipart 边界与 UTF-8 文件名。 */
export const uploadFileApi = (file: File, options: UploadFileOptions = {}): Promise<SysFile> => {
  const form = new FormData()
  form.append('file', file, file.name)
  if (options.bizType) form.append('bizType', options.bizType)
  if (options.bizId) form.append('bizId', options.bizId)
  return service.post('/files/upload', form, {
    timeout: 0,
    signal: options.signal,
    silentError: true,
    onUploadProgress: (event) => {
      if (!event.total) return
      const percent = Math.min(99, Math.round((event.loaded / event.total) * 100))
      options.onProgress?.(percent)
    },
  }) as unknown as Promise<SysFile>
}

/** 读取签名预览链接的文本内容；超过上限时抛错，由调用方引导下载。 */
export async function fetchPreviewText(url: string, maxBytes = TEXT_PREVIEW_MAX_BYTES): Promise<string> {
  const response = await fetch(url)
  if (!response.ok) throw new Error('previewFetchFailed')
  const length = Number(response.headers.get('Content-Length') ?? 0)
  if (length > maxBytes) throw new Error('previewTooLarge')
  const text = await response.text()
  if (text.length > maxBytes) throw new Error('previewTooLarge')
  return text
}

export const renameFileApi = (id: number, originalName: string): Promise<boolean> =>
  http.put(`/files/${id}`, { originalName })

export const deleteFileApi = (id: number): Promise<boolean> =>
  http.delete(`/files/${id}`)

export const batchDeleteFilesApi = (ids: number[]): Promise<number> =>
  http.post('/files/batch-delete', { ids })

export const previewUrlApi = (id: number): Promise<string> =>
  http.get(`/files/${id}/preview-url`)

/**
 * 下载走 Blob。后端鉴权失败仍是 HTTP 200 + JSON，因此需按 Content-Type 识别错误体。
 */
export async function downloadFileApi(file: SysFile): Promise<void> {
  const blob = await service.get(`/files/${file.id}/download`, {
    responseType: 'blob',
  }) as unknown as Blob
  if (blob.type.includes('json')) {
    let message = ''
    try {
      const body = JSON.parse(await blob.text()) as { message?: string }
      message = body.message ?? ''
    } catch {
      // 非 JSON 结构时使用通用提示
    }
    throw new Error(message)
  }
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = file.originalName
  document.body.appendChild(anchor)
  anchor.click()
  anchor.remove()
  URL.revokeObjectURL(url)
}
