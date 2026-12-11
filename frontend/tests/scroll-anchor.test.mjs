import test from 'node:test'
import assert from 'node:assert/strict'
import * as anchor from '../src/utils/scroll-anchor.ts'

test('captures the current top and detects a reader parked at the bottom', () => {
  const snapshot = anchor.captureScroll({ scrollTop: 900, scrollHeight: 1000, clientHeight: 100 })
  assert.deepEqual(snapshot, { top: 900, atBottom: true })
})

test('treats positions within the threshold of the bottom as parked at the bottom', () => {
  assert.equal(anchor.captureScroll({ scrollTop: 805, scrollHeight: 1000, clientHeight: 100 }).atBottom, true)
  assert.equal(anchor.captureScroll({ scrollTop: 700, scrollHeight: 1000, clientHeight: 100 }).atBottom, false)
})

test('restoring a reader parked at the bottom jumps to the latest message', () => {
  assert.equal(anchor.restoredScrollTop({ scrollHeight: 2400, clientHeight: 400 }, { top: 100, atBottom: true }), 2000)
})

test('restoring a reader who scrolled up keeps the exact earlier position', () => {
  assert.equal(anchor.restoredScrollTop({ scrollHeight: 2400, clientHeight: 400 }, { top: 640, atBottom: false }), 640)
})
