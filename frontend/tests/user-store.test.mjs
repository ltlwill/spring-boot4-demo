import assert from 'node:assert/strict'
import { test } from 'node:test'
import { registerHooks } from 'node:module'
import { createPinia, setActivePinia } from 'pinia'

const authMock = `
export const getUserInfoApi = () => globalThis.authError
  ? Promise.reject(globalThis.authError)
  : Promise.resolve(globalThis.authPayload)
export const loginApi = (params, config) => {
  globalThis.loginCalls.push({ params, config })
  return Promise.resolve({ tokenName: 'satoken', tokenValue: 'renewed-token', loginId: 1 })
}
export const logoutApi = () => Promise.resolve()
`
const tokenMock = `
export const getTokenValue = () => ''
export const setToken = (...args) => { globalThis.setTokenCalls.push(args) }
export const clearToken = () => {}
`
const dictApiMock = `
export const loadDictOptionsApi = () => Promise.resolve({})
`

registerHooks({
  resolve(specifier, context, nextResolve) {
    if (specifier === '@/api/auth') {
      return { url: `data:text/javascript,${encodeURIComponent(authMock)}`, shortCircuit: true }
    }
    if (specifier === '@/utils/auth') {
      return { url: `data:text/javascript,${encodeURIComponent(tokenMock)}`, shortCircuit: true }
    }
    if (specifier === '@/api/dict') {
      return { url: `data:text/javascript,${encodeURIComponent(dictApiMock)}`, shortCircuit: true }
    }
    if (specifier.startsWith('@/')) return nextResolve(new URL(`../src/${specifier.slice(2)}.ts`, import.meta.url).href, context)
    return nextResolve(specifier, context)
  },
})

globalThis.authPayload = {}
globalThis.authError = null
globalThis.loginCalls = []
globalThis.setTokenCalls = []

const { useUserStore } = await import('../src/stores/user.ts')
const { AuthRecoveryCancelledError } = await import('../src/utils/auth-recovery.ts')

function payload(menuName = '系统管理') {
  return {
    loginId: 1,
    username: 'admin',
    nickname: '超管',
    roles: ['admin'],
    permissions: ['menu:view'],
    menus: [
      { id: 2, menuName, menuType: 1, children: [{ id: 8, menuName: '用户管理', menuType: 2, routePath: 'system/user' }] },
    ],
  }
}

function newStore() {
  setActivePinia(createPinia())
  return useUserStore()
}

test('identical menu payload keeps the same menus reference', async () => {
  const store = newStore()
  globalThis.authPayload = payload()
  await store.fetchInfo()
  const first = store.menus
  globalThis.authPayload = payload()
  await store.fetchInfo()
  assert.equal(store.menus, first, 'identical payload must not replace menus')

  globalThis.authPayload = payload('系统设置')
  await store.fetchInfo()
  assert.notEqual(store.menus, first, 'changed payload replaces menus')
  assert.equal(store.menus[0].menuName, '系统设置')
})

test('relogin refreshes the token without clearing cached menus or dictionaries', async () => {
  const store = newStore()
  globalThis.authPayload = payload()
  await store.fetchInfo()
  const menus = store.menus
  globalThis.loginCalls.length = 0
  globalThis.setTokenCalls.length = 0
  await store.relogin({ username: 'admin', password: 'secret', rememberMe: true })
  assert.equal(globalThis.loginCalls.length, 1)
  assert.deepEqual(globalThis.loginCalls[0], {
    params: { username: 'admin', password: 'secret', rememberMe: true },
    config: { silentError: true, skipAuthRecovery: true },
  })
  assert.deepEqual(globalThis.setTokenCalls, [['satoken', 'renewed-token', true]])
  assert.equal(store.tokenValue, 'renewed-token')
  assert.equal(store.loginId, 1)
  assert.equal(store.menus, menus)
  assert.equal(store.infoLoaded, true)
  assert.equal(store.username, 'admin')
})

test('cancelling re-login preserves cached authorization on the current page', async () => {
  const store = newStore()
  globalThis.authPayload = payload()
  await store.fetchInfo()
  const menus = store.menus
  globalThis.authError = new AuthRecoveryCancelledError('expired')
  try {
    await assert.rejects(store.fetchInfo(), /expired/)
    assert.equal(store.infoLoaded, true)
    assert.equal(store.menus, menus)
    assert.deepEqual(store.permissions, ['menu:view'])
    assert.equal(store.username, 'admin')
  } finally {
    globalThis.authError = null
  }
})
