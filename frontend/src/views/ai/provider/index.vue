<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue'
import { toast } from 'vue-sonner'
import dayjs from 'dayjs'
import {
  ListTree,
  Pencil,
  Plus,
  PlugZap,
  RefreshCw,
  RotateCcw,
  Save,
  Search,
  Trash2,
  X,
} from 'lucide-vue-next'
import {
  NButton,
  NCard,
  NCheckbox,
  NDataTable,
  NDrawer,
  NDrawerContent,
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
  createAiModelApi,
  createAiProviderApi,
  deleteAiModelApi,
  deleteAiProviderApi,
  listAiModelsApi,
  pageAiProvidersApi,
  testAiProviderApi,
  updateAiModelApi,
  updateAiProviderApi,
} from '@/api/ai'
import type { AiEnabled, AiModel, AiProvider } from '@/api/ai'
import { usePageAccess } from '@/composables/usePageAccess'
import { useMenuIcon } from '@/composables/useMenuIcon'
import DictTag from '@/components/DictTag.vue'
import ProviderLogo from '@/components/ProviderLogo.vue'
import { isValidLogoUrl } from '@/utils/provider-logo'
import { t } from '@/i18n'
import type { MessageKey } from '@/i18n'

type StatusFilter = '' | '0' | '1'

interface ProviderForm {
  providerCode: string
  providerName: string
  logoUrl: string
  baseUrl: string
  apiKey: string
  clearApiKey: boolean
  enabled: AiEnabled
  sortOrder: number
  remark: string
}

interface ModelForm {
  modelCode: string
  displayName: string
  enabled: AiEnabled
  sortOrder: number
}

type ProviderField = keyof ProviderForm
type ModelField = keyof ModelForm

const CODE_PATTERN = /^[a-z][a-z0-9_-]{0,63}$/
const URL_PATTERN = /^https?:\/\/\S+$/
const MODEL_PATTERN = /^[A-Za-z0-9][A-Za-z0-9._:/-]{0,127}$/

const { store, ensureAccess, ensureMutationAccess } = usePageAccess('ai:provider:list')
const pageIcon = useMenuIcon()

const loading = ref(false)
const tableData = ref<AiProvider[]>([])
const total = ref(0)
const pageQuery = reactive({ current: 1, size: 10 })
const filters = reactive<{ providerName: string; providerCode: string; enabled: StatusFilter }>({
  providerName: '',
  providerCode: '',
  enabled: '',
})
const hasFilters = computed(() =>
  Boolean(filters.providerName.trim() || filters.providerCode.trim() || filters.enabled !== ''),
)
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageQuery.size)))

const dialogVisible = ref(false)
const editing = ref<AiProvider | null>(null)
const draft = reactive<ProviderForm>(emptyProviderForm())
const attempted = ref(false)
const submitting = ref(false)
const deletingId = ref<number | null>(null)
const testingId = ref<number | null>(null)

const drawerProvider = ref<AiProvider | null>(null)
const models = ref<AiModel[]>([])
const modelsLoading = ref(false)
const deletingModelId = ref<number | null>(null)

const modelDialogVisible = ref(false)
const editingModel = ref<AiModel | null>(null)
const modelDraft = reactive<ModelForm>(emptyModelForm())
const modelAttempted = ref(false)
const modelSubmitting = ref(false)

const enabledOptions = computed<SelectOption[]>(() => [
  { label: t('common.enabled'), value: 1 },
  { label: t('common.disabled'), value: 0 },
])
const filterEnabledOptions = computed<SelectOption[]>(() => [
  { label: t('aiProvider.allStatuses'), value: '' },
  ...enabledOptions.value,
])

const errors = computed<Partial<Record<ProviderField, MessageKey>>>(() =>
  attempted.value ? validateProvider(draft) : {},
)
const modelErrors = computed<Partial<Record<ModelField, MessageKey>>>(() =>
  modelAttempted.value ? validateModel(modelDraft) : {},
)
const editPermission = computed(() => (editing.value ? 'ai:provider:update' : 'ai:provider:add'))

function emptyProviderForm(): ProviderForm {
  return {
    providerCode: '',
    providerName: '',
    logoUrl: '',
    baseUrl: '',
    apiKey: '',
    clearApiKey: false,
    enabled: 1,
    sortOrder: 0,
    remark: '',
  }
}

function emptyModelForm(): ModelForm {
  return { modelCode: '', displayName: '', enabled: 1, sortOrder: 0 }
}

function validateProvider(form: ProviderForm): Partial<Record<ProviderField, MessageKey>> {
  const result: Partial<Record<ProviderField, MessageKey>> = {}
  const name = form.providerName.trim()
  if (!name || name.length > 64) result.providerName = 'aiProvider.nameInvalid'
  if (!CODE_PATTERN.test(form.providerCode.trim())) result.providerCode = 'aiProvider.codeInvalid'
  if (!URL_PATTERN.test(form.baseUrl.trim())) result.baseUrl = 'aiProvider.baseUrlInvalid'
  const logoUrl = form.logoUrl.trim()
  if (logoUrl && (logoUrl.length > 255 || !isValidLogoUrl(logoUrl))) {
    result.logoUrl = 'aiProvider.logoUrlInvalid'
  }
  if (!Number.isInteger(form.sortOrder) || form.sortOrder < 0 || form.sortOrder > 9999) {
    result.sortOrder = 'aiProvider.sortInvalid'
  }
  if (form.remark.trim().length > 255) result.remark = 'aiProvider.remarkInvalid'
  if (form.apiKey.trim().length > 512) result.apiKey = 'aiProvider.apiKeyInvalid'
  return result
}

function validateModel(form: ModelForm): Partial<Record<ModelField, MessageKey>> {
  const result: Partial<Record<ModelField, MessageKey>> = {}
  if (!MODEL_PATTERN.test(form.modelCode.trim())) result.modelCode = 'aiProvider.modelCodeInvalid'
  const displayName = form.displayName.trim()
  if (!displayName || displayName.length > 64) result.displayName = 'aiProvider.displayNameInvalid'
  if (!Number.isInteger(form.sortOrder) || form.sortOrder < 0 || form.sortOrder > 9999) {
    result.sortOrder = 'aiProvider.sortInvalid'
  }
  return result
}

function providerFeedback(field: ProviderField): string {
  const key = errors.value[field]
  return key ? t(key) : ''
}

function modelFeedback(field: ModelField): string {
  const key = modelErrors.value[field]
  return key ? t(key) : ''
}

function formatTime(value?: string): string {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm:ss') : '-'
}

const pagination = computed<PaginationProps>(() => ({
  page: pageQuery.current,
  pageSize: pageQuery.size,
  itemCount: total.value,
  showSizePicker: true,
  pageSizes: [10, 20, 50, 100],
  prefix: () => t('user.total', { total: total.value }),
}))

const columns = computed<DataTableColumns<AiProvider>>(() => {
  const busy = loading.value || deletingId.value !== null
  const actions: DataTableColumns<AiProvider>[number] = {
    title: t('aiProvider.actions'),
    key: 'actions',
    width: 356,
    fixed: 'right',
    render: (row) => {
      const buttons = []
      if (store.hasPermission('ai:provider:update')) {
        buttons.push(
          h(
            NButton,
            {
              size: 'tiny',
              type: 'primary',
              disabled: busy,
              onClick: () => openModels(row),
            },
            { icon: () => h(ListTree, { size: 14 }), default: () => t('aiProvider.models') },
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
      if (store.hasPermission('ai:provider:test')) {
        buttons.push(
          h(
            NButton,
            {
              size: 'tiny',
              type: 'primary',
              disabled: busy || testingId.value !== null,
              onClick: () => { void testConnection(row) },
            },
            {
              icon: () => h(
                testingId.value === row.id ? RefreshCw : PlugZap,
                { size: 14, class: testingId.value === row.id ? 'animate-spin' : '' },
              ),
              default: () => t('aiProvider.test'),
            },
          ),
        )
      }
      if (store.hasPermission('ai:provider:delete')) {
        buttons.push(
          h(
            NPopconfirm,
            { onPositiveClick: () => { void removeProvider(row) }, positiveButtonProps: { type: 'error' } },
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
              default: () => t('aiProvider.deleteConfirm', { name: row.providerName }),
            },
          ),
        )
      }
      return h('div', { class: 'flex items-center gap-1 whitespace-nowrap' }, buttons)
    },
  }
  return [
    {
      title: t('aiProvider.providerName'),
      key: 'providerName',
      width: 200,
      fixed: 'left',
      render: (row) => h('div', { class: 'flex min-w-0 items-start gap-2' }, [
        h(ProviderLogo, { name: row.providerName, logoUrl: row.logoUrl, size: 24 }),
        h('div', { class: 'flex min-w-0 flex-col gap-0.5' }, [
          h('span', { class: 'break-words font-medium' }, row.providerName),
          h('code', { class: 'break-all text-xs opacity-50' }, row.providerCode),
        ]),
      ]),
    },
    {
      title: t('aiProvider.baseUrl'),
      key: 'baseUrl',
      minWidth: 200,
      render: (row) => h('code', { class: 'break-all text-xs' }, row.baseUrl),
    },
    {
      title: t('aiProvider.apiKey'),
      key: 'apiKey',
      width: 130,
      render: (row) => row.hasApiKey
        ? h('code', { class: 'text-xs' }, row.apiKeyMasked || '******')
        : h('span', { class: 'text-xs opacity-50' }, t('aiProvider.keyNotSet')),
    },
    { title: t('aiProvider.modelCount'), key: 'modelCount', width: 76 },
    {
      title: t('aiProvider.status'),
      key: 'enabled',
      width: 82,
      render: (row) => h(DictTag, { code: 'common_status', value: row.enabled }),
    },
    { title: t('aiProvider.sort'), key: 'sortOrder', width: 56 },
    {
      title: t('aiProvider.createdAt'),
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

const modelColumns = computed<DataTableColumns<AiModel>>(() => {
  const busy = modelsLoading.value || deletingModelId.value !== null || modelSubmitting.value
  return [
    {
      title: t('aiProvider.modelCode'),
      key: 'modelCode',
      minWidth: 140,
      render: (row) => h('code', { class: 'break-all text-xs' }, row.modelCode),
    },
    {
      title: t('aiProvider.displayName'),
      key: 'displayName',
      minWidth: 120,
      render: (row) => h('span', { class: 'break-words' }, row.displayName),
    },
    {
      title: t('aiProvider.status'),
      key: 'enabled',
      width: 82,
      render: (row) => h(DictTag, { code: 'common_status', value: row.enabled }),
    },
    { title: t('aiProvider.sort'), key: 'sortOrder', width: 56 },
    {
      title: t('aiProvider.actions'),
      key: 'actions',
      width: 150,
      render: (row) => {
        if (!store.hasPermission('ai:provider:update')) return null
        return h('div', { class: 'flex items-center gap-1 whitespace-nowrap' }, [
          h(
            NButton,
            {
              size: 'tiny',
              type: 'primary',
              disabled: busy,
              onClick: () => openModelEditor(row),
            },
            { icon: () => h(Pencil, { size: 14 }), default: () => t('common.edit') },
          ),
          h(
            NPopconfirm,
            { onPositiveClick: () => { void removeModel(row) }, positiveButtonProps: { type: 'error' } },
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
              default: () => t('aiProvider.modelDeleteConfirm', { name: row.displayName }),
            },
          ),
        ])
      },
    },
  ]
})

async function loadData(force = true): Promise<void> {
  if (loading.value) return
  loading.value = true
  try {
    if (!await ensureAccess('ai:provider:list', force)) return
    const res = await pageAiProvidersApi({
      ...pageQuery,
      ...(filters.providerName.trim() ? { providerName: filters.providerName.trim() } : {}),
      ...(filters.providerCode.trim() ? { providerCode: filters.providerCode.trim() } : {}),
      ...(filters.enabled !== '' ? { enabled: Number(filters.enabled) as AiEnabled } : {}),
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

function search(): void {
  if (loading.value) return
  pageQuery.current = 1
  void loadData()
}

function resetFilters(): void {
  Object.assign(filters, { providerName: '', providerCode: '', enabled: '' })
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

function openEditor(row?: AiProvider): void {
  if (loading.value) return
  if (!store.hasPermission(row ? 'ai:provider:update' : 'ai:provider:add')) return
  editing.value = row ? { ...row } : null
  Object.assign(draft, emptyProviderForm(), row
    ? {
        providerCode: row.providerCode,
        providerName: row.providerName,
        logoUrl: row.logoUrl ?? '',
        baseUrl: row.baseUrl,
        enabled: row.enabled,
        sortOrder: row.sortOrder,
        remark: row.remark ?? '',
      }
    : {})
  attempted.value = false
  dialogVisible.value = true
}

function closeEditor(): void {
  if (!submitting.value) dialogVisible.value = false
}

function onClearKeyChange(checked: boolean): void {
  if (checked) draft.apiKey = ''
}

async function saveProvider(): Promise<void> {
  if (submitting.value) return
  attempted.value = true
  if (Object.keys(validateProvider(draft)).length) return
  submitting.value = true
  try {
    if (!await ensureMutationAccess(editPermission.value)) return
    const payload = {
      providerCode: draft.providerCode.trim(),
      providerName: draft.providerName.trim(),
      logoUrl: draft.logoUrl.trim(),
      baseUrl: draft.baseUrl.trim(),
      enabled: draft.enabled,
      sortOrder: draft.sortOrder,
      remark: draft.remark.trim(),
      ...(draft.apiKey.trim() ? { apiKey: draft.apiKey.trim() } : {}),
      ...(editing.value && draft.clearApiKey ? { clearApiKey: true } : {}),
    }
    if (editing.value) {
      await updateAiProviderApi({ id: editing.value.id, ...payload })
      toast.success(t('aiProvider.updateSuccess'))
    } else {
      await createAiProviderApi(payload)
      toast.success(t('aiProvider.createSuccess'))
    }
    dialogVisible.value = false
    if (await ensureAccess()) await loadData(false)
  } catch {
    // 保留草稿，便于修正业务校验或唯一性冲突
  } finally {
    submitting.value = false
  }
}

async function removeProvider(row: AiProvider): Promise<void> {
  if (deletingId.value !== null) return
  deletingId.value = row.id
  try {
    if (!await ensureMutationAccess('ai:provider:delete')) return
    await deleteAiProviderApi(row.id)
    toast.success(t('aiProvider.deleteSuccess'))
    if (drawerProvider.value?.id === row.id) drawerProvider.value = null
    if (await ensureAccess()) await loadData(false)
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    deletingId.value = null
  }
}

async function testConnection(row: AiProvider): Promise<void> {
  if (testingId.value !== null) return
  testingId.value = row.id
  try {
    if (!await ensureMutationAccess('ai:provider:test')) return
    const result = await testAiProviderApi(row.id)
    if (result.ok) {
      toast.success(t('aiProvider.testOk', { ms: result.latencyMs }))
    } else {
      toast.error(t('aiProvider.testFail', { message: result.message || t('aiProvider.testNoModel') }))
    }
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    testingId.value = null
  }
}

async function openModels(row: AiProvider): Promise<void> {
  drawerProvider.value = row
  modelAttempted.value = false
  await loadModels(true)
}

function closeModels(): void {
  if (modelSubmitting.value || deletingModelId.value !== null) return
  drawerProvider.value = null
  models.value = []
}

async function loadModels(force = true): Promise<void> {
  const provider = drawerProvider.value
  if (!provider || modelsLoading.value) return
  modelsLoading.value = true
  try {
    if (!await ensureAccess('ai:provider:update', force)) return
    models.value = await listAiModelsApi(provider.id)
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    modelsLoading.value = false
  }
}

function openModelEditor(row?: AiModel): void {
  if (!drawerProvider.value) return
  if (!store.hasPermission('ai:provider:update')) return
  editingModel.value = row ? { ...row } : null
  Object.assign(modelDraft, emptyModelForm(), row
    ? {
        modelCode: row.modelCode,
        displayName: row.displayName,
        enabled: row.enabled,
        sortOrder: row.sortOrder,
      }
    : {})
  modelAttempted.value = false
  modelDialogVisible.value = true
}

function closeModelEditor(): void {
  if (!modelSubmitting.value) modelDialogVisible.value = false
}

async function saveModel(): Promise<void> {
  const provider = drawerProvider.value
  if (!provider || modelSubmitting.value) return
  modelAttempted.value = true
  if (Object.keys(validateModel(modelDraft)).length) return
  modelSubmitting.value = true
  try {
    if (!await ensureMutationAccess('ai:provider:update')) return
    const payload = {
      modelCode: modelDraft.modelCode.trim(),
      displayName: modelDraft.displayName.trim(),
      enabled: modelDraft.enabled,
      sortOrder: modelDraft.sortOrder,
    }
    if (editingModel.value) {
      await updateAiModelApi(provider.id, { id: editingModel.value.id, ...payload })
      toast.success(t('aiProvider.modelUpdateSuccess'))
    } else {
      await createAiModelApi(provider.id, payload)
      toast.success(t('aiProvider.modelCreateSuccess'))
    }
    modelDialogVisible.value = false
    if (await ensureAccess()) await loadModels(false)
  } catch {
    // 保留草稿，便于修正唯一性冲突
  } finally {
    modelSubmitting.value = false
  }
}

async function removeModel(row: AiModel): Promise<void> {
  const provider = drawerProvider.value
  if (!provider || deletingModelId.value !== null) return
  deletingModelId.value = row.id
  try {
    if (!await ensureMutationAccess('ai:provider:update')) return
    await deleteAiModelApi(provider.id, row.id)
    toast.success(t('aiProvider.modelDeleteSuccess'))
    if (await ensureAccess()) await loadModels(false)
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    deletingModelId.value = null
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
        <div class="min-w-0">
          <h2 class="flex items-center gap-2 text-base font-semibold">
            <component :is="pageIcon" v-if="pageIcon" :size="18" />
            {{ t('aiProvider.title') }}
          </h2>
          <p class="mt-1 text-xs text-base-content/50">{{ t('aiProvider.subtitle') }}</p>
        </div>
        <div class="flex flex-wrap items-center gap-2">
          <NButton v-permission="'ai:provider:add'" type="primary" size="small" :disabled="loading" @click="openEditor()">
            <template #icon><Plus :size="16" /></template>
            {{ t('aiProvider.add') }}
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
            v-model:value="filters.providerName"
            class="w-full"
            size="small"
            clearable
            :disabled="loading"
            :placeholder="t('aiProvider.searchName')"
            :aria-label="t('aiProvider.searchName')"
          />
        </div>
        <div class="w-full sm:w-44">
          <NInput
            v-model:value="filters.providerCode"
            class="w-full"
            size="small"
            clearable
            :disabled="loading"
            :placeholder="t('aiProvider.searchCode')"
            :aria-label="t('aiProvider.searchCode')"
          />
        </div>
        <div class="w-full sm:w-32">
          <NSelect
            :value="filters.enabled === '' ? '' : Number(filters.enabled)"
            :options="filterEnabledOptions"
            class="w-full"
            size="small"
            clearable
            :disabled="loading"
            :aria-label="t('aiProvider.status')"
            @update:value="(value: string | number | null) => {
              filters.enabled = value === 1 ? '1' : value === 0 ? '0' : ''
              search()
            }"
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
        :row-key="(row: AiProvider) => row.id"
        @update:page="onPageChange"
        @update:page-size="onPageSizeChange"
      >
        <template #empty>
          <div class="py-10 text-center text-sm opacity-60">
            {{ hasFilters ? t('aiProvider.noMatches') : t('aiProvider.noData') }}
          </div>
        </template>
      </NDataTable>
    </div>

    <NModal
      :show="dialogVisible"
      preset="card"
      :title="editing ? t('aiProvider.edit') : t('aiProvider.add')"
      :closable="!submitting"
      :mask-closable="!submitting"
      style="width: 560px; max-width: 92vw"
      @update:show="(value: boolean) => { if (!value) closeEditor() }"
    >
      <NForm label-placement="top" @submit.prevent="saveProvider">
        <div class="grid grid-cols-1 items-start gap-4 sm:grid-cols-2">
          <NFormItem
            :label="t('aiProvider.providerName')"
            :validation-status="errors.providerName ? 'error' : undefined"
            :feedback="providerFeedback('providerName')"
          >
            <NInput
              v-model:value="draft.providerName"
              maxlength="64"
              clearable
              :disabled="submitting"
              :placeholder="t('aiProvider.namePlaceholder')"
            />
          </NFormItem>
          <NFormItem
            :label="t('aiProvider.providerCode')"
            :validation-status="errors.providerCode ? 'error' : undefined"
            :feedback="providerFeedback('providerCode') || (editing ? t('aiProvider.codeLocked') : t('aiProvider.codeHint'))"
          >
            <NInput
              v-model:value="draft.providerCode"
              maxlength="64"
              clearable
              :disabled="submitting || editing !== null"
              :placeholder="t('aiProvider.codePlaceholder')"
            />
          </NFormItem>
        </div>

        <NFormItem
          :label="t('aiProvider.baseUrl')"
          :validation-status="errors.baseUrl ? 'error' : undefined"
          :feedback="providerFeedback('baseUrl') || t('aiProvider.baseUrlHint')"
        >
          <NInput
            v-model:value="draft.baseUrl"
            maxlength="255"
            clearable
            :disabled="submitting"
            :placeholder="t('aiProvider.baseUrlPlaceholder')"
          />
        </NFormItem>

        <NFormItem
          :label="t('aiProvider.logoUrl')"
          :validation-status="errors.logoUrl ? 'error' : undefined"
          :feedback="providerFeedback('logoUrl') || t('aiProvider.logoUrlHint')"
        >
          <div class="flex w-full items-center gap-2">
            <ProviderLogo :name="draft.providerName" :logo-url="draft.logoUrl" :size="32" />
            <NInput
              v-model:value="draft.logoUrl"
              maxlength="255"
              clearable
              :disabled="submitting"
              :placeholder="t('aiProvider.logoUrlPlaceholder')"
            />
          </div>
        </NFormItem>

        <NFormItem
          :label="t('aiProvider.apiKey')"
          :validation-status="errors.apiKey ? 'error' : undefined"
          :feedback="providerFeedback('apiKey') || t('aiProvider.apiKeyHint')"
        >
          <div class="flex w-full flex-col gap-2">
            <NInput
              v-model:value="draft.apiKey"
              type="password"
              show-password-on="click"
              maxlength="512"
              clearable
              :disabled="submitting || draft.clearApiKey"
              :placeholder="editing ? t('aiProvider.apiKeyPlaceholder') : ''"
            />
            <div v-if="editing?.hasApiKey" class="flex flex-wrap items-center gap-3">
              <code class="text-xs opacity-60">{{ editing.apiKeyMasked || '******' }}</code>
              <NCheckbox
                :checked="draft.clearApiKey"
                :disabled="submitting"
                @update:checked="(checked: boolean) => { draft.clearApiKey = checked; onClearKeyChange(checked) }"
              >
                {{ t('aiProvider.clearApiKey') }}
              </NCheckbox>
            </div>
          </div>
        </NFormItem>

        <div class="grid grid-cols-1 items-start gap-4 sm:grid-cols-2">
          <NFormItem
            :label="t('aiProvider.status')"
            :validation-status="errors.enabled ? 'error' : undefined"
            :feedback="providerFeedback('enabled')"
          >
            <NRadioGroup v-model:value="draft.enabled" :disabled="submitting">
              <NRadio v-for="option in enabledOptions" :key="option.value" :value="option.value">
                {{ option.label }}
              </NRadio>
            </NRadioGroup>
          </NFormItem>
          <NFormItem
            :label="t('aiProvider.sort')"
            :validation-status="errors.sortOrder ? 'error' : undefined"
            :feedback="providerFeedback('sortOrder')"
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
          :label="t('aiProvider.remark')"
          :validation-status="errors.remark ? 'error' : undefined"
          :feedback="providerFeedback('remark')"
        >
          <NInput
            v-model:value="draft.remark"
            type="textarea"
            clearable
            :rows="3"
            maxlength="255"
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
          <NButton v-permission="editPermission" type="primary" :loading="submitting" @click="saveProvider">
            <template #icon><Save :size="16" /></template>
            {{ t('common.confirm') }}
          </NButton>
        </div>
      </template>
    </NModal>

    <NDrawer
      :show="drawerProvider !== null"
      placement="right"
      :width="720"
      @update:show="(value: boolean) => { if (!value) closeModels() }"
    >
      <NDrawerContent :native-scrollbar="false" closable>
        <template #header>
          <div class="flex min-w-0 items-center gap-2">
            <ProviderLogo
              :name="drawerProvider?.providerName"
              :logo-url="drawerProvider?.logoUrl"
              :size="28"
            />
            <div class="flex min-w-0 flex-col gap-0.5">
              <span class="truncate text-base font-semibold">{{ drawerProvider?.providerName }}</span>
              <code class="truncate text-xs opacity-60">{{ drawerProvider?.providerCode }} · {{ drawerProvider?.baseUrl }}</code>
            </div>
          </div>
        </template>

        <div class="flex flex-col gap-3">
          <div class="flex flex-wrap items-center justify-between gap-2">
            <span class="text-sm opacity-60">{{ t('aiProvider.models') }}</span>
            <NButton
              v-permission="'ai:provider:update'"
              type="primary"
              size="small"
              :disabled="modelsLoading"
              @click="openModelEditor()"
            >
              <template #icon><Plus :size="16" /></template>
              {{ t('aiProvider.addModel') }}
            </NButton>
          </div>

          <div class="min-h-64">
            <NDataTable
              size="small"
              :data="models"
              :columns="modelColumns"
              :loading="modelsLoading"
              :row-key="(row: AiModel) => row.id"
            >
              <template #empty>
                <div class="py-10 text-center text-sm opacity-60">{{ t('aiProvider.emptyModels') }}</div>
              </template>
            </NDataTable>
          </div>
        </div>
      </NDrawerContent>
    </NDrawer>

    <NModal
      :show="modelDialogVisible"
      preset="card"
      :title="editingModel ? t('aiProvider.editModel') : t('aiProvider.addModel')"
      :closable="!modelSubmitting"
      :mask-closable="!modelSubmitting"
      style="width: 520px; max-width: 92vw"
      @update:show="(value: boolean) => { if (!value) closeModelEditor() }"
    >
      <NForm label-placement="top" @submit.prevent="saveModel">
        <NFormItem
          :label="t('aiProvider.modelCode')"
          :validation-status="modelErrors.modelCode ? 'error' : undefined"
          :feedback="modelFeedback('modelCode') || t('aiProvider.modelCodeHint')"
        >
          <NInput
            v-model:value="modelDraft.modelCode"
            maxlength="128"
            clearable
            :disabled="modelSubmitting"
            :placeholder="t('aiProvider.modelCodePlaceholder')"
          />
        </NFormItem>
        <NFormItem
          :label="t('aiProvider.displayName')"
          :validation-status="modelErrors.displayName ? 'error' : undefined"
          :feedback="modelFeedback('displayName')"
        >
          <NInput
            v-model:value="modelDraft.displayName"
            maxlength="64"
            clearable
            :disabled="modelSubmitting"
            :placeholder="t('aiProvider.displayNamePlaceholder')"
          />
        </NFormItem>
        <div class="grid grid-cols-1 items-start gap-4 sm:grid-cols-2">
          <NFormItem
            :label="t('aiProvider.status')"
            :validation-status="modelErrors.enabled ? 'error' : undefined"
            :feedback="modelFeedback('enabled')"
          >
            <NRadioGroup v-model:value="modelDraft.enabled" :disabled="modelSubmitting">
              <NRadio v-for="option in enabledOptions" :key="option.value" :value="option.value">
                {{ option.label }}
              </NRadio>
            </NRadioGroup>
          </NFormItem>
          <NFormItem
            :label="t('aiProvider.sort')"
            :validation-status="modelErrors.sortOrder ? 'error' : undefined"
            :feedback="modelFeedback('sortOrder')"
          >
            <NInputNumber
              :value="modelDraft.sortOrder"
              :min="0"
              :max="9999"
              :step="1"
              :precision="0"
              class="w-full"
              :disabled="modelSubmitting"
              @update:value="(value: number | null) => { modelDraft.sortOrder = value ?? 0 }"
            />
          </NFormItem>
        </div>
      </NForm>

      <template #footer>
        <div class="flex flex-wrap justify-end gap-2">
          <NButton :disabled="modelSubmitting" @click="closeModelEditor">
            <template #icon><X :size="16" /></template>
            {{ t('common.cancel') }}
          </NButton>
          <NButton v-permission="'ai:provider:update'" type="primary" :loading="modelSubmitting" @click="saveModel">
            <template #icon><Save :size="16" /></template>
            {{ t('common.confirm') }}
          </NButton>
        </div>
      </template>
    </NModal>
  </NCard>
</template>
