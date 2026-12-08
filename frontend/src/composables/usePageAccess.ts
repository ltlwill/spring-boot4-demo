import { onScopeDispose } from 'vue'
import { useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { refreshAccess } from '@/utils/access'

/** Revalidate both the current page and the requested operation, including after mutations. */
export function usePageAccess(pagePermission: string) {
  const store = useUserStore()
  const router = useRouter()
  let active = true
  onScopeDispose(() => { active = false })
  async function ensureAccess(permission = pagePermission, force = true, isCurrent: () => boolean = () => true): Promise<boolean> {
    const route = router.currentRoute.value
    let allowed = false
    try {
      allowed = await refreshAccess(store, [pagePermission, permission], force)
    } catch {
      // The request interceptor reports errors; never continue with stale grants.
    }
    if (!active || router.currentRoute.value !== route || !isCurrent()) return false
    if (allowed) return true
    await router.replace('/403')
    return false
  }
  return { store, ensureAccess }
}
