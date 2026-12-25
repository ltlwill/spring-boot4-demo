import { onScopeDispose } from 'vue'
import { useRouter } from 'vue-router'
import { toast } from 'vue-sonner'
import { useUserStore } from '@/stores/user'
import { t } from '@/i18n'
import { refreshAccess } from '@/utils/access'
import { getRecoveryVersion, isAuthFlowAbort } from '@/utils/auth-recovery'

type AccessOutcome = 'allowed' | 'denied' | 'aborted' | 'stale'

/** Revalidate both the current page and the requested operation, including after mutations. */
export function usePageAccess(pagePermission: string) {
  const store = useUserStore()
  const router = useRouter()
  let active = true
  onScopeDispose(() => { active = false })
  async function checkAccess(permission: string, force: boolean, isCurrent: () => boolean): Promise<AccessOutcome> {
    const route = router.currentRoute.value
    let allowed = false
    try {
      allowed = await refreshAccess(store, [pagePermission, permission], force)
    } catch (error) {
      // 用户取消重登录或会话回到登录页时静默中止，不按无权限跳转 403
      if (isAuthFlowAbort(error)) return 'aborted'
      // The request interceptor reports errors; never continue with stale grants.
    }
    if (!active || router.currentRoute.value !== route || !isCurrent()) return 'stale'
    return allowed ? 'allowed' : 'denied'
  }
  async function ensureAccess(permission = pagePermission, force = true, isCurrent: () => boolean = () => true): Promise<boolean> {
    const outcome = await checkAccess(permission, force, isCurrent)
    if (outcome === 'allowed') return true
    if (outcome === 'denied') await router.replace('/403')
    return false
  }
  /** 写操作专用：权限检查期间完成过重新登录时要求用户重新提交，不自动继续保存、删除或更新 */
  async function ensureMutationAccess(permission = pagePermission, isCurrent: () => boolean = () => true): Promise<boolean> {
    const version = getRecoveryVersion()
    const outcome = await checkAccess(permission, true, isCurrent)
    if (outcome !== 'allowed') {
      if (outcome === 'denied') await router.replace('/403')
      return false
    }
    if (getRecoveryVersion() !== version) {
      toast.info(t('relogin.actionSkipped'))
      return false
    }
    return true
  }
  return { store, ensureAccess, ensureMutationAccess }
}
