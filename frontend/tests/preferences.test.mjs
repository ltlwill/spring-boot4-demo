import assert from 'node:assert/strict'
import { test } from 'node:test'

const values = new Map()
globalThis.localStorage = {
  getItem: (key) => values.get(key) ?? null,
  setItem: (key, value) => values.set(key, String(value)),
}

const { preferenceDefinitions } = await import('../src/preferences/index.ts')
const {
  resolveInitialAccentColor,
  resolveInitialHeaderStyle,
  resolveInitialInputBorder,
  resolveInitialMenuExpandMode,
  resolveInitialSidebarStyle,
  resolveInitialTabMode,
} = await import('../src/theme/index.ts')
const { setLocale, t } = await import('../src/i18n/index.ts')

const byKey = (key) => preferenceDefinitions.find((definition) => definition.key === key)
const isHex = (value) => /^#[0-9a-f]{6}$/i.test(value)

test('every preference declares a type, a title, a hint and usable values', () => {
  assert.ok(preferenceDefinitions.length >= 2)
  for (const definition of preferenceDefinitions) {
    assert.ok(definition.key)
    assert.match(definition.labelKey, /^settings\./)
    assert.match(definition.hintKey, /^settings\./)
    if (definition.type === 'color') {
      assert.ok(definition.swatches.length >= 2, definition.key)
      for (const swatch of definition.swatches) assert.ok(isHex(swatch), `${definition.key}: ${swatch}`)
    } else {
      assert.ok(definition.options.length >= 2, definition.key)
      for (const option of definition.options) {
        assert.ok(option.value)
        assert.ok(option.labelKey)
      }
    }
  }
})

test('the accent colour is a palette preference with preset swatches', () => {
  const accent = byKey('accentColor')
  assert.equal(accent.type, 'color')
  assert.ok(accent.swatches.includes('#f43098'))
  for (const swatch of accent.swatches) assert.ok(isHex(swatch))
})

test('sidebar colour and tab mode are registered with their existing options', () => {
  const sidebar = byKey('sidebarStyle')
  assert.deepEqual(sidebar.options.map((option) => option.value), ['dark', 'light', 'primary'])
  assert.deepEqual(sidebar.options.map((option) => option.labelKey), [
    'layout.sidebarDark',
    'layout.sidebarLight',
    'layout.sidebarPrimary',
  ])
  const tabs = byKey('tabMode')
  assert.deepEqual(tabs.options.map((option) => option.value), ['single', 'multi'])
  assert.deepEqual(tabs.options.map((option) => option.labelKey), [
    'layout.tabSingle',
    'layout.tabMulti',
  ])
})

test('top bar and input border expose the agreed presets', () => {
  const header = byKey('headerStyle')
  assert.deepEqual(header.options.map((option) => option.value), ['auto', 'dark', 'sidebar'])
  assert.deepEqual(header.options.map((option) => option.labelKey), [
    'settings.headerAuto',
    'settings.headerDark',
    'settings.headerSidebar',
  ])
  const inputBorder = byKey('inputBorder')
  assert.deepEqual(inputBorder.options.map((option) => option.value), ['default', 'accent'])
  assert.deepEqual(inputBorder.options.map((option) => option.labelKey), [
    'settings.inputBorderDefault',
    'settings.inputBorderAccent',
  ])
})

test('menu expansion offers keeping directories open or collapsing them', () => {
  const menu = byKey('menuExpandMode')
  assert.deepEqual(menu.options.map((option) => option.value), ['keep', 'collapse'])
  assert.deepEqual(menu.options.map((option) => option.labelKey), [
    'settings.menuExpandKeep',
    'settings.menuExpandCollapse',
  ])
})

test('only the sidebar colour is locked while the dark theme is active', () => {
  const sidebar = byKey('sidebarStyle')
  assert.equal(sidebar.locked({ isDark: true }), true)
  assert.equal(sidebar.locked({ isDark: false }), false)
  assert.equal(sidebar.lockedHintKey, 'settings.sidebarStyleLockedHint')
  for (const key of ['tabMode', 'headerStyle', 'inputBorder', 'menuExpandMode', 'accentColor']) {
    const definition = byKey(key)
    assert.equal(definition.locked?.({ isDark: true }) ?? false, false, key)
    assert.equal(definition.lockedHintKey, undefined, key)
  }
})

test('stored preferences always resolve to a registered option', () => {
  for (const [key, value] of [
    ['sidebarStyle', resolveInitialSidebarStyle()],
    ['tabMode', resolveInitialTabMode()],
    ['headerStyle', resolveInitialHeaderStyle()],
    ['inputBorder', resolveInitialInputBorder()],
    ['menuExpandMode', resolveInitialMenuExpandMode()],
  ]) {
    assert.ok(byKey(key).options.some((option) => option.value === value), `${key}: ${value}`)
  }
  const accent = resolveInitialAccentColor()
  assert.ok(byKey('accentColor').swatches.includes(accent) || isHex(accent))
})

test('language is a registered preference and is never locked', () => {
  const locale = byKey('locale')
  assert.ok(locale)
  assert.deepEqual(locale.options.map((option) => option.value), ['zh-CN', 'en-US'])
  assert.equal(locale.locked, undefined)
  assert.equal(locale.lockedHintKey, undefined)
})

test('theme is a registered preference and is never locked', () => {
  const theme = byKey('theme')
  assert.ok(theme)
  assert.deepEqual(theme.options.map((option) => option.value), ['light', 'dark'])
  assert.equal(theme.locked, undefined)
  assert.equal(theme.lockedHintKey, undefined)
})

test('settings groups are ordered language, theme, accent, top bar, sidebar, input border, tab mode and menu expansion', () => {
  assert.deepEqual(preferenceDefinitions.map((definition) => definition.key), [
    'locale',
    'theme',
    'accentColor',
    'headerStyle',
    'sidebarStyle',
    'inputBorder',
    'tabMode',
    'menuExpandMode',
  ])
})

test('the initial language always resolves to a registered option', async () => {
  const { resolveLocale } = await import('../src/i18n/preferences.ts')
  const locale = byKey('locale')
  for (const language of ['zh-CN', 'en-GB', 'fr-FR', '']) {
    const resolved = resolveLocale(null, language)
    assert.ok(locale.options.some((option) => option.value === resolved), `${language}: ${resolved}`)
  }
})

test('preference texts are translated in both languages', () => {
  for (const locale of ['zh-CN', 'en-US']) {
    setLocale(locale)
    for (const definition of preferenceDefinitions) {
      const keys = [
        definition.labelKey,
        definition.hintKey,
        ...(definition.lockedHintKey ? [definition.lockedHintKey] : []),
        ...(definition.type === 'radio' ? definition.options.map((option) => option.labelKey) : []),
      ]
      for (const key of keys) {
        assert.notEqual(t(key), key, `${locale}: ${key}`)
      }
    }
  }
})
