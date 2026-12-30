import assert from 'node:assert/strict'
import { test } from 'node:test'

const {
  findRetryUserMessageId,
  resolveMessageUsage,
  summarizeConversationUsage,
} = await import('../src/utils/ai-chat.ts')
const { buildConversationExport, sanitizeFileName } = await import('../src/utils/ai-export.ts')

test('usage is shown only when upstream returns both finite nonnegative counts', () => {
  assert.deepEqual(resolveMessageUsage({ promptTokens: 12, completionTokens: 7 }), { prompt: 12, completion: 7 })
  assert.deepEqual(resolveMessageUsage({ promptTokens: 0, completionTokens: 0 }), { prompt: 0, completion: 0 })
  assert.equal(resolveMessageUsage({ promptTokens: 12, completionTokens: null }), null)
  assert.equal(resolveMessageUsage({ promptTokens: null, completionTokens: 7 }), null)
  assert.equal(resolveMessageUsage({ promptTokens: -1, completionTokens: 7 }), null)
  assert.equal(resolveMessageUsage({ promptTokens: Number.NaN, completionTokens: 7 }), null)
  assert.equal(resolveMessageUsage({}), null)
})

test('conversation usage sums assistant messages and stays null without upstream usage', () => {
  assert.equal(summarizeConversationUsage([
    { role: 'user', promptTokens: 99, completionTokens: 99 },
    { role: 'assistant' },
  ]), null)
  assert.deepEqual(summarizeConversationUsage([
    { role: 'user', promptTokens: 99, completionTokens: 99 },
    { role: 'assistant', promptTokens: 10, completionTokens: 5 },
    { role: 'assistant', promptTokens: 4, completionTokens: 6 },
    { role: 'assistant', promptTokens: 1, completionTokens: null },
  ]), { prompt: 14, completion: 11 })
})

test('retry targets the latest failed assistant reply only', () => {
  const base = [
    { id: 1, role: 'user' },
    { id: 2, role: 'assistant', status: 'error' },
  ]
  assert.equal(findRetryUserMessageId(base, 1), 1)
  assert.equal(findRetryUserMessageId([
    { id: 1, role: 'user' },
    { id: 2, role: 'assistant', status: 'interrupted' },
  ], 1), 1)
  assert.equal(findRetryUserMessageId([
    { id: 1, role: 'user' },
    { id: 2, role: 'assistant', status: 'success' },
  ], 1), null)
  assert.equal(findRetryUserMessageId([
    { id: 1, role: 'user' },
    { id: 2, role: 'assistant', status: 'error', streaming: true },
  ], 1), null)
  assert.equal(findRetryUserMessageId([
    { id: 1, role: 'user' },
    { id: 2, role: 'assistant', status: 'error' },
    { id: 3, role: 'user' },
    { id: 4, role: 'assistant', status: 'success' },
  ], 1), null)
  assert.equal(findRetryUserMessageId([
    { id: 1, role: 'user' },
    { id: 2, role: 'assistant', status: 'error' },
    { id: 3, role: 'user' },
  ], 1), null)
  assert.equal(findRetryUserMessageId([
    { role: 'user' },
    { id: 2, role: 'assistant', status: 'error' },
  ], 1), null)
  assert.equal(findRetryUserMessageId([{ id: 1, role: 'user' }], 0), null)
})

test('export filenames strip path and control characters', () => {
  assert.equal(sanitizeFileName('  a/b\\c:d*e?f"g<h>i|j  '), 'a-b-c-d-e-f-g-h-i-j')
  assert.equal(sanitizeFileName('plan\u0000\nnext'), 'plan next')
  assert.equal(sanitizeFileName('   '), 'conversation')
})

const exportLabels = {
  user: '用户',
  assistant: 'AI 助手',
  system: '系统',
  untitled: '新的会话',
  exportedAt: '导出时间',
  model: '模型',
  messages: '消息数',
  empty: '（无内容）',
  failed: '生成失败',
  interrupted: '已停止生成',
  latency: '耗时',
  inputTokens: '输入',
  outputTokens: '输出',
}

const exportMessages = [
  { id: 1, role: 'user', content: '你好' },
  {
    id: 2,
    role: 'assistant',
    content: '你好，有什么可以帮你？',
    status: 'success',
    modelCode: 'gpt-test',
    latencyMs: 1500,
    promptTokens: 12,
    completionTokens: 7,
  },
  { id: 3, role: 'assistant', content: '', status: 'error', modelCode: 'gpt-test' },
]

test('markdown export includes localized metadata, content and real usage only', () => {
  const result = buildConversationExport({
    title: '测试/会话',
    messages: exportMessages,
    exportedAt: '2026-12-30 12:00:00',
    timestamp: '20261230-1200',
    format: 'markdown',
    labels: exportLabels,
  })
  assert.equal(result.filename, '测试-会话-20261230-1200.md')
  assert.equal(result.mime, 'text/markdown;charset=utf-8')
  assert.match(result.content, /^# 测试\/会话/)
  assert.match(result.content, /> 导出时间: 2026-12-30 12:00:00/)
  assert.match(result.content, /> 消息数: 3/)
  assert.match(result.content, /## 用户\n\n你好/)
  assert.match(result.content, /模型: gpt-test · 耗时: 1\.5s · 输入 12 \/ 输出 7 tokens/)
  assert.match(result.content, /生成失败/)
  assert.match(result.content, /_（无内容）_/)
  assert.doesNotMatch(result.content, /输入 null|输出 null|NaN/)
})

test('json export keeps structure and nulls missing usage', () => {
  const result = buildConversationExport({
    title: '',
    messages: exportMessages,
    exportedAt: '2026-12-30 12:00:00',
    timestamp: '20261230-1200',
    format: 'json',
    labels: exportLabels,
  })
  assert.equal(result.filename, '新的会话-20261230-1200.json')
  assert.equal(result.mime, 'application/json;charset=utf-8')
  const parsed = JSON.parse(result.content)
  assert.equal(parsed.title, '')
  assert.equal(parsed.messageCount, 3)
  assert.equal(parsed.messages[1].promptTokens, 12)
  assert.equal(parsed.messages[1].completionTokens, 7)
  assert.equal(parsed.messages[1].latencyMs, 1500)
  assert.equal(parsed.messages[2].promptTokens, null)
  assert.equal(parsed.messages[2].completionTokens, null)
  assert.equal(parsed.messages[2].content, '')
})
