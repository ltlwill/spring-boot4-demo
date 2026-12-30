<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue'
import { toast } from 'vue-sonner'
import dayjs from 'dayjs'
import { Download, Eraser, Eye, RefreshCw, RotateCcw, Search, Trash2 } from 'lucide-vue-next'
import {
  NButton,
  NCard,
  NDataTable,
  NDatePicker,
  NDescriptions,
  NDescriptionsItem,
  NDrawer,
  NDrawerContent,
  NInput,
  NPopconfirm,
  NSelect,
  NTag,
} from 'naive-ui'
import type { DataTableColumns, PaginationProps, SelectOption } from 'naive-ui'
import {
  cleanOperLogsApi,
  deleteOperLogApi,
  exportOperLogsApi,
  getOperLogApi,
  pageOperLogsApi,
} from '@/api/operLog'
import type { OperLogFilterQuery, SysOperLog } from '@/api/operLog'
import { usePageAccess } from '@/composables/usePageAccess'
import { useMenuIcon } from '@/composables/useMenuIcon'
import { t } from '@/i18n'
import type { MessageKey } from '@/i18n'
import {
  AUDIT_PICKER_FORMAT,
  AUDIT_TIME_FORMAT,
  buildOperLogQuery,
  readExportError,
  saveBlob,
} from '@/utils/audit-log'

const { store, ensureAccess, ensureMutationAccess } = usePageAccess('oper-log:list')
const pageIcon = useMenuIcon()
const loading = ref(false)
const exporting = ref(false)
const cleaning = ref(false)
const deletingId = ref<number | null>(null)
const tableData = ref<SysOperLog[]>([])
const total = ref(0)
const pageQuery = reactive({ current: 1, size: 10 })
const filters = reactive({ username: '', module: '', operType: '', status: '' })
const timeRange = ref<[number, number] | null>(null)
const appliedQuery = ref<OperLogFilterQuery>({})
const hasFilters = computed(() => Object.keys(appliedQuery.value).length > 0)
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageQuery.size)))

const detail = ref<SysOperLog | null>(null)
const detailLoading = ref(false)
let detailRequestId = 0

const operTypeOptions = computed<SelectOption[]>(() => [
  { label: t('operLogPage.allOperTypes'), value: '' },
  { label: t('operLogPage.typeCreate'), value: '1' },
  { label: t('operLogPage.typeUpdate'), value: '2' },
  { label: t('operLogPage.typeDelete'), value: '3' },
  { label: t('operLogPage.typeGrant'), value: '4' },
  { label: t('operLogPage.typeExport'), value: '5' },
  { label: t('operLogPage.typeOther'), value: '6' },
  { label: t('operLogPage.typeImport'), value: '7' },
])
const statusOptions = computed<SelectOption[]>(() => [
  { label: t('operLogPage.allStatuses'), value: '' },
  { label: t('operLogPage.success'), value: '1' },
  { label: t('operLogPage.failed'), value: '0' },
])
const pagination = computed<PaginationProps>(() => ({
  page: pageQuery.current,
  pageSize: pageQuery.size,
  itemCount: total.value,
  showSizePicker: true,
  pageSizes: [10, 20, 50, 100],
  prefix: () => t('user.total', { total: total.value }),
}))

const OPER_TYPE_KEYS: Record<number, MessageKey> = {
  1: 'operLogPage.typeCreate',
  2: 'operLogPage.typeUpdate',
  3: 'operLogPage.typeDelete',
  4: 'operLogPage.typeGrant',
  5: 'operLogPage.typeExport',
  6: 'operLogPage.typeOther',
  7: 'operLogPage.typeImport',
}

function formatTime(value?: string | null): string {
  return value ? dayjs(value).format(AUDIT_TIME_FORMAT) : '-'
}

function displayText(value?: string | number | null): string {
  if (value === null || value === undefined) return '-'
  const text = String(value)
  return text.trim() ? text : '-'
}

function operTypeMeta(value?: number | null): { text: string; type: 'default' | 'info' | 'success' | 'warning' | 'error' } {
  const key = value === undefined || value === null ? undefined : OPER_TYPE_KEYS[value]
  if (!key) return { text: '-', type: 'default' }
  const type = value === 1 ? 'success'
    : value === 2 ? 'info'
      : value === 3 ? 'error'
        : value === 4 ? 'warning'
          : value === 7 ? 'success'
            : 'default'
  return { text: t(key), type }
}

function statusMeta(value?: number | null): { text: string; type: 'default' | 'success' | 'error' } {
  if (value === 1) return { text: t('operLogPage.success'), type: 'success' }
  if (value === 0) return { text: t('operLogPage.failed'), type: 'error' }
  return { text: '-', type: 'default' }
}

function durationText(value?: number | null): string {
  return value === null || value === undefined ? '-' : `${value} ms`
}

function normalizeSelectValue(value: string | number | null): string {
  return value === null || value === undefined ? '' : String(value)
}

function onOperTypeFilterChange(value: string | number | null): void {
  filters.operType = normalizeSelectValue(value)
}

function onStatusFilterChange(value: string | number | null): void {
  filters.status = normalizeSelectValue(value)
}

const columns = computed<DataTableColumns<SysOperLog>>(() => {
  const busy = loading.value || deletingId.value !== null || cleaning.value || exporting.value
  const actions: DataTableColumns<SysOperLog>[number] = {
    title: t('operLogPage.actions'),
    key: 'actions',
    width: 150,
    fixed: 'right',
    render: (row) => {
      const buttons = [
        h(
          NButton,
          {
            size: 'tiny',
            type: 'primary',
            disabled: busy,
            onClick: () => { void openDetail(row) },
          },
          { icon: () => h(Eye, { size: 14 }), default: () => t('operLogPage.detail') },
        ),
      ]
      if (store.hasPermission('oper-log:delete')) {
        buttons.push(
          h(
            NPopconfirm,
            { onPositiveClick: () => { void removeLog(row) }, positiveButtonProps: { type: 'error' } },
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
              default: () => t('operLogPage.deleteConfirm'),
            },
          ),
        )
      }
      return h('div', { class: 'flex items-center gap-1 whitespace-nowrap' }, buttons)
    },
  }
  return [
    {
      title: t('operLogPage.time'),
      key: 'operTime',
      width: 165,
      fixed: 'left',
      render: (row) => formatTime(row.operTime),
    },
    {
      title: t('operLogPage.username'),
      key: 'username',
      width: 136,
      render: (row) => h('div', { class: 'flex min-w-0 flex-col gap-0.5' }, [
        h('span', { class: 'break-all font-medium' }, displayText(row.username)),
        row.userId !== null && row.userId !== undefined
          ? h('span', { class: 'text-xs opacity-50' }, `ID: ${row.userId}`)
          : null,
      ]),
    },
    {
      title: t('operLogPage.module'),
      key: 'module',
      width: 120,
      render: (row) => h('span', { class: 'break-words' }, displayText(row.module)),
    },
    {
      title: t('operLogPage.action'),
      key: 'action',
      width: 140,
      render: (row) => h('span', { class: 'break-words' }, displayText(row.action)),
    },
    {
      title: t('operLogPage.operType'),
      key: 'operType',
      width: 90,
      render: (row) => {
        const meta = operTypeMeta(row.operType)
        return h(NTag, { size: 'small', type: meta.type }, { default: () => meta.text })
      },
    },
    {
      title: t('operLogPage.status'),
      key: 'status',
      width: 80,
      render: (row) => {
        const meta = statusMeta(row.status)
        return h(NTag, { size: 'small', type: meta.type }, { default: () => meta.text })
      },
    },
    {
      title: t('operLogPage.clientIp'),
      key: 'clientIp',
      width: 132,
      render: (row) => h('span', { class: 'break-all text-xs' }, displayText(row.clientIp)),
    },
    {
      title: t('operLogPage.duration'),
      key: 'durationMs',
      width: 88,
      render: (row) => durationText(row.durationMs),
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
    if (!await ensureAccess('oper-log:list', force)) return
    const res = await pageOperLogsApi({
      ...pageQuery,
      ...appliedQuery.value,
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
  appliedQuery.value = buildOperLogQuery(filters, timeRange.value)
  void loadData()
}

function resetFilters(): void {
  Object.assign(filters, { username: '', module: '', operType: '', status: '' })
  timeRange.value = null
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

async function exportLogs(): Promise<void> {
  if (exporting.value) return
  exporting.value = true
  try {
    if (!await ensureAccess('oper-log:export')) return
    const blob = await exportOperLogsApi(appliedQuery.value)
    const error = await readExportError(blob)
    if (error !== null) throw new Error(error || t('operLogPage.exportFailed'))
    saveBlob(blob, 'oper-logs.csv')
    toast.success(t('operLogPage.exportSuccess'))
  } catch (error) {
    toast.error((error as Error)?.message || t('operLogPage.exportFailed'))
  } finally {
    exporting.value = false
  }
}

async function cleanLogs(all: boolean): Promise<void> {
  if (cleaning.value) return
  cleaning.value = true
  try {
    if (!await ensureMutationAccess('oper-log:clean')) return
    const count = await cleanOperLogsApi(all ? {} : appliedQuery.value)
    toast.success(t(all ? 'operLogPage.cleanAllSuccess' : 'operLogPage.cleanFilteredSuccess', { count }))
    closeDetail()
    pageQuery.current = 1
    if (await ensureAccess()) await loadData(false)
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    cleaning.value = false
  }
}

async function removeLog(row: SysOperLog): Promise<void> {
  if (deletingId.value !== null) return
  deletingId.value = row.id
  try {
    if (!await ensureMutationAccess('oper-log:delete')) return
    await deleteOperLogApi(row.id)
    toast.success(t('operLogPage.deleteSuccess'))
    if (detail.value?.id === row.id) closeDetail()
    if (tableData.value.length === 1 && pageQuery.current > 1) pageQuery.current--
    if (await ensureAccess()) await loadData(false)
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    deletingId.value = null
  }
}

async function openDetail(row: SysOperLog): Promise<void> {
  const current = ++detailRequestId
  detail.value = row
  detailLoading.value = true
  try {
    if (!await ensureAccess('oper-log:list', false, () => current === detailRequestId)) return
    const res = await getOperLogApi(row.id)
    if (current !== detailRequestId) return
    detail.value = res
  } catch {
    // 详情刷新失败时保留列表行数据
  } finally {
    if (current === detailRequestId) detailLoading.value = false
  }
}

function closeDetail(): void {
  detailRequestId += 1
  detail.value = null
  detailLoading.value = false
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
          {{ t('operLogPage.list') }}
        </h2>
        <div class="flex flex-wrap items-center gap-2">
          <NButton type="primary" size="small" :disabled="loading || exporting" @click="exportLogs">
            <template #icon>
              <RefreshCw v-if="exporting" :size="16" class="animate-spin" />
              <Download v-else :size="16" />
            </template>
            {{ t('operLogPage.export') }}
          </NButton>
          <NPopconfirm
            :positive-button-props="{ type: 'error' }"
            @positive-click="cleanLogs(false)"
          >
            <template #trigger>
              <NButton type="primary" size="small" :disabled="loading || cleaning || exporting || !hasFilters">
                <template #icon><Eraser :size="16" /></template>
                {{ t('operLogPage.cleanFiltered') }}
              </NButton>
            </template>
            {{ t('operLogPage.cleanFilteredConfirm') }}
          </NPopconfirm>
          <NPopconfirm
            :positive-button-props="{ type: 'error' }"
            @positive-click="cleanLogs(true)"
          >
            <template #trigger>
              <NButton type="primary" size="small" :disabled="loading || cleaning || exporting">
                <template #icon>
                  <RefreshCw v-if="cleaning" :size="16" class="animate-spin" />
                  <Trash2 v-else :size="16" />
                </template>
                {{ t('operLogPage.cleanAll') }}
              </NButton>
            </template>
            {{ t('operLogPage.cleanAllConfirm') }}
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
            v-model:value="filters.username"
            class="w-full"
            size="small"
            clearable
            :disabled="loading"
            :placeholder="t('operLogPage.usernamePlaceholder')"
            :aria-label="t('operLogPage.username')"
          />
        </div>
        <div class="w-full sm:w-40">
          <NInput
            v-model:value="filters.module"
            class="w-full"
            size="small"
            clearable
            :disabled="loading"
            :placeholder="t('operLogPage.modulePlaceholder')"
            :aria-label="t('operLogPage.module')"
          />
        </div>
        <div class="w-full sm:w-32">
          <NSelect
            :value="filters.operType"
            :options="operTypeOptions"
            class="w-full"
            size="small"
            clearable
            :disabled="loading"
            :placeholder="t('operLogPage.operType')"
            :aria-label="t('operLogPage.operType')"
            @update:value="onOperTypeFilterChange"
          />
        </div>
        <div class="w-full sm:w-32">
          <NSelect
            :value="filters.status"
            :options="statusOptions"
            class="w-full"
            size="small"
            clearable
            :disabled="loading"
            :placeholder="t('operLogPage.status')"
            :aria-label="t('operLogPage.status')"
            @update:value="onStatusFilterChange"
          />
        </div>
        <div class="w-full sm:w-[340px]">
          <NDatePicker
            v-model:value="timeRange"
            class="w-full"
            type="datetimerange"
            size="small"
            clearable
            :disabled="loading"
            :format="AUDIT_PICKER_FORMAT"
            :start-placeholder="t('operLogPage.startPlaceholder')"
            :end-placeholder="t('operLogPage.endPlaceholder')"
            :aria-label="t('operLogPage.time')"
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
        :row-key="(row: SysOperLog) => row.id"
        @update:page="onPageChange"
        @update:page-size="onPageSizeChange"
      >
        <template #empty>
          <div class="py-10 text-center text-sm opacity-60">
            {{ hasFilters ? t('operLogPage.noMatches') : t('operLogPage.noData') }}
          </div>
        </template>
      </NDataTable>
    </div>

    <NDrawer
      :show="detail !== null"
      placement="right"
      :width="720"
      @update:show="(value: boolean) => { if (!value) closeDetail() }"
    >
      <NDrawerContent :native-scrollbar="false" closable>
        <template #header>
          <div class="flex min-w-0 items-center gap-2">
            <span class="truncate text-base font-semibold">{{ t('operLogPage.detailTitle') }}</span>
            <RefreshCw v-if="detailLoading" :size="14" class="animate-spin opacity-60" />
          </div>
        </template>

        <NDescriptions v-if="detail" bordered label-placement="left" :column="1" size="small">
          <NDescriptionsItem :label="t('operLogPage.time')">
            {{ formatTime(detail.operTime) }}
          </NDescriptionsItem>
          <NDescriptionsItem :label="t('operLogPage.userId')">
            {{ displayText(detail.userId) }}
          </NDescriptionsItem>
          <NDescriptionsItem :label="t('operLogPage.username')">
            {{ displayText(detail.username) }}
          </NDescriptionsItem>
          <NDescriptionsItem :label="t('operLogPage.module')">
            {{ displayText(detail.module) }}
          </NDescriptionsItem>
          <NDescriptionsItem :label="t('operLogPage.action')">
            {{ displayText(detail.action) }}
          </NDescriptionsItem>
          <NDescriptionsItem :label="t('operLogPage.operType')">
            <NTag size="small" :type="operTypeMeta(detail.operType).type">
              {{ operTypeMeta(detail.operType).text }}
            </NTag>
          </NDescriptionsItem>
          <NDescriptionsItem :label="t('operLogPage.status')">
            <NTag size="small" :type="statusMeta(detail.status).type">
              {{ statusMeta(detail.status).text }}
            </NTag>
          </NDescriptionsItem>
          <NDescriptionsItem :label="t('operLogPage.method')">
            <span class="break-all text-xs">{{ displayText(detail.method) }}</span>
          </NDescriptionsItem>
          <NDescriptionsItem :label="t('operLogPage.requestMethod')">
            {{ displayText(detail.requestMethod) }}
          </NDescriptionsItem>
          <NDescriptionsItem :label="t('operLogPage.requestUrl')">
            <span class="break-all text-xs">{{ displayText(detail.requestUrl) }}</span>
          </NDescriptionsItem>
          <NDescriptionsItem :label="t('operLogPage.requestParams')">
            <div class="max-h-60 overflow-y-auto whitespace-pre-wrap break-all rounded bg-black/5 p-2 font-mono text-xs">
              {{ displayText(detail.requestParams) }}
            </div>
          </NDescriptionsItem>
          <NDescriptionsItem :label="t('operLogPage.responseMessage')">
            <span class="break-words">{{ displayText(detail.responseMessage) }}</span>
          </NDescriptionsItem>
          <NDescriptionsItem :label="t('operLogPage.errorMessage')">
            <span class="break-words">{{ displayText(detail.errorMessage) }}</span>
          </NDescriptionsItem>
          <NDescriptionsItem :label="t('operLogPage.clientIp')">
            {{ displayText(detail.clientIp) }}
          </NDescriptionsItem>
          <NDescriptionsItem :label="t('operLogPage.duration')">
            {{ durationText(detail.durationMs) }}
          </NDescriptionsItem>
          <NDescriptionsItem :label="t('operLogPage.userAgent')">
            <span class="break-all text-xs">{{ displayText(detail.userAgent) }}</span>
          </NDescriptionsItem>
        </NDescriptions>
      </NDrawerContent>
    </NDrawer>
  </NCard>
</template>
