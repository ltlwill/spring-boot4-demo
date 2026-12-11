export type FileKind =
  | 'image'
  | 'video'
  | 'audio'
  | 'archive'
  | 'doc'
  | 'sheet'
  | 'slide'
  | 'pdf'
  | 'text'
  | 'other'

const KIND_BY_EXT: Record<string, FileKind> = {
  jpg: 'image',
  jpeg: 'image',
  png: 'image',
  gif: 'image',
  webp: 'image',
  bmp: 'image',
  svg: 'image',
  mp4: 'video',
  webm: 'video',
  mov: 'video',
  m4v: 'video',
  mp3: 'audio',
  wav: 'audio',
  ogg: 'audio',
  flac: 'audio',
  m4a: 'audio',
  aac: 'audio',
  zip: 'archive',
  rar: 'archive',
  '7z': 'archive',
  tar: 'archive',
  gz: 'archive',
  doc: 'doc',
  docx: 'doc',
  xls: 'sheet',
  xlsx: 'sheet',
  csv: 'sheet',
  ppt: 'slide',
  pptx: 'slide',
  pdf: 'pdf',
  txt: 'text',
  md: 'text',
  log: 'text',
  json: 'text',
  xml: 'text',
  html: 'text',
  htm: 'text',
  js: 'text',
  css: 'text',
  java: 'text',
  cmd: 'text',
  bat: 'text',
  yml: 'text',
  yaml: 'text',
  sh: 'text',
}

export type PreviewMode =
  | 'image'
  | 'video'
  | 'audio'
  | 'pdf'
  | 'text'
  | 'markdown'
  | 'docx'
  | 'xlsx'
  | 'pptx'
  | 'none'

const PREVIEW_MODE_BY_EXT: Record<string, PreviewMode> = {
  jpg: 'image',
  jpeg: 'image',
  png: 'image',
  gif: 'image',
  webp: 'image',
  bmp: 'image',
  svg: 'image',
  mp4: 'video',
  webm: 'video',
  mov: 'video',
  m4v: 'video',
  mp3: 'audio',
  wav: 'audio',
  ogg: 'audio',
  flac: 'audio',
  m4a: 'audio',
  aac: 'audio',
  pdf: 'pdf',
  txt: 'text',
  log: 'text',
  json: 'text',
  xml: 'text',
  html: 'text',
  htm: 'text',
  js: 'text',
  css: 'text',
  java: 'text',
  cmd: 'text',
  bat: 'text',
  yml: 'text',
  yaml: 'text',
  sh: 'text',
  csv: 'text',
  md: 'markdown',
  docx: 'docx',
  xlsx: 'xlsx',
  pptx: 'pptx',
}

/** 单文件文本预览上限，超过时引导下载查看。 */
export const TEXT_PREVIEW_MAX_BYTES = 2 * 1024 * 1024

/** 与后端保持一致：仅取最后一段文件名与最后一个点之后的内容，统一小写。 */
export function fileExtOf(name?: string | null): string {
  if (!name) return ''
  const normalized = name.replace(/\\/g, '/')
  const base = normalized.slice(normalized.lastIndexOf('/') + 1)
  const dot = base.lastIndexOf('.')
  if (dot < 0 || dot === base.length - 1) return ''
  return base.slice(dot + 1).toLowerCase()
}

export function fileKindOf(ext?: string | null): FileKind {
  const normalized = (ext ?? '').trim().toLowerCase()
  return KIND_BY_EXT[normalized] ?? 'other'
}

/** 决定预览弹窗内的渲染方式；旧版 Office（doc/xls/ppt）不支持在线预览。 */
export function previewModeOf(ext?: string | null): PreviewMode {
  const normalized = (ext ?? '').trim().toLowerCase()
  return PREVIEW_MODE_BY_EXT[normalized] ?? 'none'
}

export function isPreviewable(ext?: string | null): boolean {
  return previewModeOf(ext) !== 'none'
}

/**
 * 前端上传前按服务端白名单校验扩展名。
 *
 * <p>白名单为空时不做前端拦截，仍以服务端校验为准。</p>
 */
export function isUploadExtAllowed(ext: string | null | undefined, allowedExts?: string[] | null): boolean {
  const normalized = (ext ?? '').trim().toLowerCase()
  const allowed = (allowedExts ?? [])
    .map((item) => item.trim().toLowerCase())
    .filter(Boolean)
  if (allowed.length === 0) return true
  return allowed.includes(normalized)
}

export function formatFileSize(bytes?: number | null): string {
  if (bytes == null || !Number.isFinite(bytes) || bytes < 0) return '-'
  if (bytes < 1024) return `${Math.round(bytes)} B`
  const units = ['KB', 'MB', 'GB', 'TB']
  let value = bytes / 1024
  let unit = 0
  while (value >= 1024 && unit < units.length - 1) {
    value /= 1024
    unit += 1
  }
  const rounded = value >= 100 ? Math.round(value).toString() : value.toFixed(1).replace(/\.0$/, '')
  return `${rounded} ${units[unit]}`
}

export interface FileNameParts {
  base: string
  ext: string
}

/** 拆出可编辑的主名与固定的扩展名，扩展名优先取后端记录值。 */
export function splitFileName(name?: string | null, ext?: string | null): FileNameParts {
  const normalized = (name ?? '').replace(/\\/g, '/')
  const leaf = normalized.slice(normalized.lastIndexOf('/') + 1).trim()
  const suffixExt = (ext ?? fileExtOf(leaf)).trim().toLowerCase()
  const actualExt = fileExtOf(leaf)
  if (actualExt) {
    const suffix = `.${actualExt}`
    if (leaf.toLowerCase().endsWith(suffix)) {
      return { base: leaf.slice(0, leaf.length - suffix.length), ext: suffixExt || actualExt }
    }
  }
  return { base: leaf, ext: suffixExt }
}

export function composeFileName(base: string, ext?: string | null): string {
  const trimmed = base.trim()
  const suffix = (ext ?? '').trim().toLowerCase()
  return suffix ? `${trimmed}.${suffix}` : trimmed
}

export type FileNameProblem = 'blank' | 'invalid' | 'tooLong'

export function fileNameProblem(base: string, ext?: string | null): FileNameProblem | null {
  const trimmed = base.trim()
  if (!trimmed) return 'blank'
  if (/[\\/]/.test(trimmed) || /[\u0000-\u001f]/.test(trimmed)) return 'invalid'
  if (composeFileName(trimmed, ext).length > 255) return 'tooLong'
  return null
}
