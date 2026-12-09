import assert from 'node:assert/strict'
import { test } from 'node:test'

const values = new Map()
globalThis.localStorage = {
  getItem: (key) => values.get(key) ?? null,
  setItem: (key, value) => values.set(key, String(value)),
}

const { preferenceDefinitions } = await import('./src/preferences/index.ts')
const { resolveInitialSidebarStyle, resolveInitialTabMode } = await import('./src/theme/index.ts')
const { setLocale, t } = await import('./src/i18n/index.ts')

const byKey = (key) => preferenceDefinitions.find((definition) => definition.key === key)

test('every preference declares a title, a hint and at least two options', () => {
  assert.ok(preferenceDefinitions.length >= 2)
  for (const definition of preferenceDefinitions) {
    assert.ok(definition.key)
    assert.match(definition.labelKey, /^settings\./)
    assert.match(definition.hintKey, /^settings\./)
    assert.ok(definition.options.length >= 2)
    for (const option of definition.options) {
      assert.ok(option.value)
      assert.ok(option.labelKey)
    }
  }
})

test('sidebar colour and tab mode are registered with their existing options', () => {
  const sidebar = byKey('sidebarStyle')
  assert.deepEqual(sidebar.options.map((option) => option.value), ['dark', 'light'])
  assert.deepEqual(sidebar.options.map((option) => option.labelKey), [
    'layout.sidebarDark',
    'layout.sidebarLight',
  ])
  const tabs = byKey('tabMode')
  assert.deepEqual(tabs.options.map((option) => option.value), ['single', 'multi'])
  assert.deepEqual(tabs.options.map((option) => option.labelKey), [
    'layout.tabSingle',
    'layout.tabMulti',
  ])
})

test('only the sidebar colour is locked while the dark theme is active', () => {
  const sidebar = byKey('sidebarStyle')
  assert.equal(sidebar.locked({ isDark: true }), true)
  assert.equal(sidebar.locked({ isDark: false }), false)
  assert.equal(sidebar.lockedHintKey, 'settings.sidebarStyleLockedHint')
  const tabs = byKey('tabMode')
  assert.equal(tabs.locked?.({ isDark: true }) ?? false, false)
  assert.equal(tabs.lockedHintKey, undefined)
})

test('stored preferences always resolve to a registered option', () => {
  for (const [key, value] of [
    ['sidebarStyle', resolveInitialSidebarStyle()],
    ['tabMode', resolveInitialTabMode()],
  ]) {
    assert.ok(byKey(key).options.some((option) => option.value === value), `${key}: ${value}`)
  }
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

test('settings groups are ordered language, theme, sidebar colour and tab mode', () => {
  assert.deepEqual(preferenceDefinitions.map((definition) => definition.key), [
    'locale',
    'theme',
    'sidebarStyle',
    'tabMode',
  ])
})

test('the initial language always resolves to a registered option', async () => {
  const { resolveLocale } = await import('./src/i18n/preferences.ts')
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
        ...definition.options.map((option) => option.labelKey),
      ]
      for (const key of keys) {
        assert.notEqual(t(key), key, `${locale}: ${key}`)
      }
    }
  }
})
