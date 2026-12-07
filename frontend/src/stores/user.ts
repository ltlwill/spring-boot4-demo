import { ref } from 'vue'
import { defineStore } from 'pinia'
import { getUserInfoApi, loginApi, logoutApi } from '@/api/auth'
import type { LoginParams, LoginResult } from '@/api/auth'
import { clearToken, getTokenValue, setToken } from '@/utils/auth'

export const useUserStore = defineStore('user', () => {
  const tokenValue = ref(getTokenValue())
  const loginId = ref<string | number | null>(null)
  const roles = ref<string[]>([])
  const permissions = ref<string[]>([])

  function applyLogin(res: LoginResult): void {
    setToken(res.tokenName, res.tokenValue)
    tokenValue.value = res.tokenValue
    loginId.value = res.loginId
  }

  async function login(params: LoginParams): Promise<void> {
    const res = await loginApi(params)
    applyLogin(res)
  }

  async function fetchInfo(): Promise<void> {
    const res = await getUserInfoApi()
    loginId.value = res.loginId
    roles.value = res.roles ?? []
    permissions.value = res.permissions ?? []
  }

  async function logout(): Promise<void> {
    try {
      await logoutApi()
    } finally {
      reset()
    }
  }

  function reset(): void {
    clearToken()
    tokenValue.value = ''
    loginId.value = null
    roles.value = []
    permissions.value = []
  }

  function hasPermission(permission: string): boolean {
    return permissions.value.includes(permission)
  }

  return {
    tokenValue,
    loginId,
    roles,
    permissions,
    applyLogin,
    login,
    fetchInfo,
    logout,
    reset,
    hasPermission,
  }
})
