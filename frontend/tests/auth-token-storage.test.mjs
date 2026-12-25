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
  isTokenPersistent,
  getAutoLoginPreference,
  setAutoLoginPreference,
} = await import('../src/utils/auth.ts')

function reset() {
  local.clear()
  session.clear()
}

test('persists the token in localStorage under the adm namespace for automatic login', () => {
  reset()
  setToken('satoken', 'auto-token', true)
  assert.equal(local.get('adm:token-value'), 'auto-token')
  assert.equal(local.get('adm:token-name'), 'satoken')
  assert.equal(session.has('adm:token-value'), false)
  assert.equal(getTokenValue(), 'auto-token')
  assert.equal(getTokenName(), 'satoken')
  assert.equal(hasToken(), true)
})

test('keeps the token in sessionStorage when automatic login is off', () => {
  reset()
  setToken('satoken', 'session-token', false)
  assert.equal(local.has('adm:token-value'), false)
  assert.equal(session.get('adm:token-value'), 'session-token')
  assert.equal(session.get('adm:token-name'), 'satoken')
  assert.equal(getTokenValue(), 'session-token')
  assert.equal(getTokenName(), 'satoken')
})

test('detects whether the current token storage is persistent', () => {
  reset()
  assert.equal(isTokenPersistent(), false)
  setToken('satoken', 'auto-token', true)
  assert.equal(isTokenPersistent(), true)
  reset()
  setToken('satoken', 'session-token', false)
  assert.equal(isTokenPersistent(), false)
})

test('clears tokens from both storages', () => {
  reset()
  setToken('satoken', 'auto-token', true)
  clearToken()
  assert.equal(local.has('adm:token-value'), false)
  assert.equal(session.has('adm:token-value'), false)
  assert.equal(getTokenValue(), '')
  assert.equal(hasToken(), false)
})

test('ignores legacy unprefixed token keys', () => {
  reset()
  local.set('app_token_name', 'satoken')
  local.set('app_token_value', 'legacy-token')
  assert.equal(getTokenName(), 'satoken')
  assert.equal(getTokenValue(), '')
  assert.equal(hasToken(), false)
})

test('falls back to the default token name when only the value is stored', () => {
  reset()
  session.set('adm:token-value', 'legacy-token')
  assert.equal(getTokenName(), 'satoken')
  assert.equal(getTokenValue(), 'legacy-token')
})

test('defaults the automatic login preference to off', () => {
  reset()
  assert.equal(getAutoLoginPreference(), false)
})

test('keeps the automatic login preference after logout clears tokens', () => {
  reset()
  setAutoLoginPreference(true)
  assert.equal(local.get('adm:auto-login'), '1')
  setToken('satoken', 'auto-token', true)
  clearToken()
  assert.equal(getTokenValue(), '')
  assert.equal(getAutoLoginPreference(), true)
})

test('clears the automatic login preference when unchecked', () => {
  reset()
  setAutoLoginPreference(true)
  setAutoLoginPreference(false)
  assert.equal(local.has('adm:auto-login'), false)
  assert.equal(getAutoLoginPreference(), false)
})
