import { http } from '@/utils/request'

export interface SysDept {
  id: number
  parentId: number
  deptCode: string
  deptName: string
  deptNameEn?: string | null
  ancestors?: string | null
  sortOrder: number
  status: 0 | 1
  remark?: string | null
  version?: number
  children?: SysDept[]
  createTime?: string
  updateTime?: string
}

export interface DeptDraft {
  parentId: number
  deptCode: string
  deptName: string
  deptNameEn: string
  sortOrder: number
  status: 0 | 1
  remark: string
}

export type DeptUpdate = DeptDraft & { id: number; version?: number }

export interface DeptEditorTarget {
  dept: SysDept | null
  parentId: number
}

export const deptTreeApi = (): Promise<SysDept[]> => http.get('/depts/tree')
export const deptOptionsApi = (): Promise<SysDept[]> => http.get('/depts/options')
export const createDeptApi = (data: DeptDraft): Promise<boolean> => http.post('/depts', data)
export const updateDeptApi = (data: DeptUpdate): Promise<boolean> => http.put('/depts', data)
export const deleteDeptApi = (id: number): Promise<boolean> => http.delete(`/depts/${id}`)
