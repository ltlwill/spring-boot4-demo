<script setup lang="ts">
import { onBeforeUnmount, shallowRef, watch } from 'vue'
import MarkdownIt from 'markdown-it'
import hljs from 'highlight.js/lib/common'
import DOMPurify from 'dompurify'

const props = defineProps<{
  content: string
  streaming?: boolean
}>()

const md = new MarkdownIt({
  html: false,
  linkify: true,
  breaks: true,
  highlight(code: string, lang: string): string {
    if (!lang) return ''
    const language = hljs.getLanguage(lang) ? lang : ''
    if (!language) return ''
    try {
      return hljs.highlight(code, { language }).value
    } catch {
      return ''
    }
  },
})

const html = shallowRef('')
let timer: number | null = null

function render(): void {
  html.value = DOMPurify.sanitize(md.render(props.content))
}

function clearTimer(): void {
  if (timer !== null) {
    window.clearTimeout(timer)
    timer = null
  }
}

watch(
  () => props.content,
  () => {
    if (!props.streaming) {
      clearTimer()
      render()
      return
    }
    if (timer !== null) return
    timer = window.setTimeout(() => {
      timer = null
      render()
    }, 80)
  },
  { immediate: true },
)

watch(
  () => props.streaming,
  (streaming) => {
    if (!streaming) {
      clearTimer()
      render()
    }
  },
)

onBeforeUnmount(clearTimer)
</script>

<template>
  <div class="ai-markdown" v-html="html" />
</template>

<style scoped>
.ai-markdown {
  line-height: 1.75;
  word-break: break-word;
  font-size: 0.9375rem;
}

.ai-markdown :deep(p) {
  margin: 0.45em 0;
}

.ai-markdown :deep(p:first-child) {
  margin-top: 0;
}

.ai-markdown :deep(p:last-child) {
  margin-bottom: 0;
}

.ai-markdown :deep(h1),
.ai-markdown :deep(h2),
.ai-markdown :deep(h3),
.ai-markdown :deep(h4) {
  font-weight: 600;
  margin: 1em 0 0.5em;
  line-height: 1.4;
}

.ai-markdown :deep(h1) { font-size: 1.35em; }
.ai-markdown :deep(h2) { font-size: 1.2em; }
.ai-markdown :deep(h3) { font-size: 1.08em; }

.ai-markdown :deep(ul),
.ai-markdown :deep(ol) {
  margin: 0.5em 0;
  padding-left: 1.4em;
}

.ai-markdown :deep(ul) { list-style: disc; }
.ai-markdown :deep(ol) { list-style: decimal; }
.ai-markdown :deep(li) { margin: 0.2em 0; }

.ai-markdown :deep(a) {
  color: var(--color-primary, #6366f1);
  text-decoration: underline;
}

.ai-markdown :deep(blockquote) {
  margin: 0.6em 0;
  padding-left: 0.8rem;
  border-left: 3px solid color-mix(in srgb, currentColor 25%, transparent);
  opacity: 0.85;
}

.ai-markdown :deep(pre) {
  position: relative;
  margin: 0.7em 0;
  padding: 0.8rem 1rem;
  overflow-x: auto;
  border-radius: 0.55rem;
  background: #282c34;
  color: #abb2bf;
  font-size: 0.85em;
  line-height: 1.6;
}

.ai-markdown :deep(pre code) {
  background: transparent;
  padding: 0;
  color: inherit;
}

.ai-markdown :deep(code) {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 0.9em;
}

.ai-markdown :deep(:not(pre) > code) {
  padding: 0.12em 0.35em;
  border-radius: 0.3rem;
  background: color-mix(in srgb, currentColor 12%, transparent);
}

.ai-markdown :deep(table) {
  display: block;
  max-width: 100%;
  overflow-x: auto;
  border-collapse: collapse;
  margin: 0.7em 0;
}

.ai-markdown :deep(th),
.ai-markdown :deep(td) {
  border: 1px solid color-mix(in srgb, currentColor 20%, transparent);
  padding: 0.35em 0.65em;
}

.ai-markdown :deep(th) {
  background: color-mix(in srgb, currentColor 6%, transparent);
  font-weight: 600;
}

.ai-markdown :deep(hr) {
  margin: 1em 0;
  border: none;
  border-top: 1px solid color-mix(in srgb, currentColor 18%, transparent);
}

/* highlight.js token 配色（代码块固定深色底） */
.ai-markdown :deep(.hljs-comment),
.ai-markdown :deep(.hljs-quote) { color: #7f848e; font-style: italic; }
.ai-markdown :deep(.hljs-keyword),
.ai-markdown :deep(.hljs-selector-tag),
.ai-markdown :deep(.hljs-section) { color: #c678dd; }
.ai-markdown :deep(.hljs-string),
.ai-markdown :deep(.hljs-regexp),
.ai-markdown :deep(.hljs-addition) { color: #98c379; }
.ai-markdown :deep(.hljs-number),
.ai-markdown :deep(.hljs-attr),
.ai-markdown :deep(.hljs-attribute),
.ai-markdown :deep(.hljs-literal) { color: #d19a66; }
.ai-markdown :deep(.hljs-title),
.ai-markdown :deep(.hljs-name),
.ai-markdown :deep(.hljs-selector-id),
.ai-markdown :deep(.hljs-selector-class) { color: #61afef; }
.ai-markdown :deep(.hljs-variable),
.ai-markdown :deep(.hljs-template-variable),
.ai-markdown :deep(.hljs-tag),
.ai-markdown :deep(.hljs-deletion) { color: #e06c75; }
.ai-markdown :deep(.hljs-built_in),
.ai-markdown :deep(.hljs-type),
.ai-markdown :deep(.hljs-symbol) { color: #e5c07b; }
.ai-markdown :deep(.hljs-meta) { color: #56b6c2; }
.ai-markdown :deep(.hljs-emphasis) { font-style: italic; }
.ai-markdown :deep(.hljs-strong) { font-weight: 700; }
</style>
