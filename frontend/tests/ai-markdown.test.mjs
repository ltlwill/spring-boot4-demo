import assert from 'node:assert/strict'
import { test } from 'node:test'

const { renderMarkdown } = await import('../src/utils/markdown.ts')

const stripTags = (html) => html.replaceAll(/<[^>]*>/g, '')

test('fenced code blocks expose a copy button and the language label', () => {
  const html = renderMarkdown('```sql\nSELECT 1;\n```', '复制代码')
  assert.match(html, /data-copy-code/)
  assert.match(html, /复制代码/)
  assert.match(html, /ai-code__lang">sql</)
  assert.match(stripTags(html), /SELECT 1;/)
})

test('fences without a language fall back to a plain text label', () => {
  const html = renderMarkdown('```\nls -al\n```', 'Copy code')
  assert.match(html, /data-copy-code/)
  assert.match(html, /ai-code__lang">text</)
})

test('known languages are highlighted and unknown ones stay escaped', () => {
  const highlighted = renderMarkdown('```js\nconst a = 1\n```', 'Copy')
  assert.match(highlighted, /hljs-keyword/)
  const plain = renderMarkdown('```notalang\nconst a = 1\n```', 'Copy')
  assert.match(plain, /const a = 1/)
  assert.ok(!plain.includes('hljs-keyword'))
})

test('code content is escaped instead of injected as markup', () => {
  const html = renderMarkdown('```html\n<script>alert(1)</script>\n```', 'Copy')
  assert.ok(!/<script[\s>]/i.test(html))
  assert.match(html, /&lt;/)
  assert.match(stripTags(html), /&lt;script&gt;alert\(1\)&lt;\/script&gt;/)
})

test('inline code gets no copy button', () => {
  const html = renderMarkdown('run `npm test` first', 'Copy')
  assert.ok(!html.includes('data-copy-code'))
  assert.match(html, /<code>npm test<\/code>/)
})
