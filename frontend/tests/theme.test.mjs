import assert from 'node:assert/strict'
import { afterEach, test } from 'node:test'

const values = new Map()
globalThis.localStorage = {
  getItem: (key) => values.get(key) ?? null,
  setItem: (key, value) => values.set(key, String(value)),
  removeItem: (key) => values.delete(key),
}
globalThis.window = { matchMedia: () => ({ matches: false }) }

const {
  clearThemePreferences,
  persistTheme,
  resolveInitialAccentColor,
  resolveInitialHeaderStyle,
  resolveInitialInputBorder,
  resolveInitialMenuExpandMode,
  resolveInitialSidebarStyle,
  resolveInitialTabMode,
  resolveInitialTheme,
} = await import('../src/theme/index.ts')

afterEach(() => values.clear())

test('a first visit defaults to the light sidebar and multi tabs', () => {
  assert.equal(resolveInitialSidebarStyle(), 'light')
  assert.equal(resolveInitialTabMode(), 'multi')
})

test('saved choices still override the defaults', () => {
  values.set('adm:sidebar-style', 'dark')
  values.set('adm:tab-mode', 'single')
  assert.equal(resolveInitialSidebarStyle(), 'dark')
  assert.equal(resolveInitialTabMode(), 'single')
})

test('legacy unprefixed preference keys are ignored', () => {
  values.set('app-theme', 'dark')
  values.set('app-sidebar-style', 'dark')
  values.set('app-tab-mode', 'single')
  assert.equal(resolveInitialTheme(), 'light')
  assert.equal(resolveInitialSidebarStyle(), 'light')
  assert.equal(resolveInitialTabMode(), 'multi')
})

test('the brand colour sidebar is a registered choice', () => {
  values.set('adm:sidebar-style', 'primary')
  assert.equal(resolveInitialSidebarStyle(), 'primary')
})

test('the accent colour defaults to the brand pink and accepts hex overrides', () => {
  assert.equal(resolveInitialAccentColor(), '#f43098')
  values.set('adm:accent-color', '#3b82f6')
  assert.equal(resolveInitialAccentColor(), '#3b82f6')
})

test('an invalid saved accent colour falls back to the default', () => {
  for (const invalid of ['blue', '#gggggg', 'f43098', '#12345']) {
    values.set('adm:accent-color', invalid)
    assert.equal(resolveInitialAccentColor(), '#f43098', invalid)
  }
})

test('the top bar defaults to following the theme', () => {
  assert.equal(resolveInitialHeaderStyle(), 'auto')
  values.set('adm:header-style', 'dark')
  assert.equal(resolveInitialHeaderStyle(), 'dark')
  values.set('adm:header-style', 'sidebar')
  assert.equal(resolveInitialHeaderStyle(), 'sidebar')
  values.set('adm:header-style', 'unknown')
  assert.equal(resolveInitialHeaderStyle(), 'auto')
})

test('input borders default to neutral and accept the accent mode', () => {
  assert.equal(resolveInitialInputBorder(), 'default')
  values.set('adm:input-border', 'accent')
  assert.equal(resolveInitialInputBorder(), 'accent')
  values.set('adm:input-border', 'pink')
  assert.equal(resolveInitialInputBorder(), 'default')
})

test('menu expansion defaults to keeping opened directories expanded', () => {
  assert.equal(resolveInitialMenuExpandMode(), 'keep')
  values.set('adm:menu-expand-mode', 'collapse')
  assert.equal(resolveInitialMenuExpandMode(), 'collapse')
  values.set('adm:menu-expand-mode', 'unknown')
  assert.equal(resolveInitialMenuExpandMode(), 'keep')
})

test('theme persistence uses the adm namespace and clearing leaves legacy keys untouched', () => {
  values.set('app-theme', 'dark')
  values.set('app-sidebar-style', 'dark')
  persistTheme('dark')
  assert.equal(values.get('adm:theme'), 'dark')
  assert.equal(resolveInitialTheme(), 'dark')

  for (const key of [
    'adm:sidebar-style',
    'adm:tab-mode',
    'adm:accent-color',
    'adm:header-style',
    'adm:input-border',
    'adm:menu-expand-mode',
  ]) {
    values.set(key, 'set')
  }
  clearThemePreferences()
  assert.equal(values.has('adm:theme'), false)
  assert.equal(values.has('adm:sidebar-style'), false)
  assert.equal(values.has('adm:menu-expand-mode'), false)
  assert.equal(values.get('app-theme'), 'dark')
  assert.equal(values.get('app-sidebar-style'), 'dark')
})
