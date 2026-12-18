<script setup lang="ts">
import { computed, h, ref, watch } from 'vue'
import { toast } from 'vue-sonner'
import { Download, RefreshCw, Upload } from 'lucide-vue-next'
import { NButton, NDataTable, NModal, NTag, NUpload } from 'naive-ui'
import type { DataTableColumns, UploadFileInfo } from 'naive-ui'
import { MAX_EXCEL_IMPORT_BYTES } from '@/api/excel'
import type { ExcelImportResult } from '@/api/excel'
import { t } from '@/i18n'
import { readExportError, saveBlob } from '@/utils/audit-log'

interface ErrorRow {
  key: number
  rowNumber: number
  reason: string
}

const props = defineProps<{
  show: boolean
  title: string
  templateName: string
  rules: string[]
  downloadTemplate: () => Promise<Blob>
  importFile: (file: File) => Promise<ExcelImportResult>
}>()

const emit = defineEmits<{
  (e: 'update:show', value: boolean): void
  (e: 'imported', result: ExcelImportResult): void
}>()

const files = ref<UploadFileInfo[]>([])
const importing = ref(false)
const downloadingTemplate = ref(false)
const result = ref<ExcelImportResult | null>(null)
const importError = ref('')

const errorRows = computed<ErrorRow[]>(() =>
  (result.value?.errors ?? []).map((item, index) => ({ key: index, rowNumber: item.rowNumber, reason: item.reason })),
)

const errorColumns = computed<DataTableColumns<ErrorRow>>(() => [
  { title: t('excel.rowNumber'), key: 'rowNumber', width: 72 },
  {
    title: t('excel.reason'),
    key: 'reason',
    render: (row) => h('span', { class: 'break-words' }, row.reason),
  },
])

watch(() => props.show, (visible) => {
  if (!visible) return
  files.value = []
  result.value = null
  importError.value = ''
})

function validateFile(raw: File): boolean {
  if (!raw.name.toLowerCase().endsWith('.xlsx')) {
    toast.error(t('excel.fileTypeInvalid'))
    return false
  }
  if (raw.size === 0) {
    toast.error(t('excel.fileEmpty'))
    return false
  }
  if (raw.size > MAX_EXCEL_IMPORT_BYTES) {
    toast.error(t('excel.fileTooLarge'))
    return false
  }
  return true
}

function onFileListChange(list: UploadFileInfo[]): void {
  const newest = list[list.length - 1]
  if (!newest) {
    files.value = []
    return
  }
  const raw = newest.file
  if (!raw || !validateFile(raw)) {
    files.value = []
    return
  }
  files.value = [newest]
  result.value = null
  importError.value = ''
}

async function download(): Promise<void> {
  if (downloadingTemplate.value) return
  downloadingTemplate.value = true
  try {
    const blob = await props.downloadTemplate()
    const error = await readExportError(blob)
    if (error !== null) throw new Error(error || t('excel.templateFailed'))
    saveBlob(blob, props.templateName)
    toast.success(t('excel.templateSuccess'))
  } catch (error) {
    toast.error((error as Error)?.message || t('excel.templateFailed'))
  } finally {
    downloadingTemplate.value = false
  }
}

async function startImport(): Promise<void> {
  if (importing.value) return
  const raw = files.value[0]?.file
  if (!raw) {
    toast.error(t('excel.selectFileFirst'))
    return
  }
  importing.value = true
  importError.value = ''
  result.value = null
  try {
    const res = await props.importFile(raw)
    result.value = res
    if (res.failureCount > 0) {
      toast.error(t('excel.importHasErrors', { count: res.failureCount }))
      return
    }
    toast.success(t('excel.importSuccess', { count: res.successCount }))
    emit('imported', res)
  } catch (error) {
    importError.value = (error as Error)?.message || t('excel.importFailed')
  } finally {
    importing.value = false
  }
}

function close(): void {
  if (importing.value) return
  emit('update:show', false)
}

function onShowChange(value: boolean): void {
  if (!value) close()
}
</script>

<template>
  <NModal
    :show="show"
    preset="card"
    :title="title"
    :closable="!importing"
    :mask-closable="!importing"
    style="width: 640px; max-width: 92vw"
    @update:show="onShowChange"
  >
    <div class="flex flex-col gap-4">
      <div class="flex flex-wrap items-start justify-between gap-3">
        <ul class="min-w-0 flex-1 list-disc space-y-1 pl-5 text-xs opacity-70">
          <li v-for="rule in rules" :key="rule" class="break-words">{{ rule }}</li>
        </ul>
        <NButton type="primary" size="small" :disabled="importing || downloadingTemplate" @click="download">
          <template #icon>
            <RefreshCw v-if="downloadingTemplate" :size="16" class="animate-spin" />
            <Download v-else :size="16" />
          </template>
          {{ t('excel.downloadTemplate') }}
        </NButton>
      </div>

      <NUpload
        :file-list="files"
        accept=".xlsx"
        :max="1"
        :default-upload="false"
        :disabled="importing"
        @update:file-list="onFileListChange"
      >
        <NButton type="primary" size="small" :disabled="importing">
          <template #icon><Upload :size="16" /></template>
          {{ t('excel.chooseFile') }}
        </NButton>
      </NUpload>

      <div v-if="result" class="flex flex-col gap-2">
        <div class="flex flex-wrap items-center gap-2">
          <NTag size="small" :bordered="false">{{ t('excel.resultTotal', { count: result.total }) }}</NTag>
          <NTag size="small" :bordered="false" type="success">
            {{ t('excel.resultSuccess', { count: result.successCount }) }}
          </NTag>
          <NTag size="small" :bordered="false" :type="result.failureCount > 0 ? 'error' : 'default'">
            {{ t('excel.resultFailure', { count: result.failureCount }) }}
          </NTag>
        </div>
        <NDataTable
          v-if="errorRows.length"
          size="small"
          :bordered="false"
          :data="errorRows"
          :columns="errorColumns"
          :max-height="200"
          :row-key="(row: ErrorRow) => row.key"
        />
      </div>

      <p v-if="importError" class="break-words text-sm text-[var(--n-error-color)]">{{ importError }}</p>
    </div>

    <template #footer>
      <div class="flex w-full items-center justify-end gap-2">
        <NButton size="small" :disabled="importing" @click="close">
          {{ t('common.close') }}
        </NButton>
        <NButton type="primary" size="small" :disabled="importing || !files.length" @click="startImport">
          <template #icon>
            <RefreshCw v-if="importing" :size="16" class="animate-spin" />
            <Upload v-else :size="16" />
          </template>
          {{ t('excel.startImport') }}
        </NButton>
      </div>
    </template>
  </NModal>
</template>
