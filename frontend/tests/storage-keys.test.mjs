import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { test } from 'node:test'

const { STORAGE_KEYS } = await import('../src/utils/storage.ts')

test('all browser storage keys share the adm namespace and are unique', () => {
  const entries = Object.entries(STORAGE_KEYS)
  for (const [name, key] of entries) {
    assert.ok(key.startsWith('adm:'), `${name} -> ${key}`)
    assert.ok(key.length > 'adm:'.length, `${name} -> ${key}`)
  }
  assert.equal(new Set(entries.map(([, key]) => key)).size, entries.length)
})

test('the early theme bootstrap reads the namespaced theme key', () => {
  const html = readFileSync(new URL('../index.html', import.meta.url), 'utf8')
  assert.match(html, /localStorage\.getItem\('adm:theme'\)/)
  assert.ok(!html.includes("'app-theme'"))
})
