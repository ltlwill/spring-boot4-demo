import assert from 'node:assert/strict'
import { afterEach, test } from 'node:test'
import { resolveLocale } from '../src/i18n/preferences.ts'

const values = new Map()
globalThis.localStorage = {
  getItem: (key) => values.get(key) ?? null,
  setItem: (key, value) => values.set(key, String(value)),
}
const { i18n, setLocale, t, pageTitle } = await import('../src/i18n/index.ts')

afterEach(() => {
  i18n.global.locale.value = 'zh-CN'
  values.clear()
})

test('saved choice takes priority over the browser language', () => {
  assert.equal(resolveLocale('en-US', 'zh-CN'), 'en-US')
  assert.equal(resolveLocale('zh-CN', 'en-US'), 'zh-CN')
})

test('first visits normalize Chinese and English browser variants', () => {
  for (const [language, expected] of [['en-GB', 'en-US'], ['en', 'en-US'], ['EN-us', 'en-US'], ['zh-TW', 'zh-CN'], ['zh', 'zh-CN']]) {
    assert.equal(resolveLocale(null, language), expected)
  }
})

test('invalid saved choices and unsupported browser languages fall back safely', () => {
  assert.equal(resolveLocale('bogus', 'en-GB'), 'en-US')
  assert.equal(resolveLocale(null, 'fr-FR'), 'zh-CN')
  assert.equal(resolveLocale(null, ''), 'zh-CN')
})

test('switching language updates translations and persists the choice', () => {
  setLocale('en-US')
  assert.equal(t('common.cancel'), 'Cancel')
  assert.equal(values.get('adm:locale'), 'en-US')
  assert.equal(resolveLocale(values.get('adm:locale'), 'zh-CN'), 'en-US')
  assert.equal(values.has('app-locale'), false)
  setLocale('zh-CN')
  assert.equal(t('common.cancel'), '取消')
})

test('page titles and interpolated messages follow the current language', () => {
  setLocale('en-US')
  assert.equal(pageTitle('menu.users'), 'User Management - XXXX Admin')
  assert.equal(t('user.deleteConfirm', { username: 'alice' }), 'Delete user “alice”?')
  setLocale('zh-CN')
  assert.equal(pageTitle('menu.users'), '用户管理 - XXXX工作台')
  assert.equal(t('user.total', { total: 12 }), '共 12 条')
})

test('role management, authorization and assignment messages are translated in both languages', () => {
  for (const locale of ['zh-CN', 'en-US']) {
    setLocale(locale)
    for (const key of ['menu.roles', 'role.list', 'role.nameInvalid', 'role.codeInvalid', 'role.builtin', 'role.grant', 'role.grantLimit', 'assignment.title', 'assignment.disabledHint', 'assignment.adminRequired', 'permission.userAssignRole', 'permission.roleGrant']) {
      assert.notEqual(t(key), key, `${locale}: ${key}`)
    }
  }
})

test('both languages have matching nonempty keys and interpolation parameters', () => {
  const zh = i18n.global.messages.value['zh-CN']
  const en = i18n.global.messages.value['en-US']
  assert.deepEqual(Object.keys(en).sort(), Object.keys(zh).sort())
  for (const namespace of Object.keys(zh)) {
    assert.deepEqual(Object.keys(en[namespace]).sort(), Object.keys(zh[namespace]).sort())
    for (const key of Object.keys(zh[namespace])) {
      assert.ok(en[namespace][key].trim(), `${namespace}.${key} must not be empty`)
      assert.deepEqual(en[namespace][key].match(/\{\w+\}/g)?.sort(), zh[namespace][key].match(/\{\w+\}/g)?.sort(), `${namespace}.${key} parameters`)
    }
  }
})

test('messages escape vue-i18n special characters so every key compiles', () => {
  for (const locale of ['zh-CN', 'en-US']) {
    for (const [namespace, entries] of Object.entries(i18n.global.messages.value[locale])) {
      for (const [key, value] of Object.entries(entries)) {
        assert.ok(
          !value.replaceAll("{'@'}", '').includes('@'),
          `${locale}: ${namespace}.${key} contains an unescaped @`,
        )
      }
    }
  }
  setLocale('zh-CN')
  assert.equal(t('user.emailPlaceholder'), '例如 name@example.com')
  setLocale('en-US')
  assert.equal(t('user.emailPlaceholder'), 'e.g. name@example.com')
})
