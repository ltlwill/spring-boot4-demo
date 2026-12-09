import assert from 'node:assert/strict'
import { test } from 'node:test'
import { registerHooks } from 'node:module'
import { createPinia, setActivePinia } from 'pinia'
import { effectScope, ref, shallowRef } from 'vue'
const access = await import('../src/utils/access.ts')

// Replace external network/navigation boundaries; keep authorization and lifecycle real.
registerHooks({
  resolve(specifier, context, nextResolve) {
    if (specifier === 'vue-router') return {
      url: `data:text/javascript,${encodeURIComponent('export const useRouter = () => globalThis.accessRouter;')}`,
      shortCircuit: true,
    }
    if (specifier === '@/api/auth') return {
      url: `data:text/javascript,${encodeURIComponent('export const getUserInfoApi = () => globalThis.readUserInfo(); export const loginApi = async () => ({}); export const logoutApi = async () => {};')}`,
      shortCircuit: true,
    }
    if (specifier.startsWith('@/')) return nextResolve(new URL(`../src/${specifier.slice(2)}.ts`, import.meta.url).href, context)
    return nextResolve(specifier, context)
  },
})
const storage = new Map()
globalThis.localStorage = {
  getItem: key => storage.get(key) ?? null,
  setItem: (key, value) => storage.set(key, String(value)),
  removeItem: key => storage.delete(key),
}
const { useUserStore } = await import('../src/stores/user.ts')
const { setupDirectives } = await import('../src/directives/permission.ts')
function newStore() {
  setActivePinia(createPinia())
  return useUserStore()
}
const info = (permissions = [], roles = []) => ({ loginId: 5, tokenValue: 'test-only', permissions, roles })
const { usePageAccess } = await import('../src/composables/usePageAccess.ts')

function pageAccess(t) {
  newStore()
  const redirects = []
  const currentRoute = shallowRef({ fullPath: '/system/role' })
  globalThis.accessRouter = { currentRoute, replace: async path => { redirects.push(path) } }
  const scope = effectScope()
  t.after(() => scope.stop())
  return { ...scope.run(() => usePageAccess('role:list')), scope, currentRoute, redirects }
}

for (const invalidation of ['cancel', 'dispose', 'route change', 'same-URL navigation']) {
  for (const response of ['granted', 'denied', 'failed']) {
    test(`pending access cannot redirect or permit after ${invalidation} (${response})`, async t => {
      const { ensureAccess, scope, currentRoute, redirects } = pageAccess(t)
      let resolve, reject
      globalThis.readUserInfo = () => new Promise((done, fail) => { resolve = done; reject = fail })
      let current = true
      const pending = ensureAccess('role:grant', true, () => current)
      if (invalidation === 'cancel') current = false
      if (invalidation === 'dispose') scope.stop()
      if (invalidation === 'route change') currentRoute.value = { fullPath: '/system/user' }
      if (invalidation === 'same-URL navigation') currentRoute.value = { fullPath: '/system/role' }
      if (response === 'failed') reject(new Error('offline'))
      else resolve(info(response === 'granted' ? ['role:list', 'role:grant'] : []))
      assert.equal(await pending, false, 'stale access must never permit follow-up work')
      assert.deepEqual(redirects, [], 'stale access must not replace the current page')
    })
  }
}

for (const response of ['granted', 'missing page', 'missing operation', 'failed']) {
  test(`current access retains forced authorization checks (${response})`, async t => {
    const { store, ensureAccess, redirects } = pageAccess(t)
    store.permissions = ['role:list', 'role:grant']
    store.infoLoaded = true
    let calls = 0
    globalThis.readUserInfo = async () => {
      calls++
      if (response === 'failed') throw new Error('offline')
      return info(response === 'granted' ? ['role:list', 'role:grant'] : response === 'missing page' ? ['role:grant'] : ['role:list'])
    }
    assert.equal(await ensureAccess('role:grant'), response === 'granted')
    assert.equal(calls, 1)
    assert.deepEqual(redirects, response === 'granted' ? [] : ['/403'])
  })
}

test('store records loaded empty grants and clears them on a new login', async () => {
  const store = newStore()
  globalThis.readUserInfo = async () => info()
  await store.fetchInfo()
  assert.equal(store.infoLoaded, true)
  store.applyLogin({ tokenName: 'test', tokenValue: 'new-session', loginId: 6 })
  assert.equal(store.infoLoaded, false)
  assert.deepEqual(store.permissions, [])
})

test('concurrent auth refreshes share a request, then the next refresh fetches again', async () => {
  const store = newStore()
  const pending = []
  let calls = 0
  globalThis.readUserInfo = () => { calls++; return new Promise(done => { pending.push(done) }) }
  const a = store.fetchInfo()
  const b = store.fetchInfo()
  pending.forEach(resolve => resolve(info(['role:list'])))
  await Promise.all([a, b])
  assert.equal(calls, 1)
  assert.equal(store.hasPermission('role:list'), true)
  globalThis.readUserInfo = async () => { calls++; return info() }
  await store.fetchInfo()
  assert.equal(calls, 2)
  assert.equal(store.infoLoaded, true)
  assert.equal(store.hasPermission('role:list'), false)
})

test('failed refresh clears stale authorization without discarding the login session', async () => {
  const store = newStore()
  store.applyLogin({ tokenName: 'test', tokenValue: 'active-session', loginId: 5 })
  globalThis.readUserInfo = async () => info(['role:grant'], ['admin'])
  await store.fetchInfo()
  globalThis.readUserInfo = async () => { throw new Error('offline') }
  await assert.rejects(store.fetchInfo(), /offline/)
  assert.equal(store.hasPermission('role:grant'), false)
  assert.deepEqual(store.roles, [])
  assert.equal(store.infoLoaded, false)
  assert.equal(store.tokenValue, 'active-session')
})

test('late auth responses cannot restore grants after logout or replace a new session', async () => {
  const store = newStore()
  let resolve
  globalThis.readUserInfo = () => new Promise(done => { resolve = done })
  const oldRequest = store.fetchInfo()
  const rejected = assert.rejects(oldRequest)
  store.reset()
  store.applyLogin({ tokenName: 'test', tokenValue: 'new-session', loginId: 8 })
  globalThis.readUserInfo = async () => ({ ...info(['user:list']), loginId: 8 })
  await store.fetchInfo()
  resolve(info(['role:grant'], ['admin']))
  await rejected
  assert.equal(store.loginId, 8)
  assert.deepEqual(store.permissions, ['user:list'])
})

test('registered permission directive hides, restores, updates binding, and cleans up', () => {
  const store = newStore()
  let directive
  setupDirectives({ directive: (_name, value) => { directive = value } })
  const el = { style: { display: 'inline-flex' } }
  directive.mounted(el, { value: 'user:add' })
  assert.equal(el.style.display, 'none')
  store.permissions = ['user:add']
  assert.equal(el.style.display, 'inline-flex')
  directive.updated(el, { value: 'role:grant' })
  assert.equal(el.style.display, 'none')
  store.permissions = ['role:grant']
  assert.equal(el.style.display, 'inline-flex')
  directive.beforeUnmount(el)
  store.permissions = []
  assert.equal(el.style.display, 'inline-flex')
})

test('submissions require both page and operation permission', async () => {
  const store = { infoLoaded: true, fetchInfo: async () => {}, hasPermission: p => p === 'role:grant' }
  assert.equal(await access.refreshAccess(store, ['role:list', 'role:grant']), false)
  store.hasPermission = p => ['role:list', 'role:grant'].includes(p)
  assert.equal(await access.refreshAccess(store, ['role:list', 'role:grant']), true)
})

test('navigation and submission refresh permissions before allowing access', async () => {
  assert.equal(typeof access.refreshAccess, 'function')
  let grants = ['role:grant']
  let calls = 0
  const store = { infoLoaded: true, fetchInfo: async () => { calls++; grants = [] }, hasPermission: p => grants.includes(p) }
  assert.equal(await access.refreshAccess(store, 'role:grant'), false)
  assert.equal(calls, 1)
  assert.equal(await access.refreshAccess(store, 'role:grant'), false)
  assert.equal(calls, 2, 'each protected navigation refreshes even an empty grant list')
})

test('loaded empty permissions are valid information, not an uninitialized cache', async () => {
  assert.equal(typeof access.refreshAccess, 'function')
  let calls = 0
  const store = { infoLoaded: true, fetchInfo: async () => { calls++ }, hasPermission: () => false }
  assert.equal(await access.refreshAccess(store, undefined, false), true)
  assert.equal(calls, 0)
  store.infoLoaded = false
  await access.refreshAccess(store, undefined, false)
  assert.equal(calls, 1)
})

test('failed refresh never permits an operation using stale grants', async () => {
  assert.equal(typeof access.refreshAccess, 'function')
  await assert.rejects(access.refreshAccess({ infoLoaded: true, hasPermission: () => true, fetchInfo: async () => { throw new Error('offline') } }, 'role:delete'), /offline/)
})

test('menus hide hidden or unauthorized routes and recover after new grants', () => {
  assert.equal(typeof access.isMenuVisible, 'function')
  let grants = []
  const allowed = p => grants.includes(p)
  assert.equal(access.isMenuVisible({ permission: 'role:list' }, allowed), false)
  assert.equal(access.isMenuVisible({}, allowed), true)
  grants = ['role:list']
  assert.equal(access.isMenuVisible({ permission: 'role:list' }, allowed), true)
  assert.equal(access.isMenuVisible({ hidden: true, permission: 'role:list' }, allowed), false)
})

test('permission visibility can hide, restore, change binding, and stop on unmount', () => {
  assert.equal(typeof access.bindPermissionVisibility, 'function')
  const grants = ref(['user:add'])
  const required = ref('user:add')
  const el = { style: { display: 'inline-flex' } }
  const stop = access.bindPermissionVisibility(el, () => required.value, p => grants.value.includes(p))
  assert.equal(el.style.display, 'inline-flex')
  grants.value = []
  assert.equal(el.style.display, 'none')
  grants.value = ['user:add', 'user:update']
  assert.equal(el.style.display, 'inline-flex')
  required.value = ['user:add', 'user:delete']
  assert.equal(el.style.display, 'none')
  required.value = []
  assert.equal(el.style.display, 'inline-flex')
  stop()
  required.value = 'user:delete'
  assert.equal(el.style.display, 'inline-flex')
})
