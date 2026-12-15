import assert from 'node:assert/strict'
import { test } from 'node:test'

const storage = new Map()
globalThis.localStorage = {
  getItem: (key) => (storage.has(key) ? storage.get(key) : null),
  setItem: (key, value) => storage.set(key, String(value)),
  removeItem: (key) => storage.delete(key),
}

const { getLastUsername, setLastUsername } = await import('../src/utils/auth.ts')

test('remembers the username without surrounding whitespace', () => {
  setLastUsername('  test3  ')
  assert.equal(getLastUsername(), 'test3')
  assert.equal(storage.get('adm:last-username'), 'test3')
  assert.equal(storage.has('app-last-username'), false)
})

test('ignores a blank username', () => {
  setLastUsername('   ')
  assert.equal(getLastUsername(), 'test3')
})
