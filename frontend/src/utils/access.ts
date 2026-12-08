import { watch } from 'vue'

interface AccessStore {
  infoLoaded: boolean
  fetchInfo(): Promise<void>
  hasPermission(permission: string): boolean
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
