<script setup lang="ts">
import { computed, defineAsyncComponent, ref, watch } from 'vue'
import { Download, ExternalLink, FileWarning, Copy, RefreshCw, X } from 'lucide-vue-next'
import { NButton, NModal, NSpin } from 'naive-ui'
import copy from 'copy-to-clipboard'
import { toast } from 'vue-sonner'
import DOMPurify from 'dompurify'
import MarkdownIt from 'markdown-it'
import { fetchPreviewText, previewUrlApi } from '@/api/file'
import type { SysFile } from '@/api/file'
import { t } from '@/i18n'
import { previewModeOf } from '@/utils/file'

const DocxPreview = defineAsyncComponent(() => import('./DocxPreview.vue'))
const ExcelPreview = defineAsyncComponent(() => import('./ExcelPreview.vue'))
const PptxPreview = defineAsyncComponent(() => import('./PptxPreview.vue'))

const props = defineProps<{ file: SysFile | null; canDownload: boolean }>()
const emit = defineEmits<{ close: []; download: [file: SysFile] }>()

const md = new MarkdownIt({ html: false, linkify: true, breaks: true })

const url = ref('')
const loading = ref(false)
const loadFailed = ref(false)
const renderFailed = ref(false)
const frameLoading = ref(false)
const officeLoading = ref(false)
const text = ref('')
const textError = ref<'' | 'tooLarge' | 'fetch'>('')
let requestId = 0

const mode = computed(() => previewModeOf(props.file?.ext))
const isOffice = computed(() => mode.value === 'docx' || mode.value === 'xlsx' || mode.value === 'pptx')
const isText = computed(() => mode.value === 'text' || mode.value === 'markdown')
const textLoading = computed(() => isText.value && !text.value && !textError.value)
const markdownHtml = computed(() => (
  mode.value === 'markdown' && text.value ? DOMPurify.sanitize(md.render(text.value)) : ''
))

watch(() => props.file, (file) => {
  if (file) void load(file)
  else reset()
})

function reset(): void {
  requestId += 1
  url.value = ''
  loading.value = false
  loadFailed.value = false
  renderFailed.value = false
  frameLoading.value = false
  officeLoading.value = false
  text.value = ''
  textError.value = ''
}

async function load(file: SysFile): Promise<void> {
  reset()
  const current = requestId
  loading.value = true
  try {
    const signed = await previewUrlApi(file.id)
    if (current !== requestId) return
    url.value = signed
  } catch {
    if (current === requestId) {
      loadFailed.value = true
      loading.value = false
    }
    return
  }
  loading.value = false
  if (isOffice.value) officeLoading.value = true
  if (mode.value === 'pdf') frameLoading.value = true
  if (!isText.value) return
  try {
    const content = await fetchPreviewText(url.value)
    if (current === requestId) text.value = content
  } catch (error) {
    if (current === requestId) {
      textError.value = (error as Error).message === 'previewTooLarge' ? 'tooLarge' : 'fetch'
    }
  }
}

function close(): void {
  emit('close')
}

function download(): void {
  if (props.file) emit('download', props.file)
}

async function copyText(): Promise<void> {
  if (!text.value) return
  const copied = await copy(text.value)
  if (copied) {
    toast.success(t('filePage.copySuccess'))
  } else {
    toast.error(t('filePage.copyFailed'))
  }
}

function openWindow(): void {
  if (url.value) window.open(url.value, '_blank', 'noopener')
}
</script>

<template>
  <NModal
    :show="Boolean(file)"
    preset="card"
    :title="file?.originalName || t('filePage.preview')"
    style="width: 92vw; max-width: 1100px"
    @update:show="(value: boolean) => { if (!value) close() }"
  >
    <div class="relative h-[72vh] min-h-72 w-full overflow-hidden rounded-lg border border-base-300 bg-base-200/40">
      <div v-if="loading || loadFailed" class="flex h-full flex-col items-center justify-center gap-3 px-6 text-center">
        <NSpin v-if="loading" size="medium" />
        <FileWarning v-else :size="30" class="opacity-50" />
        <p class="text-sm opacity-70">
          {{ loading ? t('filePage.previewLoading') : t('filePage.previewFailed') }}
        </p>
        <NButton v-if="loadFailed && file" size="small" @click="load(file)">
          <template #icon><RefreshCw :size="15" /></template>
          {{ t('common.refresh') }}
        </NButton>
      </div>

      <template v-else-if="url">
        <img
          v-if="mode === 'image'"
          :src="url"
          :alt="file?.originalName"
          class="h-full w-full object-contain"
          @error="renderFailed = true"
        />
        <div v-else-if="mode === 'video'" class="flex h-full items-center justify-center bg-black">
          <video :src="url" controls class="max-h-full max-w-full" @error="renderFailed = true" />
        </div>
        <div v-else-if="mode === 'audio'" class="flex h-full items-center justify-center px-6">
          <audio :src="url" controls class="w-full max-w-xl" @error="renderFailed = true" />
        </div>
        <iframe
          v-else-if="mode === 'pdf'"
          :src="url"
          :title="file?.originalName"
          class="h-full w-full border-0 bg-white"
          @load="frameLoading = false"
        />
        <div v-else-if="isText" class="h-full overflow-auto bg-base-100 p-5">
          <div v-if="textLoading" class="flex h-full items-center justify-center gap-3 text-sm opacity-70">
            <NSpin size="small" />
            <span>{{ t('filePage.previewLoading') }}</span>
          </div>
          <div v-else-if="textError" class="flex h-full flex-col items-center justify-center gap-3 px-6 text-center">
            <FileWarning :size="30" class="opacity-50" />
            <p class="text-sm opacity-70">
              {{ textError === 'tooLarge' ? t('filePage.previewTextTooLarge') : t('filePage.previewFailed') }}
            </p>
          </div>
          <article
            v-else-if="mode === 'markdown'"
            class="markdown-body mx-auto max-w-3xl"
            v-html="markdownHtml"
          />
          <pre
            v-else
            class="whitespace-pre-wrap break-words font-mono text-xs leading-relaxed"
          >{{ text }}</pre>
        </div>
        <div v-else-if="isOffice" class="h-full bg-white">
          <DocxPreview v-if="mode === 'docx'" :src="url" @rendered="officeLoading = false" @error="renderFailed = true" />
          <ExcelPreview v-else-if="mode === 'xlsx'" :src="url" @rendered="officeLoading = false" @error="renderFailed = true" />
          <PptxPreview v-else :src="url" @rendered="officeLoading = false" @error="renderFailed = true" />
        </div>

        <div
          v-if="renderFailed"
          class="absolute inset-0 flex flex-col items-center justify-center gap-3 bg-base-100/95 px-6 text-center"
        >
          <FileWarning :size="30" class="opacity-50" />
          <p class="text-sm opacity-70">{{ t('filePage.previewRenderFailed') }}</p>
        </div>
        <div
          v-else-if="officeLoading || frameLoading"
          class="absolute inset-0 flex items-center justify-center bg-base-100/60"
        >
          <NSpin size="medium" />
        </div>
      </template>

      <div v-else class="flex h-full items-center justify-center px-6 text-center text-sm opacity-70">
        {{ t('filePage.previewFailed') }}
      </div>
    </div>

    <template #footer>
      <div class="flex flex-wrap items-center justify-end gap-2">
        <NButton v-if="isText && text && !textError" @click="copyText">
          <template #icon><Copy :size="16" /></template>
          {{ t('filePage.copyText') }}
        </NButton>
        <NButton v-if="canDownload && file" @click="download">
          <template #icon><Download :size="16" /></template>
          {{ t('filePage.download') }}
        </NButton>
        <NButton :disabled="!url" @click="openWindow">
          <template #icon><ExternalLink :size="16" /></template>
          {{ t('filePage.previewOpenWindow') }}
        </NButton>
        <NButton type="primary" @click="close">
          <template #icon><X :size="16" /></template>
          {{ t('common.close') }}
        </NButton>
      </div>
    </template>
  </NModal>
</template>

<style scoped>
.markdown-body {
  font-size: 0.875rem;
  line-height: 1.7;
  color: var(--n-text-color, inherit);
}
.markdown-body :deep(h1),
.markdown-body :deep(h2),
.markdown-body :deep(h3),
.markdown-body :deep(h4) {
  margin: 1.2em 0 0.6em;
  font-weight: 600;
  line-height: 1.35;
}
.markdown-body :deep(h1) { font-size: 1.5rem; }
.markdown-body :deep(h2) { font-size: 1.25rem; }
.markdown-body :deep(h3) { font-size: 1.1rem; }
.markdown-body :deep(p),
.markdown-body :deep(ul),
.markdown-body :deep(ol),
.markdown-body :deep(blockquote),
.markdown-body :deep(pre),
.markdown-body :deep(table) {
  margin: 0.6em 0;
}
.markdown-body :deep(ul) { padding-left: 1.4em; list-style: disc; }
.markdown-body :deep(ol) { padding-left: 1.4em; list-style: decimal; }
.markdown-body :deep(a) { color: var(--n-color-target, #6366f1); text-decoration: underline; }
.markdown-body :deep(code) {
  padding: 0.1em 0.35em;
  border-radius: 0.25rem;
  background: rgb(127 127 127 / 0.15);
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 0.85em;
}
.markdown-body :deep(pre) {
  overflow-x: auto;
  padding: 0.8em 1em;
  border-radius: 0.5rem;
  background: rgb(127 127 127 / 0.12);
}
.markdown-body :deep(pre code) { padding: 0; background: transparent; }
.markdown-body :deep(blockquote) {
  padding-left: 0.9em;
  border-left: 3px solid rgb(127 127 127 / 0.35);
  opacity: 0.85;
}
.markdown-body :deep(table) { width: 100%; border-collapse: collapse; }
.markdown-body :deep(th),
.markdown-body :deep(td) {
  padding: 0.4em 0.6em;
  border: 1px solid rgb(127 127 127 / 0.3);
  text-align: left;
}
.markdown-body :deep(img) { max-width: 100%; height: auto; }
.markdown-body :deep(hr) { margin: 1.2em 0; border-color: rgb(127 127 127 / 0.3); }
</style>
