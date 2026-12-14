import assert from 'node:assert/strict'
import { test } from 'node:test'

const local = new Map()
const session = new Map()

function createStorage(store) {
  return {
    getItem: (key) => (store.has(key) ? store.get(key) : null),
    setItem: (key, value) => store.set(key, String(value)),
    removeItem: (key) => store.delete(key),
  }
}

globalThis.localStorage = createStorage(local)
globalThis.sessionStorage = createStorage(session)

const {
  getTokenName,
  getTokenValue,
  setToken,
  clearToken,
  hasToken,
  clearLegacyCredential,
} = await import('../src/utils/auth.ts')

function reset() {
  local.clear()
  session.clear()
}

test('persists the token in localStorage for automatic login', () => {
  reset()
  setToken('satoken', 'auto-token', true)
  assert.equal(local.get('app_token_value'), 'auto-token')
  assert.equal(session.has('app_token_value'), false)
  assert.equal(getTokenValue(), 'auto-token')
  assert.equal(getTokenName(), 'satoken')
  assert.equal(hasToken(), true)
})

test('keeps the token in sessionStorage when automatic login is off', () => {
  reset()
  setToken('satoken', 'session-token', false)
  assert.equal(local.has('app_token_value'), false)
  assert.equal(session.get('app_token_value'), 'session-token')
  assert.equal(getTokenValue(), 'session-token')
  assert.equal(getTokenName(), 'satoken')
})

test('clears tokens from both storages', () => {
  reset()
  setToken('satoken', 'auto-token', true)
  clearToken()
  assert.equal(local.has('app_token_value'), false)
  assert.equal(session.has('app_token_value'), false)
  assert.equal(getTokenValue(), '')
  assert.equal(hasToken(), false)
})

test('falls back to the default token name when only the value is stored', () => {
  reset()
  session.set('app_token_value', 'legacy-token')
  assert.equal(getTokenName(), 'satoken')
  assert.equal(getTokenValue(), 'legacy-token')
})

test('removes the legacy plaintext password', () => {
  reset()
  local.set('app-remembered-password', 'secret')
  clearLegacyCredential()
  assert.equal(local.has('app-remembered-password'), false)
})
