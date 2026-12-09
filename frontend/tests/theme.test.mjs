import assert from 'node:assert/strict'
import { afterEach, test } from 'node:test'

const values = new Map()
globalThis.localStorage = {
  getItem: (key) => values.get(key) ?? null,
  setItem: (key, value) => values.set(key, String(value)),
}

const {
  resolveInitialAccentColor,
  resolveInitialHeaderStyle,
  resolveInitialInputBorder,
  resolveInitialSidebarStyle,
  resolveInitialTabMode,
} = await import('../src/theme/index.ts')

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

test('the brand colour sidebar is a registered choice', () => {
  values.set('app-sidebar-style', 'primary')
  assert.equal(resolveInitialSidebarStyle(), 'primary')
})

test('the accent colour defaults to the brand pink and accepts hex overrides', () => {
  assert.equal(resolveInitialAccentColor(), '#f43098')
  values.set('app-accent-color', '#3b82f6')
  assert.equal(resolveInitialAccentColor(), '#3b82f6')
})

test('an invalid saved accent colour falls back to the default', () => {
  for (const invalid of ['blue', '#gggggg', 'f43098', '#12345']) {
    values.set('app-accent-color', invalid)
    assert.equal(resolveInitialAccentColor(), '#f43098', invalid)
  }
})

test('the top bar defaults to following the theme', () => {
  assert.equal(resolveInitialHeaderStyle(), 'auto')
  values.set('app-header-style', 'dark')
  assert.equal(resolveInitialHeaderStyle(), 'dark')
  values.set('app-header-style', 'sidebar')
  assert.equal(resolveInitialHeaderStyle(), 'sidebar')
  values.set('app-header-style', 'unknown')
  assert.equal(resolveInitialHeaderStyle(), 'auto')
})

test('input borders default to neutral and accept the accent mode', () => {
  assert.equal(resolveInitialInputBorder(), 'default')
  values.set('app-input-border', 'accent')
  assert.equal(resolveInitialInputBorder(), 'accent')
  values.set('app-input-border', 'pink')
  assert.equal(resolveInitialInputBorder(), 'default')
})
