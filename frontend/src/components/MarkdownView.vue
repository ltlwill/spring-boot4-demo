<script setup lang="ts">
import { computed, onBeforeUnmount, shallowRef, watch } from 'vue'
import DOMPurify from 'dompurify'
import copy from 'copy-to-clipboard'
import { toast } from 'vue-sonner'
import { renderMarkdown } from '@/utils/markdown'
import { t } from '@/i18n'

const props = defineProps<{
  content: string
  streaming?: boolean
}>()

const copyLabel = computed(() => t('aiChat.copyCode'))
const html = shallowRef('')
let timer: number | null = null
let copiedTimer: number | null = null
let copiedButton: HTMLElement | null = null

function render(): void {
  html.value = DOMPurify.sanitize(renderMarkdown(props.content, copyLabel.value))
}

function clearTimer(): void {
  if (timer !== null) {
    window.clearTimeout(timer)
    timer = null
  }
}

function resetCopied(): void {
  if (copiedTimer !== null) {
    window.clearTimeout(copiedTimer)
    copiedTimer = null
  }
  copiedButton?.classList.remove('is-copied')
  copiedButton = null
}

function markCopied(button: HTMLElement): void {
  resetCopied()
  copiedButton = button
  button.classList.add('is-copied')
  copiedTimer = window.setTimeout(resetCopied, 2000)
}

async function onClick(event: MouseEvent): Promise<void> {
  const button = (event.target as HTMLElement | null)?.closest<HTMLElement>('[data-copy-code]')
  if (!button) return
  const code = button.closest('.ai-code')?.querySelector('pre code')?.textContent ?? ''
  const copied = await copy(code.replace(/\n$/, ''))
  if (!copied) {
    toast.error(t('aiChat.copyFailed'))
    return
  }
  markCopied(button)
  toast.success(t('aiChat.copied'))
}

watch(
  () => [props.content, copyLabel.value] as const,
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

onBeforeUnmount(() => {
  clearTimer()
  resetCopied()
})
</script>

<template>
  <div class="ai-markdown" v-html="html" @click="onClick" />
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

.ai-markdown :deep(.ai-code) {
  margin: 0.7em 0;
  overflow: hidden;
  border-radius: 0.55rem;
  background: #282c34;
}

.ai-markdown :deep(.ai-code pre) {
  margin: 0;
  border-radius: 0;
  background: transparent;
}

.ai-markdown :deep(.ai-code__bar) {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem;
  padding: 0.2rem 0.4rem 0.2rem 0.8rem;
  background: rgba(255, 255, 255, 0.06);
  color: #9da5b4;
  font-size: 0.75em;
  line-height: 1.5;
}

.ai-markdown :deep(.ai-code__lang) {
  letter-spacing: 0.02em;
}

.ai-markdown :deep(.ai-code__copy) {
  display: inline-flex;
  align-items: center;
  padding: 0.2rem;
  border: none;
  border-radius: 0.35rem;
  background: transparent;
  color: inherit;
  cursor: pointer;
}

.ai-markdown :deep(.ai-code__copy:hover) {
  background: rgba(255, 255, 255, 0.12);
  color: #e5e9f0;
}

.ai-markdown :deep(.ai-code__copy:focus-visible) {
  outline: 1px solid currentColor;
}

.ai-markdown :deep(.ai-code__icon) {
  width: 0.95em;
  height: 0.95em;
}

.ai-markdown :deep(.ai-code__icon--check) {
  display: none;
}

.ai-markdown :deep(.ai-code__copy.is-copied .ai-code__icon--check) {
  display: block;
}

.ai-markdown :deep(.ai-code__copy.is-copied .ai-code__icon:not(.ai-code__icon--check)) {
  display: none;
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
