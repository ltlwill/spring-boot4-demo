import { http } from '@/utils/request'

export type MenuType = 1 | 2 | 3 | 4

export interface SysMenu {
  id: number
  parentId: number
  menuName: string
  menuNameEn?: string | null
  i18nKey?: string | null
  menuType: MenuType
  routePath?: string | null
  permission?: string | null
  icon?: string | null
  sortOrder: number
  visible: 0 | 1
  status: 0 | 1
  builtin: 0 | 1
  isPublic: 0 | 1
  children?: SysMenu[]
  createTime?: string
  updateTime?: string
}

export interface MenuDraft {
  parentId: number
  menuName: string
  menuNameEn: string
  i18nKey: string
  menuType: MenuType | null
  routePath: string
  permission: string
  icon: string
  sortOrder: number
  visible: 0 | 1
  status: 0 | 1
  isPublic: 0 | 1
}

export type MenuPayload = MenuDraft & { id?: number }

export type MenuUpdate = MenuDraft & { id: number }

export interface MenuEditorTarget {
  menu: SysMenu | null
  parentId: number
}

export const menuTreeApi = (): Promise<SysMenu[]> => http.get('/menus/tree')
export const menuGrantTreeApi = (): Promise<SysMenu[]> => http.get('/menus/grant-tree')
export const createMenuApi = (data: MenuDraft): Promise<boolean> => http.post('/menus', data)
export const updateMenuApi = (data: MenuUpdate): Promise<boolean> => http.put('/menus', data)
export const deleteMenuApi = (id: number): Promise<boolean> => http.delete(`/menus/${id}`)
