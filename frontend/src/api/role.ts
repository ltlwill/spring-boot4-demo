import { http } from '@/utils/request'
import { downloadExcel, uploadExcel } from './excel'
import type { ExcelImportResult } from './excel'
import type { PageQuery, PageResult } from './user'

export interface SysRole {
  id: number
  roleName: string
  roleNameEn?: string | null
  roleCode: string
  status: 0 | 1
  sortOrder: number
  remark?: string
  version: number
  createTime?: string
  updateTime?: string
}

export type RoleDraft = Pick<SysRole, 'roleName' | 'roleCode' | 'status' | 'sortOrder' | 'remark'> & {
  roleNameEn: string
}
export type RoleUpdate = RoleDraft & Pick<SysRole, 'id' | 'version'>
export interface RolePageQuery extends PageQuery {
  roleName?: string
  roleCode?: string
  status?: 0 | 1
}
export interface RoleMenus { menuIds: number[]; version: number }
export interface UserRoles { roleIds: number[]; version: number }

export const pageRolesApi = (params: RolePageQuery): Promise<PageResult<SysRole>> =>
  http.get('/roles/page', { ...params })
export const createRoleApi = (data: RoleDraft): Promise<boolean> => http.post('/roles', data)
export const updateRoleApi = (data: RoleUpdate): Promise<boolean> => http.put('/roles', data)
export const deleteRoleApi = (id: number): Promise<boolean> => http.delete(`/roles/${id}`)
export const roleOptionsApi = (): Promise<SysRole[]> => http.get('/roles/options')
export const getRoleMenusApi = (id: number): Promise<RoleMenus> => http.get(`/roles/${id}/menus`)
export const saveRoleMenusApi = (id: number, data: RoleMenus): Promise<boolean> =>
  http.put(`/roles/${id}/menus`, data)
export const getUserRolesApi = (id: number): Promise<UserRoles> => http.get(`/users/${id}/roles`)
export const saveUserRolesApi = (id: number, data: UserRoles): Promise<boolean> => http.put(`/users/${id}/roles`, data)

export type RoleExportQuery = Omit<RolePageQuery, 'current' | 'size'>

export const exportRolesApi = (params: RoleExportQuery = {}): Promise<Blob> =>
  downloadExcel('/roles/export', { ...params })

export const roleImportTemplateApi = (): Promise<Blob> =>
  downloadExcel('/roles/import-template')

export const importRolesApi = (file: File): Promise<ExcelImportResult> =>
  uploadExcel('/roles/import', file)
