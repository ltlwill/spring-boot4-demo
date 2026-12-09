import { http } from '@/utils/request'

export interface SysUser {
  id?: number
  username: string
  nickname?: string
  phone?: string
  gender?: number
  email?: string
  remark?: string
  password?: string
  status?: number
  version?: number
  createTime?: string
  updateTime?: string
}

export interface PageQuery {
  current: number
  size: number
}

export interface UserPageQuery extends PageQuery {
  username?: string
  nickname?: string
  phone?: string
  status?: number
}

export interface PageResult<T> {
  records: T[]
  total: number
  size: number
  current: number
  pages: number
}

export function pageUsersApi(params: UserPageQuery): Promise<PageResult<SysUser>> {
  return http.get<PageResult<SysUser>>('/users/page', { ...params })
}

export function getUserApi(id: number): Promise<SysUser> {
  return http.get<SysUser>(`/users/${id}`)
}

export function createUserApi(data: SysUser): Promise<boolean> {
  return http.post<boolean>('/users', data)
}

export function updateUserApi(data: SysUser): Promise<boolean> {
  return http.put<boolean>('/users', data)
}

export function deleteUserApi(id: number): Promise<boolean> {
  return http.delete<boolean>(`/users/${id}`)
}

export function resetUserPasswordApi(id: number, password: string): Promise<boolean> {
  return http.put<boolean>(`/users/${id}/password`, { password })
}
