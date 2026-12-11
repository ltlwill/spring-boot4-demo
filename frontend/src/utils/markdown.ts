import MarkdownIt from 'markdown-it'
import hljs from 'highlight.js/lib/common'

const COPY_ICON =
  '<svg class="ai-code__icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect width="14" height="14" x="8" y="8" rx="2" ry="2"/><path d="M4 16c-1.1 0-2-.9-2-2V4c0-1.1.9-2 2-2h10c1.1 0 2 .9 2 2"/></svg>'
const CHECK_ICON =
  '<svg class="ai-code__icon ai-code__icon--check" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M20 6 9 17l-5-5"/></svg>'

interface RenderEnv {
  copyLabel?: string
}

const md = new MarkdownIt({
  html: false,
  linkify: true,
  breaks: true,
})

md.renderer.rules.fence = (tokens, index, _options, env) => {
  const token = tokens[index]
  const info = token.info ? md.utils.unescapeAll(token.info).trim() : ''
  const language = info.split(/\s+/)[0] ?? ''
  const label = md.utils.escapeHtml(language || 'text')
  const copyLabel = md.utils.escapeHtml((env as RenderEnv | undefined)?.copyLabel || 'Copy')
  let code = md.utils.escapeHtml(token.content)
  if (language && hljs.getLanguage(language)) {
    try {
      code = hljs.highlight(token.content, { language }).value
    } catch {
      // 高亮失败时保留转义后的原文
    }
  }
  const codeClass = language ? ` class="language-${label}"` : ''
  return (
    `<div class="ai-code"><div class="ai-code__bar"><span class="ai-code__lang">${label}</span>` +
    `<button type="button" class="ai-code__copy" data-copy-code aria-label="${copyLabel}" title="${copyLabel}">` +
    `${COPY_ICON}${CHECK_ICON}</button></div>` +
    `<pre><code${codeClass}>${code}</code></pre></div>`
  )
}

export function renderMarkdown(content: string, copyLabel: string): string {
  return md.render(content, { copyLabel } satisfies RenderEnv)
}
