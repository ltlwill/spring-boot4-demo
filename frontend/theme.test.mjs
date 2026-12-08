import assert from 'node:assert/strict'
import { afterEach, test } from 'node:test'

const values = new Map()
globalThis.localStorage = {
  getItem: (key) => values.get(key) ?? null,
  setItem: (key, value) => values.set(key, String(value)),
}

const { resolveInitialSidebarStyle, resolveInitialTabMode } = await import('./src/theme/index.ts')

afterEach(() => values.clear())

test('a first visit defaults to the light sidebar and multi tabs', () => {
  assert.equal(resolveInitialSidebarStyle(), 'light')
  assert.equal(resolveInitialTabMode(), 'multi')
})

test('saved choices still override the defaults', () => {
  values.set('app-sidebar-style', 'dark')
  values.set('app-tab-mode', 'single')
  assert.equal(resolveInitialSidebarStyle(), 'dark')
  assert.equal(resolveInitialTabMode(), 'single')
})
