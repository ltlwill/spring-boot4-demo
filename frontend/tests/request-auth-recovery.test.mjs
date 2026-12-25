import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import { test } from 'node:test'
import { registerHooks, stripTypeScriptTypes } from 'node:module'

const state = {
  token: 'old-token',
  clears: 0,
  toasts: [],
  redirects: [],
  requests: [],
  adapter: async () => {
    throw new Error('adapter not configured')
  },
}
globalThis.__authState = state
globalThis.window = {
  location: {
    pathname: '/system/user',
    assign(url) {
      state.redirects.push(url)
    },
  },
}

const authMock = `
export const getTokenName = () => 'satoken'
export const getTokenValue = () => globalThis.__authState.token
export const hasToken = () => Boolean(globalThis.__authState.token)
export const clearToken = () => {
  globalThis.__authState.token = ''
  globalThis.__authState.clears += 1
}
`
const toastMock = `
export const toast = {
  error: message => globalThis.__authState.toasts.push(['error', message]),
  info: message => globalThis.__authState.toasts.push(['info', message]),
  success: message => globalThis.__authState.toasts.push(['success', message]),
}
`
const i18nMock = `export const t = key => key`
const axiosMock = `
function createHeaders() {
  const map = new Map()
  return {
    set(key, value) { map.set(key, value) },
    get(key) { return map.get(key) },
  }
}
const requestInterceptors = []
const responseInterceptors = []
const service = {
  interceptors: {
    request: { use(fn) { requestInterceptors.push(fn) } },
    response: { use(onFulfilled, onRejected) { responseInterceptors.push([onFulfilled, onRejected]) } },
  },
  async request(config) {
    let current = { method: 'get', ...config, headers: config.headers ?? createHeaders() }
    for (const fn of requestInterceptors) current = fn(current) ?? current
    const snapshot = {
      method: String(current.method).toLowerCase(),
      url: current.url,
      token: current.headers.get('satoken') ?? '',
      authReplay: current.authReplay,
      skipAuthRecovery: current.skipAuthRecovery,
      params: current.params,
    }
    globalThis.__authState.requests.push(snapshot)
    const response = await globalThis.__authState.adapter(current, snapshot)
    let result = response
    for (const [onFulfilled] of responseInterceptors) result = await onFulfilled(result)
    return result
  },
  get(url, config) { return this.request({ ...config, method: 'get', url }) },
  post(url, data, config) { return this.request({ ...config, method: 'post', url, data }) },
  put(url, data, config) { return this.request({ ...config, method: 'put', url, data }) },
  delete(url, config) { return this.request({ ...config, method: 'delete', url }) },
}
export default { create: () => service }
`

registerHooks({
  resolve(specifier, context, nextResolve) {
    if (specifier === 'axios') {
      return { url: `data:text/javascript,${encodeURIComponent(axiosMock)}`, shortCircuit: true }
    }
    if (specifier === 'vue-sonner') {
      return { url: `data:text/javascript,${encodeURIComponent(toastMock)}`, shortCircuit: true }
    }
    if (specifier === '@/utils/auth') {
      return { url: `data:text/javascript,${encodeURIComponent(authMock)}`, shortCircuit: true }
    }
    if (specifier === '@/i18n') {
      return { url: `data:text/javascript,${encodeURIComponent(i18nMock)}`, shortCircuit: true }
    }
    if (specifier === '@/api/types') {
      return { url: 'data:text/javascript,export {}', shortCircuit: true }
    }
    if (specifier.startsWith('@/')) {
      return nextResolve(new URL(`../src/${specifier.slice(2)}.ts`, import.meta.url).href, context)
    }
    return nextResolve(specifier, context)
  },
  load(url, context, nextLoad) {
    if (url.endsWith('/src/utils/request.ts')) {
      const raw = readFileSync(fileURLToPath(url), 'utf8')
        .replace('import.meta.env.VITE_API_BASE_URL', '"/api"')
      return {
        format: 'module',
        source: stripTypeScriptTypes(raw, { mode: 'strip' }),
        shortCircuit: true,
      }
    }
    return nextLoad(url, context)
  },
})

const {
  authRecoveryState,
  cancelAuthRecovery,
  completeAuthRecovery,
  markAppReady,
} = await import('../src/utils/auth-recovery.ts')
const service = (await import('../src/utils/request.ts')).default
const { http } = await import('../src/utils/request.ts')
const { getUserInfoApi, loginApi } = await import('../src/api/auth.ts')

const tick = () => new Promise(resolve => setImmediate(resolve))

function reset(overrides = {}) {
  state.token = 'old-token'
  state.clears = 0
  state.toasts = []
  state.redirects = []
  state.requests = []
  state.adapter = async () => {
    throw new Error('adapter not configured')
  }
  globalThis.window.location.pathname = '/system/user'
  Object.assign(state, overrides)
}

function unauthorizedAdapter(config) {
  return { config, data: { code: 401, message: 'expired' } }
}

function successAdapter(config, data) {
  return { config, data: { code: 200, message: 'ok', data } }
}

test('before the app is ready a 401 falls back to the login page', async () => {
  reset()
  state.adapter = async config => unauthorizedAdapter(config)
  const pending = http.get('/users/page')
  const outcome = pending.then(() => null, error => error)
  await tick()
  assert.equal(authRecoveryState.open, false)
  assert.deepEqual(state.redirects, ['/login'])
  assert.equal(state.token, '')
  assert.equal(state.clears, 1)
  assert.deepEqual(state.toasts, [['error', 'expired']])
  const error = await outcome
  assert.equal(error.message, 'expired')
  assert.equal(error.name, 'SessionRedirectedError')
  assert.equal(state.requests.length, 1)
})

test('a GET query is replayed with the renewed token after re-login', async () => {
  reset()
  markAppReady()
  state.adapter = async (config, snapshot) => snapshot.token === 'new-token'
    ? successAdapter(config, { records: [{ id: 1 }] })
    : unauthorizedAdapter(config)
  const pending = http.get('/users/page', { username: 'ali' })
  await tick()
  assert.equal(authRecoveryState.open, true)
  assert.equal(state.token, 'old-token')
  assert.equal(state.clears, 0)
  assert.deepEqual(state.toasts, [])
  state.token = 'new-token'
  completeAuthRecovery()
  const result = await pending
  assert.deepEqual(result, { records: [{ id: 1 }] })
  assert.equal(authRecoveryState.open, false)
  assert.equal(state.requests.length, 2)
  assert.equal(state.requests[0].token, 'old-token')
  assert.equal(state.requests[1].token, 'new-token')
  assert.deepEqual(state.requests[1], {
    method: 'get',
    url: '/users/page',
    token: 'new-token',
    authReplay: undefined,
    skipAuthRecovery: undefined,
    params: { username: 'ali' },
  })
})

for (const [method, invoke] of [
  ['post', () => http.post('/users', { username: 'new-user' })],
  ['put', () => http.put('/users', { id: 1, nickname: 'edited' })],
  ['delete', () => http.delete('/users/1')],
]) {
  test(`a ${method.toUpperCase()} write request is never replayed after re-login`, async () => {
    reset()
    markAppReady()
    let adapterCalls = 0
    state.adapter = async config => {
      adapterCalls += 1
      return unauthorizedAdapter(config)
    }
    const pending = invoke()
    const outcome = pending.then(() => null, error => error)
    await tick()
    assert.equal(authRecoveryState.open, true)
    state.token = 'new-token'
    completeAuthRecovery()
    const error = await outcome
    assert.ok(error)
    assert.equal(error.message, 'relogin.actionSkipped')
    assert.equal(adapterCalls, 1, 'write request must not be sent twice')
    assert.equal(state.requests.length, 1)
    assert.equal(state.requests[0].method, method)
    assert.equal(state.requests[0].token, 'old-token')
    assert.equal(state.clears, 0)
    assert.deepEqual(state.redirects, [])
    assert.deepEqual(state.toasts, [['info', 'relogin.actionSkipped']])
  })
}

test('the read-only POST /auth/info is explicitly replayable', async () => {
  reset()
  markAppReady()
  state.adapter = async (config, snapshot) => snapshot.token === 'new-token'
    ? successAdapter(config, { loginId: 1, username: 'admin', roles: [], permissions: [], menus: [] })
    : unauthorizedAdapter(config)
  const pending = getUserInfoApi()
  await tick()
  assert.equal(authRecoveryState.open, true)
  state.token = 'new-token'
  completeAuthRecovery()
  const result = await pending
  assert.equal(result.username, 'admin')
  assert.equal(state.requests.length, 2)
  assert.equal(state.requests[0].method, 'post')
  assert.equal(state.requests[0].authReplay, true)
  assert.equal(state.requests[1].token, 'new-token')
})

test('blob query responses containing a 401 JSON payload are replayed', async () => {
  reset()
  markAppReady()
  const unauthorizedBlob = new Blob([JSON.stringify({ code: 401, message: 'expired' })], {
    type: 'application/json',
  })
  const successBlob = new Blob(['excel-bytes'], {
    type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  })
  state.adapter = async (config, snapshot) => ({
    config,
    data: snapshot.token === 'new-token' ? successBlob : unauthorizedBlob,
  })
  const pending = service.get('/users/export', {
    params: { username: 'ali' },
    responseType: 'blob',
    silentError: true,
  })
  await tick()
  assert.equal(authRecoveryState.open, true)
  state.token = 'new-token'
  completeAuthRecovery()
  const result = await pending
  assert.equal(result, successBlob)
  assert.equal(state.requests.length, 2)
})

test('cancelling the prompt keeps the page and rejects the pending query', async () => {
  reset()
  markAppReady()
  state.adapter = async config => unauthorizedAdapter(config)
  const pending = http.get('/users/page')
  const outcome = pending.then(() => null, error => error)
  await tick()
  assert.equal(authRecoveryState.open, true)
  cancelAuthRecovery()
  const error = await outcome
  assert.equal(error.message, 'expired')
  assert.equal(error.name, 'AuthRecoveryCancelledError')
  assert.equal(authRecoveryState.open, false)
  assert.equal(state.token, 'old-token')
  assert.equal(state.clears, 0)
  assert.deepEqual(state.redirects, [])
  assert.equal(state.requests.length, 1)
})

test('a stale-token 401 arriving after another request re-logged in retries only queries', async () => {
  reset()
  markAppReady()
  state.adapter = async (config, snapshot) => {
    if (snapshot.token === 'old-token') {
      state.token = 'new-token'
      return unauthorizedAdapter(config)
    }
    return successAdapter(config, { ok: true })
  }
  const result = await http.get('/users/page', { current: 1, size: 10 })
  assert.deepEqual(result, { ok: true })
  assert.equal(authRecoveryState.open, false)
  assert.equal(state.requests.length, 2)
  assert.equal(state.requests[1].token, 'new-token')

  reset({ token: 'new-token' })
  state.adapter = async (config, snapshot) => {
    if (snapshot.token === 'old-token') {
      state.token = 'new-token'
      return unauthorizedAdapter(config)
    }
    return successAdapter(config, true)
  }
  state.token = 'old-token'
  const error = await http.put('/users', { id: 1 }).then(() => null, err => err)
  assert.equal(error.message, 'relogin.actionSkipped')
  assert.equal(authRecoveryState.open, false)
  assert.equal(state.requests.length, 1)
  assert.deepEqual(state.toasts, [['info', 'relogin.actionSkipped']])
})

test('login failures skip recovery and keep the dialog error inline', async () => {
  reset()
  markAppReady()
  state.adapter = async config => ({
    config,
    data: { code: 500, message: '用户名或密码错误' },
  })
  const error = await loginApi(
    { username: 'admin', password: 'wrong', rememberMe: true },
    { silentError: true, skipAuthRecovery: true },
  ).then(() => null, err => err)
  assert.equal(error.message, '用户名或密码错误')
  assert.equal(authRecoveryState.open, false)
  assert.equal(state.requests.length, 1)
  assert.equal(state.requests[0].skipAuthRecovery, true)
  assert.deepEqual(state.toasts, [])
  assert.equal(state.token, 'old-token')
  assert.deepEqual(state.redirects, [])
})
