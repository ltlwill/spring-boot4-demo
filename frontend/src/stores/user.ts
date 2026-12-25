import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { getUserInfoApi, loginApi, logoutApi } from '@/api/auth'
import type { LoginParams, LoginResult } from '@/api/auth'
import type { SysMenu } from '@/api/menu'
import { clearToken, getTokenValue, setToken } from '@/utils/auth'
import { isAuthRecoveryCancelled } from '@/utils/auth-recovery'
import { useDictStore } from '@/stores/dict'

export const useUserStore = defineStore('user', () => {
  const tokenValue = ref(getTokenValue())
  const loginId = ref<string | number | null>(null)
  const username = ref('')
  const nickname = ref('')
  const gender = ref<number | null>(null)
  const phone = ref('')
  const email = ref('')
  const hasPassword = ref(false)
  const displayName = computed(() => nickname.value.trim() || username.value.trim())
  const roles = ref<string[]>([])
  const permissions = ref<string[]>([])
  const menus = ref<SysMenu[]>([])
  const infoLoaded = ref(false)
  let infoRequest: Promise<void> | undefined
  let sessionVersion = 0

  function invalidateInfo(): void {
    sessionVersion += 1
    infoRequest = undefined
    infoLoaded.value = false
    username.value = ''
    nickname.value = ''
    gender.value = null
    phone.value = ''
    email.value = ''
    hasPassword.value = false
    roles.value = []
    permissions.value = []
    menus.value = []
    useDictStore().reset()
  }

  function applyLogin(res: LoginResult, persistent = true): void {
    invalidateInfo()
    setToken(res.tokenName, res.tokenValue, persistent)
    tokenValue.value = res.tokenValue
    loginId.value = res.loginId
  }

  async function login(params: LoginParams): Promise<void> {
    const res = await loginApi(params)
    applyLogin(res, params.rememberMe)
  }

  /** 会话过期后的轻量重新登录：只刷新令牌，保留已加载的菜单、权限和字典缓存 */
  async function relogin(params: LoginParams): Promise<void> {
    const res = await loginApi(params, { silentError: true, skipAuthRecovery: true })
    setToken(res.tokenName, res.tokenValue, params.rememberMe)
    tokenValue.value = res.tokenValue
    loginId.value = res.loginId
  }

  async function fetchInfo(): Promise<void> {
    if (infoRequest) return infoRequest
    const version = sessionVersion
    infoRequest = (async () => {
      try {
        const res = await getUserInfoApi()
        if (version !== sessionVersion) throw new Error('Session changed')
        loginId.value = res.loginId
        username.value = res.username ?? ''
        nickname.value = res.nickname ?? ''
        gender.value = res.gender ?? null
        phone.value = res.phone ?? ''
        email.value = res.email ?? ''
        hasPassword.value = res.hasPassword ?? false
        roles.value = res.roles ?? []
        permissions.value = res.permissions ?? []
        // 菜单树每次导航都会被 auth/info 重新拉取；内容未变时保留原引用，避免侧边栏整树重建重放入场动画
        const nextMenus = res.menus ?? []
        if (JSON.stringify(nextMenus) !== JSON.stringify(menus.value)) menus.value = nextMenus
        infoLoaded.value = true
      } catch (error) {
        if (version === sessionVersion && !isAuthRecoveryCancelled(error)) {
          infoLoaded.value = false
          roles.value = []
          permissions.value = []
          menus.value = []
        }
        throw error
      } finally {
        if (version === sessionVersion) infoRequest = undefined
      }
    })()
    return infoRequest
  }

  async function logout(): Promise<void> {
    try {
      await logoutApi()
    } finally {
      reset()
    }
  }

  function reset(): void {
    invalidateInfo()
    clearToken()
    tokenValue.value = ''
    loginId.value = null
  }

  function hasPermission(permission: string): boolean {
    return permissions.value.includes(permission)
  }

  return {
    tokenValue,
    loginId,
    username,
    nickname,
    gender,
    phone,
    email,
    hasPassword,
    displayName,
    roles,
    permissions,
    menus,
    infoLoaded,
    applyLogin,
    login,
    relogin,
    fetchInfo,
    logout,
    reset,
    hasPermission,
  }
})
