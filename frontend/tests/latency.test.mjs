import assert from 'node:assert/strict'
import { test } from 'node:test'

const { formatSeconds } = await import('../src/utils/latency.ts')

test('formats milliseconds as seconds with at most one decimal', () => {
  assert.equal(formatSeconds(2500), '2.5')
  assert.equal(formatSeconds(1234), '1.2')
})

test('drops a redundant trailing zero', () => {
  assert.equal(formatSeconds(60000), '60')
  assert.equal(formatSeconds(2000), '2')
})

test('keeps sub-second precision and guards invalid values', () => {
  assert.equal(formatSeconds(800), '0.8')
  assert.equal(formatSeconds(0), '0')
  assert.equal(formatSeconds(-5), '0')
  assert.equal(formatSeconds(Number.NaN), '0')
})
