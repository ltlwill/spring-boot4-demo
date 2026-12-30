<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue'
import { toast } from 'vue-sonner'
import dayjs from 'dayjs'
import {
  Download,
  ListTree,
  Pencil,
  Plus,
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
  NDrawer,
  NDrawerContent,
  NEmpty,
  NForm,
  NFormItem,
  NInput,
  NInputNumber,
  NModal,
  NPopconfirm,
  NRadio,
  NRadioGroup,
  NSelect,
} from 'naive-ui'
import type { DataTableColumns, PaginationProps, SelectOption } from 'naive-ui'
import {
  createDictItemApi,
  createDictTypeApi,
  deleteDictItemApi,
  deleteDictTypeApi,
  dictImportTemplateApi,
  exportDictsApi,
  importDictsApi,
  listDictItemsApi,
  pageDictsApi,
  updateDictItemApi,
  updateDictTypeApi,
} from '@/api/dict'
import type { DictExportQuery, SysDictItem, SysDictType } from '@/api/dict'
import { usePageAccess } from '@/composables/usePageAccess'
import { useMenuIcon } from '@/composables/useMenuIcon'
import { useDictStore } from '@/stores/dict'
import DictSelect from '@/components/DictSelect.vue'
import DictTag from '@/components/DictTag.vue'
import ExcelImportDialog from '@/components/ExcelImportDialog.vue'
import { readExportError, saveBlob } from '@/utils/audit-log'
import { t, i18n } from '@/i18n'
import type { MessageKey } from '@/i18n'
import {
  dictItemDraftFrom,
  dictItemPayload,
  dictTypeDraftFrom,
  dictTypePayload,
  newDictItemDraft,
  newDictTypeDraft,
  resolveDictLabel,
  validateDictItemDraft,
  validateDictTypeDraft,
} from '@/utils/dict'
import type { DictItemForm, DictTypeForm } from '@/utils/dict'

const { store, ensureAccess, ensureMutationAccess } = usePageAccess('dict:list')
const pageIcon = useMenuIcon()
const dictStore = useDictStore()
const loading = ref(false)
const exporting = ref(false)
const importVisible = ref(false)
const deletingId = ref<number | null>(null)
const tableData = ref<SysDictType[]>([])
const total = ref(0)
const pageQuery = reactive({ current: 1, size: 10 })
const filters = reactive<{ dictName: string; dictCode: string; status: '' | '0' | '1' }>({
  dictName: '',
  dictCode: '',
  status: '',
})
const hasFilters = computed(() => Boolean(filters.dictName.trim() || filters.dictCode.trim() || filters.status !== ''))
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageQuery.size)))
const importRules = computed(() => [
  t('excel.importRulesBasic'),
  t('dict.importRuleSheets'),
  t('dict.importRuleMatch'),
  t('dict.importRuleNoDelete'),
  t('dict.importRuleColumns'),
])

const dialogVisible = ref(false)
const editing = ref<SysDictType | null>(null)
const draft = reactive(newDictTypeDraft())
const attempted = ref(false)
const errors = computed<Partial<Record<keyof DictTypeForm, MessageKey>>>(() =>
  attempted.value ? validateDictTypeDraft(draft) : {},
)
const submitting = ref(false)
const editPermission = computed(() => (editing.value ? 'dict:update' : 'dict:add'))

const drawerType = ref<SysDictType | null>(null)
const items = ref<SysDictItem[]>([])
const itemsLoading = ref(false)
const itemsFailed = ref(false)
const deletingItemId = ref<number | null>(null)
let itemRequestId = 0

const itemDialogVisible = ref(false)
const editingItem = ref<SysDictItem | null>(null)
const itemDraft = reactive(newDictItemDraft())
const itemAttempted = ref(false)
const itemErrors = computed<Partial<Record<keyof DictItemForm, MessageKey>>>(() =>
  itemAttempted.value ? validateDictItemDraft(itemDraft) : {},
)
const itemSubmitting = ref(false)

const statusOptions = computed<SelectOption[]>(() => [
  { label: t('common.enabled'), value: 1 },
  { label: t('common.disabled'), value: 0 },
])
const tagTypeOptions = computed<SelectOption[]>(() => [
  { label: t('dict.tagNone'), value: '' },
  { label: t('dict.tagDefault'), value: 'default' },
  { label: t('dict.tagSuccess'), value: 'success' },
  { label: t('dict.tagWarning'), value: 'warning' },
  { label: t('dict.tagError'), value: 'error' },
  { label: t('dict.tagInfo'), value: 'info' },
])

const pagination = computed<PaginationProps>(() => ({
  page: pageQuery.current,
  pageSize: pageQuery.size,
  itemCount: total.value,
  showSizePicker: true,
  pageSizes: [10, 20, 50, 100],
  prefix: () => t('user.total', { total: total.value }),
}))

function formatTime(value?: string): string {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm:ss') : '-'
}

function typeDisplayName(type: SysDictType): string {
  return resolveDictLabel(
    { label: type.dictName, labelEn: type.dictNameEn, value: type.dictCode },
    i18n.global.locale.value,
  )
}

function itemDisplayLabel(item: SysDictItem): string {
  return resolveDictLabel(
    { label: item.itemLabel, labelEn: item.itemLabelEn, value: item.itemValue },
    i18n.global.locale.value,
  )
}

function typeFeedback(field: keyof DictTypeForm): string {
  const error = errors.value[field]
  return error ? t(error) : ''
}

function itemFeedback(field: keyof DictItemForm): string {
  const error = itemErrors.value[field]
  return error ? t(error) : ''
}

const columns = computed<DataTableColumns<SysDictType>>(() => {
  const busy = loading.value || deletingId.value !== null
  const actions: DataTableColumns<SysDictType>[number] = {
    title: t('dict.actions'),
    key: 'actions',
    width: 220,
    fixed: 'right',
    render: (row) => {
      const buttons = []
      if (store.hasPermission('dict:update')) {
        buttons.push(
          h(
            NButton,
            {
              size: 'tiny',
              type: 'primary',
              disabled: busy,
              onClick: () => openItems(row),
            },
            { icon: () => h(ListTree, { size: 14 }), default: () => t('dict.items') },
          ),
          h(
            NButton,
            {
              size: 'tiny',
              type: 'primary',
              disabled: busy,
              onClick: () => openEditor(row),
            },
            { icon: () => h(Pencil, { size: 14 }), default: () => t('common.edit') },
          ),
        )
      }
      if (store.hasPermission('dict:delete')) {
        buttons.push(
          h(
            NPopconfirm,
            { onPositiveClick: () => { void removeType(row) }, positiveButtonProps: { type: 'error' } },
            {
              trigger: () => h(
                NButton,
                {
                  size: 'tiny',
                  type: 'primary',
                  disabled: busy,
                },
                {
                  icon: () => h(deletingId.value === row.id ? RefreshCw : Trash2, {
                    size: 14,
                    class: deletingId.value === row.id ? 'animate-spin' : '',
                  }),
                  default: () => t('common.delete'),
                },
              ),
              default: () => t('dict.deleteConfirm', { name: typeDisplayName(row) }),
            },
          ),
        )
      }
      return h('div', { class: 'flex items-center gap-1 whitespace-nowrap' }, buttons)
    },
  }
  return [
    {
      title: t('dict.name'),
      key: 'dictName',
      width: 180,
      fixed: 'left',
      render: (row) => h('span', { class: 'break-words font-medium' }, typeDisplayName(row)),
    },
    {
      title: t('dict.code'),
      key: 'dictCode',
      minWidth: 120,
      render: (row) => h('code', { class: 'break-all text-xs' }, row.dictCode),
    },
    {
      title: t('dict.status'),
      key: 'status',
      width: 82,
      render: (row) => h(DictTag, { code: 'common_status', value: row.status }),
    },
    { title: t('dict.sort'), key: 'sortOrder', width: 56 },
    {
      title: t('dict.createdAt'),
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

const itemColumns = computed<DataTableColumns<SysDictItem>>(() => {
  const busy = deletingItemId.value !== null || itemSubmitting.value
  return [
    {
      title: t('dict.itemValue'),
      key: 'itemValue',
      width: 82,
      render: (row) => h('code', { class: 'text-xs' }, row.itemValue),
    },
    {
      title: t('dict.itemLabel'),
      key: 'itemLabel',
      minWidth: 82,
      render: (row) => h('span', { class: 'break-words' }, row.itemLabel),
    },
    {
      title: t('dict.itemLabelEn'),
      key: 'itemLabelEn',
      minWidth: 82,
      render: (row) => h('span', { class: 'break-words' }, row.itemLabelEn || '-'),
    },
    {
      title: t('dict.tagType'),
      key: 'tagType',
      width: 84,
      render: (row) => h(DictTag, { code: drawerType.value?.dictCode ?? '', value: row.itemValue }),
    },
    {
      title: t('dict.status'),
      key: 'status',
      width: 76,
      render: (row) => h(DictTag, { code: 'common_status', value: row.status }),
    },
    { title: t('dict.sort'), key: 'sortOrder', width: 50 },
    {
      title: t('dict.actions'),
      key: 'actions',
      width: 150,
      render: (row) => {
        if (!store.hasPermission('dict:update')) return null
        return h('div', { class: 'flex items-center gap-1 whitespace-nowrap' }, [
          h(
            NButton,
            {
              size: 'tiny',
              type: 'primary',
              disabled: busy,
              onClick: () => openItemEditor(row),
            },
            { icon: () => h(Pencil, { size: 14 }), default: () => t('common.edit') },
          ),
          h(
            NPopconfirm,
            { onPositiveClick: () => { void removeItem(row) }, positiveButtonProps: { type: 'error' } },
            {
              trigger: () => h(
                NButton,
                {
                  size: 'tiny',
                  type: 'primary',
                  disabled: busy,
                },
                { icon: () => h(Trash2, { size: 14 }), default: () => t('common.delete') },
              ),
              default: () => t('dict.itemDeleteConfirm', { label: itemDisplayLabel(row) }),
            },
          ),
        ])
      },
    },
  ]
})

function filterQuery(): DictExportQuery {
  return {
    ...(filters.dictName.trim() ? { dictName: filters.dictName.trim() } : {}),
    ...(filters.dictCode.trim() ? { dictCode: filters.dictCode.trim() } : {}),
    ...(filters.status !== '' ? { status: Number(filters.status) as 0 | 1 } : {}),
  }
}

async function loadData(force = true): Promise<void> {
  if (loading.value) return
  loading.value = true
  try {
    if (!await ensureAccess('dict:list', force)) return
    const res = await pageDictsApi({
      ...pageQuery,
      ...filterQuery(),
    })
    tableData.value = res.records ?? []
    total.value = res.total ?? 0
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

async function exportDicts(): Promise<void> {
  if (exporting.value) return
  exporting.value = true
  try {
    if (!await ensureAccess('dict:export')) return
    const blob = await exportDictsApi(filterQuery())
    const error = await readExportError(blob)
    if (error !== null) throw new Error(error || t('excel.exportFailed'))
    saveBlob(blob, `dicts-${dayjs().format('YYYYMMDDHHmmss')}.xlsx`)
    toast.success(t('excel.exportSuccess'))
  } catch (error) {
    toast.error((error as Error)?.message || t('excel.exportFailed'))
  } finally {
    exporting.value = false
  }
}

async function openImport(): Promise<void> {
  if (!await ensureAccess('dict:import')) return
  importVisible.value = true
}

function onImported(): void {
  dictStore.reset()
  if (drawerType.value) void loadItems()
  void loadData(false)
}

function search(): void {
  if (loading.value) return
  pageQuery.current = 1
  void loadData()
}

function onStatusFilterChange(value: string | number | null): void {
  filters.status = value === '1' || value === 1 ? '1' : value === '0' || value === 0 ? '0' : ''
  search()
}

function resetFilters(): void {
  Object.assign(filters, { dictName: '', dictCode: '', status: '' })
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

function openEditor(row?: SysDictType): void {
  if (loading.value) return
  if (!store.hasPermission(row ? 'dict:update' : 'dict:add')) return
  editing.value = row ? { ...row } : null
  Object.assign(draft, row ? dictTypeDraftFrom(row) : newDictTypeDraft())
  attempted.value = false
  dialogVisible.value = true
}

function closeEditor(): void {
  if (!submitting.value) dialogVisible.value = false
}

async function saveType(): Promise<void> {
  if (submitting.value) return
  attempted.value = true
  if (Object.keys(validateDictTypeDraft(draft)).length) return
  submitting.value = true
  try {
    if (!await ensureMutationAccess(editPermission.value)) return
    if (editing.value) {
      await updateDictTypeApi(dictTypePayload(draft, editing.value))
      await reloadOptions(editing.value.dictCode)
      toast.success(t('dict.updateSuccess'))
    } else {
      await createDictTypeApi(dictTypePayload(draft))
      await reloadOptions(draft.dictCode)
      toast.success(t('dict.createSuccess'))
    }
    dialogVisible.value = false
    if (await ensureAccess()) await loadData(false)
  } catch {
    // 保留草稿，便于修正业务校验或唯一性冲突
  } finally {
    submitting.value = false
  }
}

async function removeType(row: SysDictType): Promise<void> {
  if (deletingId.value !== null) return
  deletingId.value = row.id
  try {
    if (!await ensureMutationAccess('dict:delete')) return
    await deleteDictTypeApi(row.id)
    await reloadOptions(row.dictCode)
    toast.success(t('dict.deleteSuccess'))
    if (drawerType.value?.id === row.id) closeItems()
    if (tableData.value.length === 1 && pageQuery.current > 1) pageQuery.current--
    if (await ensureAccess()) await loadData(false)
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    deletingId.value = null
  }
}

function openItems(row: SysDictType): void {
  if (!store.hasPermission('dict:update')) return
  drawerType.value = row
  items.value = []
  itemsFailed.value = false
  void loadItems()
}

function closeItems(): void {
  itemRequestId += 1
  drawerType.value = null
  items.value = []
  itemsFailed.value = false
  itemDialogVisible.value = false
}

async function loadItems(): Promise<void> {
  const type = drawerType.value
  if (!type) return
  const current = ++itemRequestId
  itemsLoading.value = true
  itemsFailed.value = false
  try {
    if (!await ensureAccess('dict:list', false, () => current === itemRequestId)) return
    const res = await listDictItemsApi(type.id)
    if (current !== itemRequestId) return
    items.value = res ?? []
  } catch {
    if (current === itemRequestId) itemsFailed.value = true
  } finally {
    if (current === itemRequestId) itemsLoading.value = false
  }
}

/** 字典项变更后重建缓存，已挂载的 DictTag 会随共享缓存一起刷新 */
async function reloadOptions(code: string): Promise<void> {
  dictStore.invalidate([code])
  try {
    await dictStore.ensure([code])
  } catch {
    // 错误提示已由请求拦截器统一处理
  }
}

function openItemEditor(row?: SysDictItem): void {
  if (!drawerType.value || !store.hasPermission('dict:update')) return
  editingItem.value = row ? { ...row } : null
  Object.assign(itemDraft, row ? dictItemDraftFrom(row) : newDictItemDraft())
  itemAttempted.value = false
  itemDialogVisible.value = true
}

function closeItemEditor(): void {
  if (!itemSubmitting.value) itemDialogVisible.value = false
}

async function saveItem(): Promise<void> {
  const type = drawerType.value
  if (!type || itemSubmitting.value) return
  itemAttempted.value = true
  if (Object.keys(validateDictItemDraft(itemDraft)).length) return
  itemSubmitting.value = true
  try {
    if (!await ensureMutationAccess('dict:update')) return
    if (editingItem.value) {
      await updateDictItemApi(type.id, dictItemPayload(itemDraft, editingItem.value))
      toast.success(t('dict.itemUpdateSuccess'))
    } else {
      await createDictItemApi(type.id, dictItemPayload(itemDraft))
      toast.success(t('dict.itemCreateSuccess'))
    }
    itemDialogVisible.value = false
    await reloadOptions(type.dictCode)
    if (await ensureAccess()) await loadItems()
  } catch {
    // 保留草稿，便于修正业务校验或唯一性冲突
  } finally {
    itemSubmitting.value = false
  }
}

async function removeItem(row: SysDictItem): Promise<void> {
  const type = drawerType.value
  if (!type || deletingItemId.value !== null) return
  deletingItemId.value = row.id
  try {
    if (!await ensureMutationAccess('dict:update')) return
    await deleteDictItemApi(type.id, row.id)
    await reloadOptions(type.dictCode)
    toast.success(t('dict.itemDeleteSuccess'))
    if (await ensureAccess()) await loadItems()
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    deletingItemId.value = null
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
          {{ t('dict.list') }}
        </h2>
        <div class="flex flex-wrap items-center gap-2">
          <NButton v-permission="'dict:add'" type="primary" size="small" :disabled="loading" @click="openEditor()">
            <template #icon><Plus :size="16" /></template>
            {{ t('dict.create') }}
          </NButton>
          <NButton v-permission="'dict:export'" type="primary" size="small" :disabled="loading || exporting" @click="exportDicts">
            <template #icon>
              <RefreshCw v-if="exporting" :size="16" class="animate-spin" />
              <Download v-else :size="16" />
            </template>
            {{ t('excel.export') }}
          </NButton>
          <NButton v-permission="'dict:import'" type="primary" size="small" :disabled="loading || exporting" @click="openImport">
            <template #icon><Upload :size="16" /></template>
            {{ t('excel.import') }}
          </NButton>
          <NButton type="primary" size="small" :disabled="loading" @click="loadData()">
            <template #icon><RefreshCw :size="16" :class="{ 'animate-spin': loading }" /></template>
            {{ t('common.refresh') }}
          </NButton>
        </div>
      </div>

      <form class="flex flex-wrap items-center gap-3" @submit.prevent="search">
        <div class="w-full sm:w-44">
          <NInput
            v-model:value="filters.dictName"
            class="w-full"
            size="small"
            clearable
            :disabled="loading"
            :placeholder="t('dict.name')"
            :aria-label="t('dict.name')"
          />
        </div>
        <div class="w-full sm:w-44">
          <NInput
            v-model:value="filters.dictCode"
            class="w-full"
            size="small"
            clearable
            :disabled="loading"
            :placeholder="t('dict.code')"
            :aria-label="t('dict.code')"
          />
        </div>
        <div class="w-full sm:w-32">
          <DictSelect
            :model-value="filters.status"
            class="w-full"
            code="common_status"
            size="small"
            all-option
            :all-label="t('dict.allStatuses')"
            :placeholder="t('dict.status')"
            :disabled="loading"
            :aria-label="t('dict.status')"
            @update:model-value="onStatusFilterChange"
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
        :row-key="(row: SysDictType) => row.id"
        @update:page="onPageChange"
        @update:page-size="onPageSizeChange"
      >
        <template #empty>
          <div class="py-10 text-center text-sm opacity-60">
            {{ hasFilters ? t('dict.noMatches') : t('dict.noData') }}
          </div>
        </template>
      </NDataTable>
    </div>

    <NDrawer
      :show="drawerType !== null"
      placement="right"
      :width="680"
      @update:show="(value: boolean) => { if (!value) closeItems() }"
    >
      <NDrawerContent :native-scrollbar="false" closable>
        <template #header>
          <div class="flex min-w-0 flex-col gap-0.5">
            <span class="truncate text-base font-semibold">{{ drawerType ? typeDisplayName(drawerType) : '' }}</span>
            <code class="truncate text-xs opacity-60">{{ drawerType?.dictCode }}</code>
          </div>
        </template>

        <div class="flex flex-col gap-3">
          <div class="flex flex-wrap items-center justify-between gap-2">
            <span class="text-sm opacity-60">{{ t('dict.items') }}</span>
            <NButton
              v-permission="'dict:update'"
              type="primary"
              size="small"
              :disabled="itemsLoading"
              @click="openItemEditor()"
            >
              <template #icon><Plus :size="16" /></template>
              {{ t('dict.addItem') }}
            </NButton>
          </div>

          <div class="min-h-64">
            <NDataTable
              size="small"
              :data="items"
              :columns="itemColumns"
              :loading="itemsLoading"
              :row-key="(row: SysDictItem) => row.id"
            >
              <template #empty>
                <NEmpty :description="itemsFailed ? t('dict.loadItemsFailed') : t('dict.emptyItems')">
                  <template v-if="itemsFailed" #extra>
                    <NButton size="small" secondary @click="loadItems">
                      <template #icon><RefreshCw :size="16" /></template>
                      {{ t('common.refresh') }}
                    </NButton>
                  </template>
                </NEmpty>
              </template>
            </NDataTable>
          </div>
        </div>
      </NDrawerContent>
    </NDrawer>

    <NModal
      :show="dialogVisible"
      preset="card"
      :title="editing ? t('dict.edit') : t('dict.create')"
      :closable="!submitting"
      :mask-closable="!submitting"
      style="width: 560px; max-width: 92vw"
      @update:show="(value: boolean) => { if (!value) closeEditor() }"
    >
      <NForm label-placement="top" @submit.prevent="saveType">
        <div class="grid grid-cols-1 items-start gap-4 sm:grid-cols-2">
          <NFormItem
            :label="t('dict.name')"
            :validation-status="errors.dictName ? 'error' : undefined"
            :feedback="typeFeedback('dictName')"
          >
            <NInput
              v-model:value="draft.dictName"
              maxlength="64"
              clearable
              :disabled="submitting"
              :placeholder="t('dict.namePlaceholder')"
            />
          </NFormItem>
          <NFormItem
            :label="t('dict.nameEn')"
            :validation-status="errors.dictNameEn ? 'error' : undefined"
            :feedback="typeFeedback('dictNameEn') || t('dict.nameEnHint')"
          >
            <NInput
              v-model:value="draft.dictNameEn"
              maxlength="64"
              clearable
              :disabled="submitting"
              :placeholder="t('dict.nameEnPlaceholder')"
            />
          </NFormItem>
        </div>

        <NFormItem
          :label="t('dict.code')"
          :validation-status="errors.dictCode ? 'error' : undefined"
          :feedback="typeFeedback('dictCode') || (editing ? t('dict.codeLocked') : t('dict.codeHint'))"
        >
          <NInput
            v-model:value="draft.dictCode"
            maxlength="64"
            clearable
            :disabled="submitting || editing !== null"
            :placeholder="t('dict.codePlaceholder')"
          />
        </NFormItem>

        <div class="grid grid-cols-1 items-start gap-4 sm:grid-cols-2">
          <NFormItem
            :label="t('dict.status')"
            :validation-status="errors.status ? 'error' : undefined"
            :feedback="typeFeedback('status')"
          >
            <NRadioGroup v-model:value="draft.status" :disabled="submitting">
              <NRadio v-for="option in statusOptions" :key="option.value" :value="option.value">
                {{ option.label }}
              </NRadio>
            </NRadioGroup>
          </NFormItem>
          <NFormItem
            :label="t('dict.sort')"
            :validation-status="errors.sortOrder ? 'error' : undefined"
            :feedback="typeFeedback('sortOrder')"
          >
            <NInputNumber
              :value="draft.sortOrder"
              :min="0"
              :max="9999"
              :step="1"
              :precision="0"
              class="w-full"
              :disabled="submitting"
              @update:value="(value: number | null) => { draft.sortOrder = value ?? 0 }"
            />
          </NFormItem>
        </div>

        <NFormItem
          :label="t('dict.remark')"
          :validation-status="errors.remark ? 'error' : undefined"
          :feedback="typeFeedback('remark')"
        >
          <NInput
            v-model:value="draft.remark"
            type="textarea"
            clearable
            :rows="3"
            maxlength="255"
            :placeholder="t('dict.remarkPlaceholder')"
            :disabled="submitting"
          />
        </NFormItem>
      </NForm>

      <template #footer>
        <div class="flex flex-wrap justify-end gap-2">
          <NButton :disabled="submitting" @click="closeEditor">
            <template #icon><X :size="16" /></template>
            {{ t('common.cancel') }}
          </NButton>
          <NButton v-permission="editPermission" type="primary" :loading="submitting" @click="saveType">
            <template #icon><Save :size="16" /></template>
            {{ t('common.confirm') }}
          </NButton>
        </div>
      </template>
    </NModal>

    <NModal
      :show="itemDialogVisible"
      preset="card"
      :title="editingItem ? t('dict.editItem') : t('dict.addItem')"
      :closable="!itemSubmitting"
      :mask-closable="!itemSubmitting"
      style="width: 520px; max-width: 92vw"
      @update:show="(value: boolean) => { if (!value) closeItemEditor() }"
    >
      <NForm label-placement="top" @submit.prevent="saveItem">
        <div class="grid grid-cols-1 items-start gap-4 sm:grid-cols-2">
          <NFormItem
            :label="t('dict.itemValue')"
            :validation-status="itemErrors.itemValue ? 'error' : undefined"
            :feedback="itemFeedback('itemValue')"
          >
            <NInput
              v-model:value="itemDraft.itemValue"
              maxlength="64"
              clearable
              :disabled="itemSubmitting"
              :placeholder="t('dict.itemValuePlaceholder')"
            />
          </NFormItem>
          <NFormItem
            :label="t('dict.sort')"
            :validation-status="itemErrors.sortOrder ? 'error' : undefined"
            :feedback="itemFeedback('sortOrder')"
          >
            <NInputNumber
              :value="itemDraft.sortOrder"
              :min="0"
              :max="9999"
              :step="1"
              :precision="0"
              class="w-full"
              :disabled="itemSubmitting"
              @update:value="(value: number | null) => { itemDraft.sortOrder = value ?? 0 }"
            />
          </NFormItem>
        </div>

        <div class="grid grid-cols-1 items-start gap-4 sm:grid-cols-2">
          <NFormItem
            :label="t('dict.itemLabel')"
            :validation-status="itemErrors.itemLabel ? 'error' : undefined"
            :feedback="itemFeedback('itemLabel')"
          >
            <NInput
              v-model:value="itemDraft.itemLabel"
              maxlength="64"
              clearable
              :disabled="itemSubmitting"
              :placeholder="t('dict.itemLabelPlaceholder')"
            />
          </NFormItem>
          <NFormItem
            :label="t('dict.itemLabelEn')"
            :validation-status="itemErrors.itemLabelEn ? 'error' : undefined"
            :feedback="itemFeedback('itemLabelEn') || t('dict.itemLabelEnHint')"
          >
            <NInput
              v-model:value="itemDraft.itemLabelEn"
              maxlength="64"
              clearable
              :disabled="itemSubmitting"
              :placeholder="t('dict.itemLabelEnPlaceholder')"
            />
          </NFormItem>
        </div>

        <div class="grid grid-cols-1 items-start gap-4 sm:grid-cols-2">
          <NFormItem
            :label="t('dict.tagType')"
            :validation-status="itemErrors.tagType ? 'error' : undefined"
            :feedback="itemFeedback('tagType')"
          >
            <NSelect
              :value="itemDraft.tagType"
              :options="tagTypeOptions"
              clearable
              :disabled="itemSubmitting"
              @update:value="(value: string | number | null) => { itemDraft.tagType = value == null ? '' : String(value) }"
            />
          </NFormItem>
          <NFormItem
            :label="t('dict.status')"
            :validation-status="itemErrors.status ? 'error' : undefined"
            :feedback="itemFeedback('status')"
          >
            <NRadioGroup v-model:value="itemDraft.status" :disabled="itemSubmitting">
              <NRadio v-for="option in statusOptions" :key="option.value" :value="option.value">
                {{ option.label }}
              </NRadio>
            </NRadioGroup>
          </NFormItem>
        </div>
      </NForm>

      <template #footer>
        <div class="flex flex-wrap justify-end gap-2">
          <NButton :disabled="itemSubmitting" @click="closeItemEditor">
            <template #icon><X :size="16" /></template>
            {{ t('common.cancel') }}
          </NButton>
          <NButton v-permission="'dict:update'" type="primary" :loading="itemSubmitting" @click="saveItem">
            <template #icon><Save :size="16" /></template>
            {{ t('common.confirm') }}
          </NButton>
        </div>
      </template>
    </NModal>

    <ExcelImportDialog
      v-model:show="importVisible"
      :title="t('dict.importTitle')"
      template-name="dicts-template.xlsx"
      :download-template="dictImportTemplateApi"
      :import-file="importDictsApi"
      :rules="importRules"
      @imported="onImported"
    />
  </NCard>
</template>
