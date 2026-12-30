<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue'
import { toast } from 'vue-sonner'
import dayjs from 'dayjs'
import {
  Download,
  Eye,
  File as FileIcon,
  FileArchive,
  FileAudio,
  FileImage,
  FileSpreadsheet,
  FileText,
  FileVideo,
  Pencil,
  Presentation,
  RefreshCw,
  RotateCcw,
  Save,
  Search,
  Trash2,
  Upload,
  X,
} from 'lucide-vue-next'
import {
  NButton,
  NCard,
  NDataTable,
  NForm,
  NFormItem,
  NInput,
  NModal,
  NPopconfirm,
} from 'naive-ui'
import type { DataTableColumns, DataTableRowKey, PaginationProps } from 'naive-ui'
import {
  batchDeleteFilesApi,
  deleteFileApi,
  downloadFileApi,
  pageFilesApi,
  renameFileApi,
} from '@/api/file'
import type { SysFile } from '@/api/file'
import { usePageAccess } from '@/composables/usePageAccess'
import { useMenuIcon } from '@/composables/useMenuIcon'
import { t } from '@/i18n'
import {
  composeFileName,
  fileNameProblem,
  fileKindOf,
  formatFileSize,
  isPreviewable,
  splitFileName,
} from '@/utils/file'
import type { FileKind } from '@/utils/file'
import FileUploadDialog from './components/FileUploadDialog.vue'
import FilePreviewDialog from './components/FilePreviewDialog.vue'

const { store, ensureAccess, ensureMutationAccess } = usePageAccess('file:list')
const pageIcon = useMenuIcon()
const loading = ref(false)
const deletingId = ref<number | null>(null)
const rowBusy = ref<number | null>(null)
const batchDeleting = ref(false)
const selectedIds = ref<number[]>([])
const uploadVisible = ref(false)
const previewTarget = ref<SysFile | null>(null)
const tableData = ref<SysFile[]>([])
const total = ref(0)
const pageQuery = reactive({ current: 1, size: 10 })
const filters = reactive({ originalName: '', ext: '', bizType: '', bizId: '' })
const hasFilters = computed(() => Boolean(
  filters.originalName.trim() || filters.ext.trim() || filters.bizType.trim() || filters.bizId.trim(),
))
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageQuery.size)))

const renameVisible = ref(false)
const renameTarget = ref<SysFile | null>(null)
const renameBase = ref('')
const renameAttempted = ref(false)
const renaming = ref(false)
const renameProblem = computed(() => fileNameProblem(renameBase.value, renameTarget.value?.ext ?? ''))
const renameFeedback = computed(() => (
  renameAttempted.value && renameProblem.value ? t('filePage.nameInvalid') : ''
))

const KIND_ICONS: Record<FileKind, typeof FileIcon> = {
  image: FileImage,
  video: FileVideo,
  audio: FileAudio,
  archive: FileArchive,
  doc: FileText,
  sheet: FileSpreadsheet,
  slide: Presentation,
  pdf: FileText,
  text: FileText,
  other: FileIcon,
}

const KIND_TONES: Record<FileKind, string> = {
  image: 'text-emerald-500',
  video: 'text-violet-500',
  audio: 'text-amber-500',
  archive: 'text-orange-500',
  doc: 'text-sky-500',
  sheet: 'text-green-600',
  slide: 'text-orange-600',
  pdf: 'text-red-500',
  text: 'text-slate-500',
  other: 'text-base-content/50',
}

const pagination = computed<PaginationProps>(() => ({
  page: pageQuery.current,
  pageSize: pageQuery.size,
  itemCount: total.value,
  showSizePicker: true,
  pageSizes: [10, 20, 50, 100],
  prefix: () => t('filePage.total', { total: total.value }),
}))

function formatTime(value?: string): string {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm:ss') : '-'
}

function kindIcon(ext?: string | null) {
  return KIND_ICONS[fileKindOf(ext)]
}

function kindTone(ext?: string | null): string {
  return KIND_TONES[fileKindOf(ext)]
}

const columns = computed<DataTableColumns<SysFile>>(() => {
  const busy = loading.value || deletingId.value !== null || rowBusy.value !== null || batchDeleting.value
  const actions: DataTableColumns<SysFile>[number] = {
    title: t('filePage.actions'),
    key: 'actions',
    width: 340,
    fixed: 'right',
    render: (row) => {
      const itemBusy = deletingId.value === row.id || rowBusy.value === row.id
      const buttons = []
      if (isPreviewable(row.ext)) {
        buttons.push(
          h(
            NButton,
            {
              size: 'tiny',
              type: 'primary',
              disabled: busy && !itemBusy,
              onClick: () => { void previewFile(row) },
            },
            { icon: () => h(Eye, { size: 14 }), default: () => t('filePage.preview') },
          ),
        )
      }
      if (store.hasPermission('file:download')) {
        buttons.push(
          h(
            NButton,
            {
              size: 'tiny',
              type: 'primary',
              disabled: busy && !itemBusy,
              onClick: () => { void downloadFile(row) },
            },
            { icon: () => h(Download, { size: 14 }), default: () => t('filePage.download') },
          ),
        )
      }
      if (store.hasPermission('file:update')) {
        buttons.push(
          h(
            NButton,
            {
              size: 'tiny',
              type: 'primary',
              disabled: busy && !itemBusy,
              onClick: () => openRename(row),
            },
            { icon: () => h(Pencil, { size: 14 }), default: () => t('filePage.rename') },
          ),
        )
      }
      if (store.hasPermission('file:delete')) {
        buttons.push(
          h(
            NPopconfirm,
            { onPositiveClick: () => { void removeFile(row) }, positiveButtonProps: { type: 'error' } },
            {
              trigger: () => h(
                NButton,
                {
                  size: 'tiny',
                  type: 'primary',
                  disabled: busy && !itemBusy,
                },
                {
                  icon: () => h(deletingId.value === row.id ? RefreshCw : Trash2, {
                    size: 14,
                    class: deletingId.value === row.id ? 'animate-spin' : '',
                  }),
                  default: () => t('common.delete'),
                },
              ),
              default: () => t('filePage.deleteConfirm', { name: row.originalName }),
            },
          ),
        )
      }
      return h('div', { class: 'flex items-center gap-1 whitespace-nowrap' }, buttons)
    },
  }
  return [
    {
      type: 'selection',
      width: 44,
      fixed: 'left',
    },
    {
      title: t('filePage.fileName'),
      key: 'originalName',
      width: 280,
      fixed: 'left',
      render: (row) => h('div', { class: 'flex min-w-0 items-center gap-2' }, [
        h(kindIcon(row.ext), { size: 18, class: `shrink-0 ${kindTone(row.ext)}` }),
        h('span', { class: 'break-words font-medium', title: row.originalName }, row.originalName),
      ]),
    },
    {
      title: t('filePage.ext'),
      key: 'ext',
      width: 76,
      render: (row) => h(
        'span',
        { class: 'text-xs uppercase opacity-70' },
        row.ext || '-',
      ),
    },
    {
      title: t('filePage.size'),
      key: 'size',
      width: 92,
      render: (row) => formatFileSize(row.size),
    },
    {
      title: t('filePage.biz'),
      key: 'bizType',
      minWidth: 140,
      render: (row) => {
        if (!row.bizType && !row.bizId) {
          return h('span', { class: 'text-xs opacity-40' }, t('common.none'))
        }
        return h('div', { class: 'flex flex-col gap-0.5 text-xs' }, [
          row.bizType ? h('span', { class: 'break-all' }, row.bizType) : null,
          row.bizId ? h('code', { class: 'break-all opacity-60' }, row.bizId) : null,
        ])
      },
    },
    {
      title: t('filePage.createdAt'),
      key: 'createTime',
      width: 150,
      render: (row) => formatTime(row.createTime),
    },
    actions,
  ]
})

const tableScrollX = computed(() =>
  columns.value.reduce((sum, column) => {
    if (typeof column.width === 'number') return sum + column.width
    if (typeof column.minWidth === 'number') return sum + column.minWidth
    return sum
  }, 0),
)

async function loadData(force = true): Promise<void> {
  if (loading.value) return
  loading.value = true
  try {
    if (!await ensureAccess('file:list', force)) return
    const res = await pageFilesApi({
      ...pageQuery,
      ...(filters.originalName.trim() ? { originalName: filters.originalName.trim() } : {}),
      ...(filters.ext.trim() ? { ext: filters.ext.trim() } : {}),
      ...(filters.bizType.trim() ? { bizType: filters.bizType.trim() } : {}),
      ...(filters.bizId.trim() ? { bizId: filters.bizId.trim() } : {}),
    })
    tableData.value = res.records ?? []
    total.value = res.total ?? 0
    const visibleIds = new Set(tableData.value.map((row) => row.id))
    selectedIds.value = selectedIds.value.filter((id) => visibleIds.has(id))
    if (pageQuery.current > totalPages.value) {
      pageQuery.current = totalPages.value
      loading.value = false
      await loadData(false)
    }
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    loading.value = false
  }
}

function search(): void {
  if (loading.value) return
  pageQuery.current = 1
  void loadData()
}

function resetFilters(): void {
  Object.assign(filters, { originalName: '', ext: '', bizType: '', bizId: '' })
  search()
}

function onPageChange(page: number): void {
  if (loading.value) return
  pageQuery.current = page
  void loadData()
}

function onPageSizeChange(size: number): void {
  if (loading.value) return
  pageQuery.size = size
  pageQuery.current = 1
  void loadData()
}

async function previewFile(row: SysFile): Promise<void> {
  if (rowBusy.value !== null) return
  previewTarget.value = row
}

function closePreview(): void {
  previewTarget.value = null
}

function onUploaded(): void {
  pageQuery.current = 1
  void loadData(false)
}

async function downloadFile(row: SysFile): Promise<void> {
  if (rowBusy.value !== null) return
  rowBusy.value = row.id
  try {
    if (!await ensureAccess('file:download', false)) return
    await downloadFileApi(row)
  } catch (error) {
    toast.error((error as Error)?.message || t('filePage.downloadFailed'))
  } finally {
    rowBusy.value = null
  }
}

function openRename(row: SysFile): void {
  if (!store.hasPermission('file:update')) return
  renameTarget.value = row
  renameBase.value = splitFileName(row.originalName, row.ext).base
  renameAttempted.value = false
  renameVisible.value = true
}

function closeRename(): void {
  if (!renaming.value) renameVisible.value = false
}

async function saveRename(): Promise<void> {
  const target = renameTarget.value
  if (!target || renaming.value) return
  renameAttempted.value = true
  if (renameProblem.value) return
  renaming.value = true
  try {
    if (!await ensureMutationAccess('file:update')) return
    await renameFileApi(target.id, composeFileName(renameBase.value, target.ext))
    renameVisible.value = false
    toast.success(t('filePage.renameSuccess'))
    if (await ensureAccess()) await loadData(false)
  } catch {
    // 保留草稿，便于修正业务校验
  } finally {
    renaming.value = false
  }
}

function onCheckedChange(keys: DataTableRowKey[]): void {
  selectedIds.value = keys.map(Number)
}

async function removeSelected(): Promise<void> {
  if (batchDeleting.value || selectedIds.value.length === 0) return
  const ids = [...selectedIds.value]
  batchDeleting.value = true
  try {
    if (!await ensureMutationAccess('file:delete')) return
    const removed = await batchDeleteFilesApi(ids)
    toast.success(t('filePage.batchDeleteSuccess', { count: removed }))
    selectedIds.value = []
    if (removed >= tableData.value.length && pageQuery.current > 1) pageQuery.current--
    if (await ensureAccess()) await loadData(false)
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    batchDeleting.value = false
  }
}

async function removeFile(row: SysFile): Promise<void> {
  if (deletingId.value !== null) return
  deletingId.value = row.id
  try {
    if (!await ensureMutationAccess('file:delete')) return
    await deleteFileApi(row.id)
    toast.success(t('filePage.deleteSuccess'))
    if (tableData.value.length === 1 && pageQuery.current > 1) pageQuery.current--
    if (await ensureAccess()) await loadData(false)
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    deletingId.value = null
  }
}

onMounted(() => {
  void loadData(false)
})
</script>

<template>
  <NCard size="small">
    <div class="flex flex-col gap-4">
      <div class="flex flex-wrap items-center justify-between gap-3">
        <h2 class="flex items-center gap-2 text-base font-semibold">
          <component :is="pageIcon" v-if="pageIcon" :size="18" />
          {{ t('filePage.list') }}
        </h2>
        <div class="flex flex-wrap items-center gap-2">
          <NButton
            v-permission="'file:upload'"
            type="primary"
            size="small"
            :disabled="loading"
            @click="uploadVisible = true"
          >
            <template #icon><Upload :size="16" /></template>
            {{ t('filePage.upload') }}
          </NButton>
          <NPopconfirm
            v-if="selectedIds.length > 0 && store.hasPermission('file:delete')"
            :positive-button-props="{ type: 'error' }"
            @positive-click="removeSelected"
          >
            <template #trigger>
              <NButton type="primary" size="small" :loading="batchDeleting" :disabled="loading">
                <template #icon><Trash2 :size="16" /></template>
                {{ t('filePage.batchDelete', { count: selectedIds.length }) }}
              </NButton>
            </template>
            {{ t('filePage.batchDeleteConfirm', { count: selectedIds.length }) }}
          </NPopconfirm>
          <NButton type="primary" size="small" :disabled="loading" @click="loadData()">
            <template #icon><RefreshCw :size="16" :class="{ 'animate-spin': loading }" /></template>
            {{ t('common.refresh') }}
          </NButton>
        </div>
      </div>

      <form class="flex flex-wrap items-center gap-3" @submit.prevent="search">
        <div class="w-full sm:w-44">
          <NInput
            v-model:value="filters.originalName"
            class="w-full"
            size="small"
            clearable
            :disabled="loading"
            :placeholder="t('filePage.fileNamePlaceholder')"
            :aria-label="t('filePage.fileName')"
          />
        </div>
        <div class="w-full sm:w-28">
          <NInput
            v-model:value="filters.ext"
            class="w-full"
            size="small"
            clearable
            :disabled="loading"
            :placeholder="t('filePage.extPlaceholder')"
            :aria-label="t('filePage.ext')"
          />
        </div>
        <div class="w-full sm:w-36">
          <NInput
            v-model:value="filters.bizType"
            class="w-full"
            size="small"
            clearable
            :disabled="loading"
            :placeholder="t('filePage.bizTypePlaceholder')"
            :aria-label="t('filePage.bizType')"
          />
        </div>
        <div class="w-full sm:w-32">
          <NInput
            v-model:value="filters.bizId"
            class="w-full"
            size="small"
            clearable
            :disabled="loading"
            :placeholder="t('filePage.bizIdPlaceholder')"
            :aria-label="t('filePage.bizId')"
          />
        </div>
        <NButton attr-type="submit" type="primary" size="small" :disabled="loading">
          <template #icon><Search :size="16" /></template>
          {{ t('common.search') }}
        </NButton>
        <NButton type="primary" size="small" :disabled="loading" @click="resetFilters">
          <template #icon><RotateCcw :size="16" /></template>
          {{ t('common.reset') }}
        </NButton>
      </form>

      <NDataTable
        remote
        size="small"
        :data="tableData"
        :columns="columns"
        :loading="loading"
        :scroll-x="tableScrollX"
        :pagination="pagination"
        :row-key="(row: SysFile) => row.id"
        :checked-row-keys="selectedIds"
        @update:checked-row-keys="onCheckedChange"
        @update:page="onPageChange"
        @update:page-size="onPageSizeChange"
      >
        <template #empty>
          <div class="py-10 text-center text-sm opacity-60">
            <div>{{ hasFilters ? t('filePage.noMatches') : t('filePage.noData') }}</div>
            <div v-if="!hasFilters" class="mt-1 text-xs opacity-70">
              {{ t('filePage.emptyHint') }}
            </div>
          </div>
        </template>
      </NDataTable>
    </div>

    <NModal
      :show="renameVisible"
      preset="card"
      :title="t('filePage.renameTitle')"
      :closable="!renaming"
      :mask-closable="!renaming"
      style="width: 480px; max-width: 92vw"
      @update:show="(value: boolean) => { if (!value) closeRename() }"
    >
      <NForm label-placement="top" @submit.prevent="saveRename">
        <NFormItem
          :label="t('filePage.fileName')"
          :validation-status="renameFeedback ? 'error' : undefined"
          :feedback="renameFeedback || t('filePage.renameHint')"
        >
          <div class="flex w-full items-center gap-2">
            <NInput
              v-model:value="renameBase"
              class="flex-1"
              maxlength="255"
              clearable
              :disabled="renaming"
              :placeholder="t('filePage.fileNamePlaceholder')"
            />
            <span v-if="renameTarget?.ext" class="shrink-0 text-sm opacity-60">
              .{{ renameTarget.ext }}
            </span>
          </div>
        </NFormItem>
      </NForm>

      <template #footer>
        <div class="flex flex-wrap justify-end gap-2">
          <NButton :disabled="renaming" @click="closeRename">
            <template #icon><X :size="16" /></template>
            {{ t('common.cancel') }}
          </NButton>
          <NButton v-permission="'file:update'" type="primary" :loading="renaming" @click="saveRename">
            <template #icon><Save :size="16" /></template>
            {{ t('common.confirm') }}
          </NButton>
        </div>
      </template>
    </NModal>

    <FileUploadDialog v-model:show="uploadVisible" @uploaded="onUploaded" />
    <FilePreviewDialog
      :file="previewTarget"
      :can-download="store.hasPermission('file:download')"
      @close="closePreview"
      @download="downloadFile"
    />
  </NCard>
</template>
