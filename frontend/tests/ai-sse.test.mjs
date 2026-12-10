import assert from 'node:assert/strict'
import { test } from 'node:test'

const { SseParser } = await import('../src/utils/sse-parser.ts')

test('parses named events and joins multiline data', () => {
  const parser = new SseParser()
  const events = parser.push('event: delta\ndata: {"a":\ndata: 1}\n\n')
  assert.deepEqual(events, [{ event: 'delta', data: '{"a":\n1}' }])
})

test('keeps partial frames until chunk boundary completes them', () => {
  const parser = new SseParser()
  assert.deepEqual(parser.push('event: st'), [])
  assert.deepEqual(parser.push('art\ndata: {"conversationId":1}'), [])
  assert.deepEqual(parser.push('\n\n'), [
    { event: 'start', data: '{"conversationId":1}' },
  ])
})

test('handles CRLF frames split across chunks', () => {
  const parser = new SseParser()
  assert.deepEqual(parser.push('event: done\r'), [])
  assert.deepEqual(parser.push('\ndata: ok\r\n\r\n'), [{ event: 'done', data: 'ok' }])
})

test('ignores comment heartbeat lines', () => {
  const parser = new SseParser()
  const events = parser.push(': ping\n\n: ping\n\nevent: delta\ndata: hi\n\n')
  assert.deepEqual(events, [{ event: 'delta', data: 'hi' }])
})

test('defaults event name to message and skips nameless empty blocks', () => {
  const parser = new SseParser()
  assert.deepEqual(parser.push('\n\n'), [])
  assert.deepEqual(parser.push('data: hi\n\n'), [{ event: 'message', data: 'hi' }])
})

test('flush dispatches trailing event without blank line', () => {
  const parser = new SseParser()
  assert.deepEqual(parser.push('event: delta\ndata: tail'), [])
  assert.deepEqual(parser.flush(), [{ event: 'delta', data: 'tail' }])
})

test('flush drops a trailing event name without data', () => {
  const parser = new SseParser()
  parser.push('event: delta\n')
  assert.deepEqual(parser.flush(), [])
})
