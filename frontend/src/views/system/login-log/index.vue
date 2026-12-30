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
  cleanLoginLogsApi,
  deleteLoginLogApi,
  exportLoginLogsApi,
  getLoginLogApi,
  pageLoginLogsApi,
} from '@/api/loginLog'
import type { LoginLogFilterQuery, SysLoginLog } from '@/api/loginLog'
import { usePageAccess } from '@/composables/usePageAccess'
import { useMenuIcon } from '@/composables/useMenuIcon'
import { t } from '@/i18n'
import {
  AUDIT_PICKER_FORMAT,
  AUDIT_TIME_FORMAT,
  buildLoginLogQuery,
  readExportError,
  saveBlob,
} from '@/utils/audit-log'

const { store, ensureAccess, ensureMutationAccess } = usePageAccess('login-log:list')
const pageIcon = useMenuIcon()
const loading = ref(false)
const exporting = ref(false)
const cleaning = ref(false)
const deletingId = ref<number | null>(null)
const tableData = ref<SysLoginLog[]>([])
const total = ref(0)
const pageQuery = reactive({ current: 1, size: 10 })
const filters = reactive({ username: '', eventType: '', authType: '', status: '' })
const timeRange = ref<[number, number] | null>(null)
const appliedQuery = ref<LoginLogFilterQuery>({})
const hasFilters = computed(() => Object.keys(appliedQuery.value).length > 0)
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageQuery.size)))

const detail = ref<SysLoginLog | null>(null)
const detailLoading = ref(false)
let detailRequestId = 0

const eventTypeOptions = computed<SelectOption[]>(() => [
  { label: t('loginLogPage.allEventTypes'), value: '' },
  { label: t('loginLogPage.eventLogin'), value: '1' },
  { label: t('loginLogPage.eventLogout'), value: '2' },
])
const authTypeOptions = computed<SelectOption[]>(() => [
  { label: t('loginLogPage.allAuthTypes'), value: '' },
  { label: t('loginLogPage.authPassword'), value: '1' },
  { label: t('loginLogPage.authWecom'), value: '2' },
  { label: t('loginLogPage.authSession'), value: '3' },
])
const statusOptions = computed<SelectOption[]>(() => [
  { label: t('loginLogPage.allStatuses'), value: '' },
  { label: t('loginLogPage.success'), value: '1' },
  { label: t('loginLogPage.failed'), value: '0' },
])
const pagination = computed<PaginationProps>(() => ({
  page: pageQuery.current,
  pageSize: pageQuery.size,
  itemCount: total.value,
  showSizePicker: true,
  pageSizes: [10, 20, 50, 100],
  prefix: () => t('user.total', { total: total.value }),
}))

function formatTime(value?: string | null): string {
  return value ? dayjs(value).format(AUDIT_TIME_FORMAT) : '-'
}

function displayText(value?: string | number | null): string {
  if (value === null || value === undefined) return '-'
  const text = String(value)
  return text.trim() ? text : '-'
}

function eventTypeMeta(value?: number | null): { text: string; type: 'default' | 'info' } {
  if (value === 1) return { text: t('loginLogPage.eventLogin'), type: 'info' }
  if (value === 2) return { text: t('loginLogPage.eventLogout'), type: 'default' }
  return { text: '-', type: 'default' }
}

function authTypeText(value?: number | null): string {
  if (value === 1) return t('loginLogPage.authPassword')
  if (value === 2) return t('loginLogPage.authWecom')
  if (value === 3) return t('loginLogPage.authSession')
  return '-'
}

function statusMeta(value?: number | null): { text: string; type: 'default' | 'success' | 'error' } {
  if (value === 1) return { text: t('loginLogPage.success'), type: 'success' }
  if (value === 0) return { text: t('loginLogPage.failed'), type: 'error' }
  return { text: '-', type: 'default' }
}

function normalizeSelectValue(value: string | number | null): string {
  return value === null || value === undefined ? '' : String(value)
}

function onEventTypeFilterChange(value: string | number | null): void {
  filters.eventType = normalizeSelectValue(value)
}

function onAuthTypeFilterChange(value: string | number | null): void {
  filters.authType = normalizeSelectValue(value)
}

function onStatusFilterChange(value: string | number | null): void {
  filters.status = normalizeSelectValue(value)
}

const columns = computed<DataTableColumns<SysLoginLog>>(() => {
  const busy = loading.value || deletingId.value !== null || cleaning.value || exporting.value
  const actions: DataTableColumns<SysLoginLog>[number] = {
    title: t('loginLogPage.actions'),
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
          { icon: () => h(Eye, { size: 14 }), default: () => t('loginLogPage.detail') },
        ),
      ]
      if (store.hasPermission('login-log:delete')) {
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
              default: () => t('loginLogPage.deleteConfirm'),
            },
          ),
        )
      }
      return h('div', { class: 'flex items-center gap-1 whitespace-nowrap' }, buttons)
    },
  }
  return [
    {
      title: t('loginLogPage.time'),
      key: 'loginTime',
      width: 165,
      fixed: 'left',
      render: (row) => formatTime(row.loginTime),
    },
    {
      title: t('loginLogPage.username'),
      key: 'username',
      width: 140,
      render: (row) => h('div', { class: 'flex min-w-0 flex-col gap-0.5' }, [
        h('span', { class: 'break-all font-medium' }, displayText(row.username)),
        row.userId !== null && row.userId !== undefined
          ? h('span', { class: 'text-xs opacity-50' }, `ID: ${row.userId}`)
          : null,
      ]),
    },
    {
      title: t('loginLogPage.eventType'),
      key: 'eventType',
      width: 90,
      render: (row) => {
        const meta = eventTypeMeta(row.eventType)
        return h(NTag, { size: 'small', type: meta.type }, { default: () => meta.text })
      },
    },
    {
      title: t('loginLogPage.authType'),
      key: 'authType',
      width: 110,
      render: (row) => authTypeText(row.authType),
    },
    {
      title: t('loginLogPage.status'),
      key: 'status',
      width: 80,
      render: (row) => {
        const meta = statusMeta(row.status)
        return h(NTag, { size: 'small', type: meta.type }, { default: () => meta.text })
      },
    },
    {
      title: t('loginLogPage.clientIp'),
      key: 'clientIp',
      width: 132,
      render: (row) => h('span', { class: 'break-all text-xs' }, displayText(row.clientIp)),
    },
    {
      title: t('loginLogPage.message'),
      key: 'message',
      minWidth: 220,
      render: (row) => h('span', {
        class: 'break-words text-xs',
        title: displayText(row.message),
      }, displayText(row.message)),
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
    if (!await ensureAccess('login-log:list', force)) return
    const res = await pageLoginLogsApi({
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
  appliedQuery.value = buildLoginLogQuery(filters, timeRange.value)
  void loadData()
}

function resetFilters(): void {
  Object.assign(filters, { username: '', eventType: '', authType: '', status: '' })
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
    if (!await ensureAccess('login-log:export')) return
    const blob = await exportLoginLogsApi(appliedQuery.value)
    const error = await readExportError(blob)
    if (error !== null) throw new Error(error || t('loginLogPage.exportFailed'))
    saveBlob(blob, 'login-logs.csv')
    toast.success(t('loginLogPage.exportSuccess'))
  } catch (error) {
    toast.error((error as Error)?.message || t('loginLogPage.exportFailed'))
  } finally {
    exporting.value = false
  }
}

async function cleanLogs(all: boolean): Promise<void> {
  if (cleaning.value) return
  cleaning.value = true
  try {
    if (!await ensureMutationAccess('login-log:clean')) return
    const count = await cleanLoginLogsApi(all ? {} : appliedQuery.value)
    toast.success(t(all ? 'loginLogPage.cleanAllSuccess' : 'loginLogPage.cleanFilteredSuccess', { count }))
    closeDetail()
    pageQuery.current = 1
    if (await ensureAccess()) await loadData(false)
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    cleaning.value = false
  }
}

async function removeLog(row: SysLoginLog): Promise<void> {
  if (deletingId.value !== null) return
  deletingId.value = row.id
  try {
    if (!await ensureMutationAccess('login-log:delete')) return
    await deleteLoginLogApi(row.id)
    toast.success(t('loginLogPage.deleteSuccess'))
    if (detail.value?.id === row.id) closeDetail()
    if (tableData.value.length === 1 && pageQuery.current > 1) pageQuery.current--
    if (await ensureAccess()) await loadData(false)
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    deletingId.value = null
  }
}

async function openDetail(row: SysLoginLog): Promise<void> {
  const current = ++detailRequestId
  detail.value = row
  detailLoading.value = true
  try {
    if (!await ensureAccess('login-log:list', false, () => current === detailRequestId)) return
    const res = await getLoginLogApi(row.id)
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
          {{ t('loginLogPage.list') }}
        </h2>
        <div class="flex flex-wrap items-center gap-2">
          <NButton type="primary" size="small" :disabled="loading || exporting" @click="exportLogs">
            <template #icon>
              <RefreshCw v-if="exporting" :size="16" class="animate-spin" />
              <Download v-else :size="16" />
            </template>
            {{ t('loginLogPage.export') }}
          </NButton>
          <NPopconfirm
            :positive-button-props="{ type: 'error' }"
            @positive-click="cleanLogs(false)"
          >
            <template #trigger>
              <NButton type="primary" size="small" :disabled="loading || cleaning || exporting || !hasFilters">
                <template #icon><Eraser :size="16" /></template>
                {{ t('loginLogPage.cleanFiltered') }}
              </NButton>
            </template>
            {{ t('loginLogPage.cleanFilteredConfirm') }}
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
                {{ t('loginLogPage.cleanAll') }}
              </NButton>
            </template>
            {{ t('loginLogPage.cleanAllConfirm') }}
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
            :placeholder="t('loginLogPage.usernamePlaceholder')"
            :aria-label="t('loginLogPage.username')"
          />
        </div>
        <div class="w-full sm:w-32">
          <NSelect
            :value="filters.eventType"
            :options="eventTypeOptions"
            class="w-full"
            size="small"
            clearable
            :disabled="loading"
            :placeholder="t('loginLogPage.eventType')"
            :aria-label="t('loginLogPage.eventType')"
            @update:value="onEventTypeFilterChange"
          />
        </div>
        <div class="w-full sm:w-32">
          <NSelect
            :value="filters.authType"
            :options="authTypeOptions"
            class="w-full"
            size="small"
            clearable
            :disabled="loading"
            :placeholder="t('loginLogPage.authType')"
            :aria-label="t('loginLogPage.authType')"
            @update:value="onAuthTypeFilterChange"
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
            :placeholder="t('loginLogPage.status')"
            :aria-label="t('loginLogPage.status')"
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
            :start-placeholder="t('loginLogPage.startPlaceholder')"
            :end-placeholder="t('loginLogPage.endPlaceholder')"
            :aria-label="t('loginLogPage.time')"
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
        :row-key="(row: SysLoginLog) => row.id"
        @update:page="onPageChange"
        @update:page-size="onPageSizeChange"
      >
        <template #empty>
          <div class="py-10 text-center text-sm opacity-60">
            {{ hasFilters ? t('loginLogPage.noMatches') : t('loginLogPage.noData') }}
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
            <span class="truncate text-base font-semibold">{{ t('loginLogPage.detailTitle') }}</span>
            <RefreshCw v-if="detailLoading" :size="14" class="animate-spin opacity-60" />
          </div>
        </template>

        <NDescriptions v-if="detail" bordered label-placement="left" :column="1" size="small">
          <NDescriptionsItem :label="t('loginLogPage.time')">
            {{ formatTime(detail.loginTime) }}
          </NDescriptionsItem>
          <NDescriptionsItem :label="t('loginLogPage.userId')">
            {{ displayText(detail.userId) }}
          </NDescriptionsItem>
          <NDescriptionsItem :label="t('loginLogPage.username')">
            {{ displayText(detail.username) }}
          </NDescriptionsItem>
          <NDescriptionsItem :label="t('loginLogPage.eventType')">
            <NTag size="small" :type="eventTypeMeta(detail.eventType).type">
              {{ eventTypeMeta(detail.eventType).text }}
            </NTag>
          </NDescriptionsItem>
          <NDescriptionsItem :label="t('loginLogPage.authType')">
            {{ authTypeText(detail.authType) }}
          </NDescriptionsItem>
          <NDescriptionsItem :label="t('loginLogPage.status')">
            <NTag size="small" :type="statusMeta(detail.status).type">
              {{ statusMeta(detail.status).text }}
            </NTag>
          </NDescriptionsItem>
          <NDescriptionsItem :label="t('loginLogPage.clientIp')">
            {{ displayText(detail.clientIp) }}
          </NDescriptionsItem>
          <NDescriptionsItem :label="t('loginLogPage.message')">
            <span class="break-words">{{ displayText(detail.message) }}</span>
          </NDescriptionsItem>
          <NDescriptionsItem :label="t('loginLogPage.userAgent')">
            <span class="break-all text-xs">{{ displayText(detail.userAgent) }}</span>
          </NDescriptionsItem>
        </NDescriptions>
      </NDrawerContent>
    </NDrawer>
  </NCard>
</template>
