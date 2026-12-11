<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { CircleAlert, CircleCheck, FileUp, Loader2, X } from 'lucide-vue-next'
import { NButton, NModal, NUpload, NUploadDragger } from 'naive-ui'
import type { UploadCustomRequestOptions, UploadFileInfo } from 'naive-ui'
import { fileConfigApi, uploadFileApi } from '@/api/file'
import type { FileUploadConfig } from '@/api/file'
import { t } from '@/i18n'
import { fileExtOf, formatFileSize, isUploadExtAllowed } from '@/utils/file'

const DEFAULT_MAX_SIZE = 50 * 1024 * 1024
const MAX_CONCURRENT = 3
const MAX_NOTICES = 20

interface UploadNotice {
  id: number
  tone: 'success' | 'error'
  text: string
}

const props = defineProps<{ show: boolean }>()
const emit = defineEmits<{ 'update:show': [value: boolean]; uploaded: [] }>()

const config = ref<FileUploadConfig>({ maxSize: DEFAULT_MAX_SIZE, allowedExts: [] })
const sessionKey = ref(0)
const activeCount = ref(0)
const queuedCount = ref(0)
const notices = ref<UploadNotice[]>([])
const noticeBox = ref<HTMLElement | null>(null)
let noticeId = 0
const aborts = new Map<string | number, AbortController>()
const queue: Array<() => void> = []
let batchOpen = false
let batchTotal = 0
let batchDone = 0
let batchSuccess = 0
let batchFailed = 0
let finishScheduled = false

const busy = computed(() => activeCount.value > 0 || queuedCount.value > 0)
const supportHint = computed(() => t('filePage.uploadSupport', {
  size: formatFileSize(config.value.maxSize),
}))
const typesHint = computed(() => (
  config.value.allowedExts.length
    ? t('filePage.uploadTypes', { exts: config.value.allowedExts.join(', ') })
    : ''
))

function notify(tone: UploadNotice['tone'], text: string): void {
  notices.value.push({ id: ++noticeId, tone, text })
  if (notices.value.length > MAX_NOTICES) notices.value.shift()
}

watch(() => notices.value.length, async () => {
  await nextTick()
  if (noticeBox.value) noticeBox.value.scrollTop = noticeBox.value.scrollHeight
})

watch(() => props.show, (visible) => {
  if (!visible) return
  sessionKey.value += 1
  notices.value = []
  resetBatch()
  void loadConfig()
})

async function loadConfig(): Promise<void> {
  try {
    config.value = await fileConfigApi()
  } catch {
    // 保留最近一次配置；上传接口仍以服务端校验为准
  }
}

function beforeUpload(data: { file: UploadFileInfo }): boolean {
  const raw = data.file.file
  if (!raw) return false
  const ext = fileExtOf(raw.name)
  if (!isUploadExtAllowed(ext, config.value.allowedExts)) {
    notify('error', t('filePage.uploadTypeNotAllowed', { name: raw.name, ext: ext || '-' }))
    countRejected()
    return false
  }
  if (raw.size > config.value.maxSize) {
    notify('error', t('filePage.uploadTooLarge', {
      name: raw.name,
      size: formatFileSize(config.value.maxSize),
    }))
    countRejected()
    return false
  }
  return true
}

function enqueue(options: UploadCustomRequestOptions): void {
  beginBatch()
  batchTotal += 1
  const controller = new AbortController()
  aborts.set(options.file.id, controller)
  const run = () => {
    if (controller.signal.aborted) {
      batchTotal -= 1
      scheduleFinish()
      return
    }
    activeCount.value += 1
    void perform(options, controller).finally(() => {
      activeCount.value -= 1
      aborts.delete(options.file.id)
      const next = queue.shift()
      if (next) {
        queuedCount.value -= 1
        next()
      }
      scheduleFinish()
    })
  }
  if (queue.length === 0 && activeCount.value < MAX_CONCURRENT) {
    run()
  } else {
    queue.push(run)
    queuedCount.value += 1
  }
}

async function perform(options: UploadCustomRequestOptions, controller: AbortController): Promise<void> {
  const raw = options.file.file
  if (!raw) {
    options.onError()
    batchFailed += 1
    batchDone += 1
    return
  }
  try {
    await uploadFileApi(raw, {
      signal: controller.signal,
      onProgress: (percent) => options.onProgress({ percent }),
    })
    options.onProgress({ percent: 100 })
    options.onFinish()
    batchSuccess += 1
    batchDone += 1
  } catch (error) {
    if (controller.signal.aborted) {
      batchTotal -= 1
      return
    }
    options.onError()
    batchFailed += 1
    batchDone += 1
    notify('error', t('filePage.uploadItemFailed', {
      name: raw.name,
      reason: (error as Error)?.message || t('error.requestFailed'),
    }))
  }
}

function handleRemove(data: { file: UploadFileInfo }): void {
  const controller = aborts.get(data.file.id)
  if (!controller) return
  controller.abort()
  aborts.delete(data.file.id)
}

/** 客户端预校验拒绝的文件同样计入批次失败数。 */
function countRejected(): void {
  beginBatch()
  batchTotal += 1
  batchFailed += 1
  batchDone += 1
  scheduleFinish()
}

/** 同一次选择里的校验与入队都发生在同一轮事件循环，合并后再判断批次是否结束。 */
function scheduleFinish(): void {
  if (finishScheduled) return
  finishScheduled = true
  window.setTimeout(() => {
    finishScheduled = false
    finishIfDone()
  }, 0)
}

function beginBatch(): void {
  if (batchOpen) return
  batchOpen = true
  batchTotal = 0
  batchDone = 0
  batchSuccess = 0
  batchFailed = 0
}

function resetBatch(): void {
  batchOpen = false
  batchTotal = 0
  batchDone = 0
  batchSuccess = 0
  batchFailed = 0
}

function finishIfDone(): void {
  if (!batchOpen || busy.value || batchDone < batchTotal) return
  batchOpen = false
  const success = batchSuccess
  const failed = batchFailed
  if (success > 0) emit('uploaded')
  if (success + failed > 0) {
    notify(
      failed > 0 ? 'error' : 'success',
      t('filePage.uploadFinishSummary', { success, failed }),
    )
  }
}

function close(): void {
  if (busy.value) return
  emit('update:show', false)
}
</script>

<template>
  <NModal
    :show="show"
    preset="card"
    :title="t('filePage.uploadTitle')"
    :closable="!busy"
    :mask-closable="!busy"
    style="width: 640px; max-width: 92vw"
    @update:show="(value: boolean) => { if (!value) close() }"
  >
    <div class="flex max-h-[60vh] flex-col gap-3 overflow-y-auto pr-1">
      <NUpload
        :key="sessionKey"
        multiple
        :show-file-list="true"
        :custom-request="enqueue"
        :on-before-upload="beforeUpload"
        :on-remove="handleRemove"
      >
        <NUploadDragger>
          <div class="flex flex-col items-center justify-center gap-2 py-5">
            <FileUp :size="38" class="opacity-60" />
            <p class="text-sm font-medium">{{ t('filePage.uploadHint') }}</p>
            <p class="text-xs opacity-60">{{ supportHint }}</p>
            <p v-if="typesHint" class="break-all text-center text-xs opacity-50">{{ typesHint }}</p>
          </div>
        </NUploadDragger>
      </NUpload>
      <p v-if="busy" class="flex items-center gap-2 text-xs opacity-60">
        <Loader2 :size="14" class="animate-spin" />
        {{ t('filePage.uploadBusyHint') }}
      </p>
    </div>

    <template #footer>
      <div class="flex w-full items-end justify-between gap-3">
        <div
          ref="noticeBox"
          class="max-h-28 min-w-0 flex-1 overflow-y-auto"
          role="status"
          aria-live="polite"
        >
          <p
            v-for="notice in notices"
            :key="notice.id"
            class="flex items-start gap-2 py-0.5 text-xs leading-relaxed"
            :class="notice.tone === 'error' ? 'text-error' : 'text-success'"
          >
            <component
              :is="notice.tone === 'error' ? CircleAlert : CircleCheck"
              :size="14"
              class="mt-0.5 shrink-0"
            />
            <span class="min-w-0 break-words text-left">{{ notice.text }}</span>
          </p>
        </div>
        <NButton class="shrink-0" :disabled="busy" @click="close">
          <template #icon><X :size="16" /></template>
          {{ t('common.close') }}
        </NButton>
      </div>
    </template>
  </NModal>
</template>
