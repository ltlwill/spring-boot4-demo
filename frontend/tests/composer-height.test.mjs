import assert from 'node:assert/strict'
import { test } from 'node:test'

const { clampComposerHeight, composerMaxHeight, COMPOSER_MIN_HEIGHT } = await import(
  '../src/utils/composer-height.ts'
)

test('dragging below the minimum stops at the minimum height', () => {
  assert.equal(clampComposerHeight(10, 900), COMPOSER_MIN_HEIGHT)
})

test('dragging above the ceiling stops at the smaller of 360px and 40% of the viewport', () => {
  assert.equal(composerMaxHeight(1000), 360)
  assert.equal(clampComposerHeight(900, 1000), 360)
  assert.equal(clampComposerHeight(900, 600), 240)
})

test('heights inside the range are kept and rounded', () => {
  assert.equal(clampComposerHeight(120.4, 900), 120)
})

test('a tiny viewport never drops below the minimum', () => {
  assert.equal(clampComposerHeight(300, 60), COMPOSER_MIN_HEIGHT)
})
