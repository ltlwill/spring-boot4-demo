import assert from 'node:assert/strict'
import { test } from 'node:test'

const { isValidLogoUrl, normalizeLogoUrl, logoInitial } = await import('../src/utils/provider-logo.ts')

test('only http(s) and site-relative logo urls are accepted', () => {
  for (const url of ['https://cdn.example.com/a.svg', 'http://cdn.example.com/a.png', '/provider-logos/a.png']) {
    assert.equal(isValidLogoUrl(url), true, url)
  }
  for (const url of ['javascript:alert(1)', 'data:image/png;base64,AAAA', 'ftp://example.com/a.png', 'cdn.example.com/a.png', '', '   ']) {
    assert.equal(isValidLogoUrl(url), false, url)
  }
})

test('blank logo urls normalize to null and surrounding spaces are trimmed', () => {
  assert.equal(normalizeLogoUrl('  https://cdn.example.com/a.svg  '), 'https://cdn.example.com/a.svg')
  assert.equal(normalizeLogoUrl(''), null)
  assert.equal(normalizeLogoUrl('   '), null)
  assert.equal(normalizeLogoUrl(null), null)
  assert.equal(normalizeLogoUrl(undefined), null)
})

test('fallback initial comes from the first visible character of the provider name', () => {
  assert.equal(logoInitial('OpenAI'), 'O')
  assert.equal(logoInitial('deepseek'), 'D')
  assert.equal(logoInitial('通义千问'), '通')
  assert.equal(logoInitial('  智谱 AI '), '智')
  assert.equal(logoInitial('🔥AI'), '🔥')
  assert.equal(logoInitial(''), '?')
  assert.equal(logoInitial(null), '?')
})

const values = new Map()
globalThis.localStorage = {
  getItem: (key) => values.get(key) ?? null,
  setItem: (key, value) => values.set(key, String(value)),
}
const { setLocale, t } = await import('../src/i18n/index.ts')

test('provider logo labels are translated in both languages', () => {
  for (const locale of ['zh-CN', 'en-US']) {
    setLocale(locale)
    for (const key of ['aiProvider.logoUrl', 'aiProvider.logoUrlPlaceholder', 'aiProvider.logoUrlHint', 'aiProvider.logoUrlInvalid']) {
      assert.notEqual(t(key), key, `${locale}: ${key}`)
    }
  }
})
