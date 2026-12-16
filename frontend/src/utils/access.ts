import { watch } from 'vue'
import type { SysMenu } from '../api/menu.ts'
import { flattenMenus, hasMenuRoute } from './menu-management.ts'

interface AccessStore {
  infoLoaded: boolean
  fetchInfo(): Promise<void>
  hasPermission(permission: string): boolean
}

export interface AccessRedirectInput {
  path: string
  name?: unknown
  meta?: { permission?: string }
  menus: SysMenu[]
  hasPermission(permission: string): boolean
  lastAllowedPath?: string
}

function accessibleMenuPath(menus: SysMenu[], hasPermission: (permission: string) => boolean): string | null {
  for (const menu of flattenMenus(menus)) {
    if (!menu.routePath || (menu.permission && !hasPermission(menu.permission))) continue
    if (menu.menuType === 2) return `/${menu.routePath}`
    if (menu.menuType === 4) return `/ext/${menu.id}`
  }
  return null
}

/** 刷新鉴权后把失效的当前地址或空权限页落到仍可访问的第一个菜单 */
export function resolveAccessRedirect(input: AccessRedirectInput): string | null {
  const { path, name, meta, menus, hasPermission, lastAllowedPath } = input
  const landing = accessibleMenuPath(menus, hasPermission)
  const fallback = landing ?? '/no-access'
  const different = (target: string | null): string | null => target && target !== path ? target : null

  if (path === '/no-access') {
    return landing ? different(landing) : null
  }
  if (name === 'Dashboard' && !hasMenuRoute(menus, 'dashboard')) {
    return different(fallback)
  }
  if (meta?.permission && !hasPermission(meta.permission)) {
    return different(landing) ?? (path === '/403' ? null : '/403')
  }
  if (name === 'NotFound' && Boolean(lastAllowedPath) && lastAllowedPath === path) {
    return different(fallback)
  }
  return null
}

// Navigation and mutations force a refresh. Empty grants are still a loaded result.
export async function refreshAccess(store: AccessStore, permission?: string | string[], force = true): Promise<boolean> {
  if (force || !store.infoLoaded) await store.fetchInfo()
  const required = Array.isArray(permission) ? permission : permission ? [permission] : []
  return required.every(item => store.hasPermission(item))
}

export function isMenuVisible(meta: { hidden?: boolean; permission?: string } | undefined, hasPermission: (permission: string) => boolean): boolean {
  return meta?.hidden !== true && (!meta?.permission || hasPermission(meta.permission))
}

export function bindPermissionVisibility(
  el: HTMLElement,
  required: () => string | string[],
  hasPermission: (permission: string) => boolean,
): () => void {
  const display = el.style.display
  return watch(() => {
    const value = required()
    const list = Array.isArray(value) ? value : value ? [value] : []
    return list.every(hasPermission)
  }, allowed => {
    el.style.display = allowed ? display : 'none'
  }, { immediate: true, flush: 'sync' })
}
