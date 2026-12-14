import assert from 'node:assert/strict'
import { test } from 'node:test'

const { parseStoredModelId, pickDefaultModelId, resolveConversationModelId } =
  await import('../src/utils/ai-model-selection.ts')

test('parseStoredModelId only accepts positive finite ids', () => {
  assert.equal(parseStoredModelId('12'), 12)
  assert.equal(parseStoredModelId(null), null)
  assert.equal(parseStoredModelId(''), null)
  assert.equal(parseStoredModelId('abc'), null)
  assert.equal(parseStoredModelId('0'), null)
  assert.equal(parseStoredModelId('-3'), null)
})

test('pickDefaultModelId keeps the last selected model when still available', () => {
  assert.equal(pickDefaultModelId([1, 2, 3], 2), 2)
  assert.equal(pickDefaultModelId([1, 2, 3], 9), 1)
  assert.equal(pickDefaultModelId([1, 2, 3], null), 1)
  assert.equal(pickDefaultModelId([], 2), null)
})

test('resolveConversationModelId restores the conversation model when available', () => {
  assert.deepEqual(resolveConversationModelId(2, [1, 2, 3], 3), {
    modelId: 2,
    available: true,
    stale: false,
  })
})

test('resolveConversationModelId falls back when the recorded model is gone', () => {
  const fallbackToLast = resolveConversationModelId(9, [1, 2, 3], 2)
  assert.deepEqual(fallbackToLast, { modelId: 2, available: false, stale: true })

  const fallbackToFirst = resolveConversationModelId(9, [1, 2, 3], 8)
  assert.deepEqual(fallbackToFirst, { modelId: 1, available: false, stale: true })

  const noModels = resolveConversationModelId(9, [], 2)
  assert.deepEqual(noModels, { modelId: null, available: false, stale: true })
})

test('resolveConversationModelId treats a missing record as a normal default pick', () => {
  assert.deepEqual(resolveConversationModelId(null, [1, 2], 2), {
    modelId: 2,
    available: false,
    stale: false,
  })
  assert.deepEqual(resolveConversationModelId(undefined, [1, 2], null), {
    modelId: 1,
    available: false,
    stale: false,
  })
})
