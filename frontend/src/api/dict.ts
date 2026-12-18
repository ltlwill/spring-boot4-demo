import { http } from '@/utils/request'
import { downloadExcel, uploadExcel } from './excel'
import type { ExcelImportResult } from './excel'
import type { PageQuery, PageResult } from './user'

export type DictStatus = 0 | 1
export type DictTagType = 'default' | 'success' | 'warning' | 'error' | 'info'

export interface SysDictType {
  id: number
  dictCode: string
  dictName: string
  dictNameEn?: string | null
  status: DictStatus
  sortOrder: number
  remark?: string | null
  createTime?: string
  updateTime?: string
}

export interface DictTypeDraft {
  dictCode: string
  dictName: string
  dictNameEn?: string
  status: DictStatus
  sortOrder: number
  remark?: string
}

export type DictTypeUpdate = DictTypeDraft & { id: number }

export interface SysDictItem {
  id: number
  dictId: number
  itemValue: string
  itemLabel: string
  itemLabelEn?: string | null
  tagType?: DictTagType | null
  status: DictStatus
  sortOrder: number
  createTime?: string
  updateTime?: string
}

export interface DictItemDraft {
  itemValue: string
  itemLabel: string
  itemLabelEn?: string
  tagType?: DictTagType | '' | null
  status: DictStatus
  sortOrder: number
}

export type DictItemUpdate = DictItemDraft & { id: number }

export interface DictOption {
  label: string
  labelEn?: string | null
  value: string
  tagType?: string | null
}

export interface DictPageQuery extends PageQuery {
  dictName?: string
  dictCode?: string
  status?: DictStatus
}

export const pageDictsApi = (params: DictPageQuery): Promise<PageResult<SysDictType>> =>
  http.get('/dicts/page', { ...params })

export const loadDictOptionsApi = (codes: string[]): Promise<Record<string, DictOption[]>> =>
  http.get('/dicts/options', { codes: codes.join(',') })

export const listDictItemsApi = (id: number): Promise<SysDictItem[]> =>
  http.get(`/dicts/${id}/items`)

export const createDictTypeApi = (data: DictTypeDraft): Promise<boolean> =>
  http.post('/dicts', data)

export const updateDictTypeApi = (data: DictTypeUpdate): Promise<boolean> =>
  http.put('/dicts', data)

export const deleteDictTypeApi = (id: number): Promise<boolean> =>
  http.delete(`/dicts/${id}`)

export const createDictItemApi = (id: number, data: DictItemDraft): Promise<boolean> =>
  http.post(`/dicts/${id}/items`, data)

export const updateDictItemApi = (id: number, data: DictItemUpdate): Promise<boolean> =>
  http.put(`/dicts/${id}/items`, data)

export const deleteDictItemApi = (id: number, itemId: number): Promise<boolean> =>
  http.delete(`/dicts/${id}/items/${itemId}`)

export type DictExportQuery = Omit<DictPageQuery, 'current' | 'size'>

export const exportDictsApi = (params: DictExportQuery = {}): Promise<Blob> =>
  downloadExcel('/dicts/export', { ...params })

export const dictImportTemplateApi = (): Promise<Blob> =>
  downloadExcel('/dicts/import-template')

export const importDictsApi = (file: File): Promise<ExcelImportResult> =>
  uploadExcel('/dicts/import', file)
