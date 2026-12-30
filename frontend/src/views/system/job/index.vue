<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue'
import { toast } from 'vue-sonner'
import dayjs from 'dayjs'
import {
  History,
  Pencil,
  Play,
  Plus,
  RefreshCw,
  RotateCcw,
  Search,
  Trash2,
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
  NModal,
  NPopconfirm,
  NRadio,
  NRadioGroup,
  NSelect,
  NSwitch,
  NTag,
} from 'naive-ui'
import type { DataTableColumns, PaginationProps, SelectOption } from 'naive-ui'
import {
  createJobApi,
  deleteJobApi,
  loadJobHandlersApi,
  pageJobLogsApi,
  pageJobsApi,
  runJobApi,
  updateJobApi,
  updateJobStatusApi,
} from '@/api/job'
import type { JobHandlerOption, JobRunStatus, SysJob, SysJobLog } from '@/api/job'
import { usePageAccess } from '@/composables/usePageAccess'
import { useMenuIcon } from '@/composables/useMenuIcon'
import { i18n, t } from '@/i18n'
import type { MessageKey } from '@/i18n'
import {
  jobDraftFrom,
  jobPayload,
  jobUpdatePayload,
  newJobDraft,
  validateJobDraft,
} from '@/utils/job'
import type { JobForm } from '@/utils/job'

const { store, ensureAccess, ensureMutationAccess } = usePageAccess('job:list')
const pageIcon = useMenuIcon()
const loading = ref(false)
const tableData = ref<SysJob[]>([])
const total = ref(0)
const pageQuery = reactive({ current: 1, size: 10 })
const filters = reactive<{ jobName: string; status: '' | '0' | '1' }>({ jobName: '', status: '' })
const hasFilters = computed(() => Boolean(filters.jobName.trim() || filters.status !== ''))
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageQuery.size)))

const handlers = ref<JobHandlerOption[]>([])
const handlersLoading = ref(false)
const togglingId = ref<number | null>(null)
const runningId = ref<number | null>(null)
const deletingId = ref<number | null>(null)

const dialogVisible = ref(false)
const editing = ref<SysJob | null>(null)
const draft = reactive(newJobDraft())
const attempted = ref(false)
const errors = computed<Partial<Record<keyof JobForm, MessageKey>>>(() =>
  attempted.value ? validateJobDraft(draft) : {},
)
const submitting = ref(false)
const editPermission = computed(() => (editing.value ? 'job:update' : 'job:add'))

const drawerJob = ref<SysJob | null>(null)
const logs = ref<SysJobLog[]>([])
const logsLoading = ref(false)
const logsFailed = ref(false)
const logsTotal = ref(0)
const logsQuery = reactive({ current: 1, size: 10 })
let logRequestId = 0

const statusOptions = computed<SelectOption[]>(() => [
  { label: t('job.allStatuses'), value: '' },
  { label: t('common.enabled'), value: '1' },
  { label: t('common.disabled'), value: '0' },
])
const handlerOptions = computed<SelectOption[]>(() =>
  handlers.value.map(option => ({ label: handlerLabel(option), value: option.value })),
)
const pagination = computed<PaginationProps>(() => ({
  page: pageQuery.current,
  pageSize: pageQuery.size,
  itemCount: total.value,
  showSizePicker: true,
  pageSizes: [10, 20, 50, 100],
  prefix: () => t('user.total', { total: total.value }),
}))
const logPagination = computed<PaginationProps>(() => ({
  page: logsQuery.current,
  pageSize: logsQuery.size,
  itemCount: logsTotal.value,
  showSizePicker: true,
  pageSizes: [10, 20, 50, 100],
  prefix: () => t('user.total', { total: logsTotal.value }),
}))

function formatTime(value?: string | null): string {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm:ss') : '-'
}

function handlerLabel(option: JobHandlerOption): string {
  return i18n.global.locale.value === 'en-US' ? option.labelEn || option.labelZh : option.labelZh
}

function handlerText(key: string): string {
  const option = handlers.value.find(item => item.value === key)
  return option ? handlerLabel(option) : key
}

function runStatusMeta(status?: JobRunStatus | null): { text: string; type: 'success' | 'error' | 'warning' | 'default' } {
  if (status === 1) return { text: t('job.runSuccess'), type: 'success' }
  if (status === 0) return { text: t('job.runFailed'), type: 'error' }
  if (status === 2) return { text: t('job.runSkipped'), type: 'warning' }
  return { text: t('job.neverRun'), type: 'default' }
}

const HANDLER_NOT_REGISTERED_PREFIX = '执行器未注册：'
const RUN_MESSAGE_KEYS: Record<string, MessageKey> = {
  '执行成功': 'job.runSuccessMessage',
  '上次执行尚未结束，本次跳过': 'job.runSkippedMessage',
}

/** 后端固定执行说明按当前界面语言展示；执行器抛出的异常原文保持原样 */
function runLogMessage(message?: string | null): string {
  const raw = message?.trim()
  if (!raw) return '-'
  const key = RUN_MESSAGE_KEYS[raw]
  if (key) return t(key)
  if (raw.startsWith(HANDLER_NOT_REGISTERED_PREFIX)) {
    return t('job.handlerNotRegistered', { key: raw.slice(HANDLER_NOT_REGISTERED_PREFIX.length) })
  }
  return raw
}

function fieldFeedback(field: keyof JobForm): string {
  const error = errors.value[field]
  return error ? t(error) : ''
}

const columns = computed<DataTableColumns<SysJob>>(() => {
  const busy = loading.value || deletingId.value !== null || togglingId.value !== null || runningId.value !== null
  const actions: DataTableColumns<SysJob>[number] = {
    title: t('job.actions'),
    key: 'actions',
    width: 356,
    fixed: 'right',
    render: (row) => {
      const buttons = []
      if (store.hasPermission('job:run')) {
        buttons.push(
          h(
            NPopconfirm,
            { onPositiveClick: () => { void runOnce(row) } },
            {
              trigger: () => h(
                NButton,
                {
                  size: 'tiny',
                  type: 'primary',
                  disabled: busy,
                },
                {
                  icon: () => h(runningId.value === row.id ? RefreshCw : Play, {
                    size: 14,
                    class: runningId.value === row.id ? 'animate-spin' : '',
                  }),
                  default: () => t('job.runOnce'),
                },
              ),
              default: () => t('job.runConfirm', { name: row.jobName }),
            },
          ),
        )
      }
      buttons.push(
        h(
          NButton,
          {
            size: 'tiny',
            type: 'primary',
            disabled: busy,
            onClick: () => openHistory(row),
          },
          { icon: () => h(History, { size: 14 }), default: () => t('job.history') },
        ),
      )
      if (store.hasPermission('job:update')) {
        buttons.push(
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
      if (store.hasPermission('job:delete')) {
        buttons.push(
          h(
            NPopconfirm,
            { onPositiveClick: () => { void removeJob(row) }, positiveButtonProps: { type: 'error' } },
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
              default: () => t('job.deleteConfirm', { name: row.jobName }),
            },
          ),
        )
      }
      return h('div', { class: 'flex items-center gap-1 whitespace-nowrap' }, buttons)
    },
  }
  return [
    {
      title: t('job.name'),
      key: 'jobName',
      width: 180,
      fixed: 'left',
      render: (row) => h('div', { class: 'flex min-w-0 flex-col gap-0.5' }, [
        h('span', { class: 'break-words font-medium' }, row.jobName),
        row.remark
          ? h('span', { class: 'break-words text-xs opacity-50' }, row.remark)
          : null,
      ]),
    },
    {
      title: t('job.handler'),
      key: 'handlerKey',
      width: 170,
      render: (row) => h('span', { class: 'break-words text-xs' }, handlerText(row.handlerKey)),
    },
    {
      title: t('job.cron'),
      key: 'cronExpression',
      minWidth: 150,
      render: (row) => h('code', { class: 'break-all text-xs' }, row.cronExpression),
    },
    {
      title: t('job.nextRun'),
      key: 'nextRunTime',
      width: 160,
      render: (row) => (row.status === 1 ? formatTime(row.nextRunTime) : '-'),
    },
    {
      title: t('job.lastRun'),
      key: 'lastRunTime',
      width: 192,
      render: (row) => {
        const meta = runStatusMeta(row.lastRunStatus)
        return h('div', { class: 'flex flex-col items-start gap-1' }, [
          h('span', { class: 'text-xs' }, formatTime(row.lastRunTime)),
          h(NTag, { size: 'small', type: meta.type }, { default: () => meta.text }),
        ])
      },
    },
    {
      title: t('job.status'),
      key: 'status',
      width: 84,
      render: (row) => h(NSwitch, {
        value: row.status === 1,
        size: 'small',
        loading: togglingId.value === row.id,
        disabled: busy || !store.hasPermission('job:update'),
        'aria-label': t('job.status'),
        onUpdateValue: (value: boolean) => { void toggleStatus(row, value) },
      }),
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

const logColumns = computed<DataTableColumns<SysJobLog>>(() => [
  {
    title: t('job.logTime'),
    key: 'startTime',
    width: 160,
    render: (row) => formatTime(row.startTime),
  },
  {
    title: t('job.status'),
    key: 'status',
    width: 80,
    render: (row) => {
      const meta = runStatusMeta(row.status)
      return h(NTag, { size: 'small', type: meta.type }, { default: () => meta.text })
    },
  },
  {
    title: t('job.duration'),
    key: 'durationMs',
    width: 90,
    render: (row) => `${row.durationMs ?? 0} ms`,
  },
  {
    title: t('job.logMessage'),
    key: 'message',
    minWidth: 180,
    render: (row) => h('span', {
      class: 'break-words text-xs',
      title: runLogMessage(row.message),
    }, runLogMessage(row.message)),
  },
])

async function loadData(force = true): Promise<void> {
  if (loading.value) return
  loading.value = true
  try {
    if (!await ensureAccess('job:list', force)) return
    const res = await pageJobsApi({
      ...pageQuery,
      ...(filters.jobName.trim() ? { jobName: filters.jobName.trim() } : {}),
      ...(filters.status !== '' ? { status: Number(filters.status) as 0 | 1 } : {}),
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

async function loadHandlers(): Promise<void> {
  if (handlersLoading.value) return
  handlersLoading.value = true
  try {
    handlers.value = await loadJobHandlersApi()
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    handlersLoading.value = false
  }
}

function search(): void {
  if (loading.value) return
  pageQuery.current = 1
  void loadData()
}

function resetFilters(): void {
  Object.assign(filters, { jobName: '', status: '' })
  search()
}

function onStatusFilterChange(value: string | number | null): void {
  filters.status = value === '1' || value === 1 ? '1' : value === '0' || value === 0 ? '0' : ''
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

function openEditor(row?: SysJob): void {
  if (loading.value) return
  if (!store.hasPermission(row ? 'job:update' : 'job:add')) return
  editing.value = row ? { ...row } : null
  Object.assign(draft, row ? jobDraftFrom(row) : newJobDraft())
  attempted.value = false
  dialogVisible.value = true
}

function closeEditor(): void {
  if (!submitting.value) dialogVisible.value = false
}

async function saveJob(): Promise<void> {
  if (submitting.value) return
  attempted.value = true
  if (Object.keys(validateJobDraft(draft)).length) return
  submitting.value = true
  try {
    if (!await ensureMutationAccess(editPermission.value)) return
    if (editing.value) {
      await updateJobApi(jobUpdatePayload(draft, editing.value.id))
      toast.success(t('job.updateSuccess'))
    } else {
      await createJobApi(jobPayload(draft))
      toast.success(t('job.createSuccess'))
    }
    dialogVisible.value = false
    if (await ensureAccess()) await loadData(false)
  } catch {
    // 保留草稿，便于修正业务校验或名称冲突
  } finally {
    submitting.value = false
  }
}

async function toggleStatus(row: SysJob, enabled: boolean): Promise<void> {
  if (togglingId.value !== null) return
  togglingId.value = row.id
  try {
    if (!await ensureMutationAccess('job:update')) return
    await updateJobStatusApi(row.id, enabled ? 1 : 0)
    row.status = enabled ? 1 : 0
    toast.success(t(enabled ? 'job.enableSuccess' : 'job.disableSuccess'))
    if (await ensureAccess()) await loadData(false)
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    togglingId.value = null
  }
}

async function runOnce(row: SysJob): Promise<void> {
  if (runningId.value !== null) return
  runningId.value = row.id
  try {
    if (!await ensureMutationAccess('job:run')) return
    await runJobApi(row.id)
    toast.success(t('job.runTriggered'))
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    runningId.value = null
  }
}

async function removeJob(row: SysJob): Promise<void> {
  if (deletingId.value !== null) return
  deletingId.value = row.id
  try {
    if (!await ensureMutationAccess('job:delete')) return
    await deleteJobApi(row.id)
    toast.success(t('job.deleteSuccess'))
    if (drawerJob.value?.id === row.id) closeHistory()
    if (tableData.value.length === 1 && pageQuery.current > 1) pageQuery.current--
    if (await ensureAccess()) await loadData(false)
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    deletingId.value = null
  }
}

function openHistory(row: SysJob): void {
  drawerJob.value = row
  logs.value = []
  logsTotal.value = 0
  logsQuery.current = 1
  void loadLogs()
}

function closeHistory(): void {
  logRequestId += 1
  drawerJob.value = null
  logs.value = []
  logsTotal.value = 0
  logsFailed.value = false
}

async function loadLogs(): Promise<void> {
  const job = drawerJob.value
  if (!job) return
  const current = ++logRequestId
  logsLoading.value = true
  logsFailed.value = false
  try {
    if (!await ensureAccess('job:list', false, () => current === logRequestId)) return
    const res = await pageJobLogsApi({ id: job.id, current: logsQuery.current, size: logsQuery.size })
    if (current !== logRequestId) return
    logs.value = res.records ?? []
    logsTotal.value = res.total ?? 0
  } catch {
    if (current === logRequestId) logsFailed.value = true
  } finally {
    if (current === logRequestId) logsLoading.value = false
  }
}

function onLogPageChange(page: number): void {
  if (logsLoading.value) return
  logsQuery.current = page
  void loadLogs()
}

function onLogPageSizeChange(size: number): void {
  if (logsLoading.value) return
  logsQuery.size = size
  logsQuery.current = 1
  void loadLogs()
}

onMounted(() => {
  void loadHandlers()
  void loadData(false)
})
</script>

<template>
  <NCard size="small">
    <div class="flex flex-col gap-4">
      <div class="flex flex-wrap items-center justify-between gap-3">
        <h2 class="flex items-center gap-2 text-base font-semibold">
          <component :is="pageIcon" v-if="pageIcon" :size="18" />
          {{ t('job.list') }}
        </h2>
        <div class="flex flex-wrap items-center gap-2">
          <NButton v-permission="'job:add'" type="primary" size="small" :disabled="loading" @click="openEditor()">
            <template #icon><Plus :size="16" /></template>
            {{ t('job.create') }}
          </NButton>
          <NButton type="primary" size="small" :disabled="loading" @click="loadData()">
            <template #icon><RefreshCw :size="16" :class="{ 'animate-spin': loading }" /></template>
            {{ t('common.refresh') }}
          </NButton>
        </div>
      </div>

      <form class="flex flex-wrap items-center gap-3" @submit.prevent="search">
        <div class="w-full sm:w-48">
          <NInput
            v-model:value="filters.jobName"
            class="w-full"
            size="small"
            clearable
            :disabled="loading"
            :placeholder="t('job.name')"
            :aria-label="t('job.name')"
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
            :placeholder="t('job.status')"
            :aria-label="t('job.status')"
            @update:value="onStatusFilterChange"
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
        :row-key="(row: SysJob) => row.id"
        @update:page="onPageChange"
        @update:page-size="onPageSizeChange"
      >
        <template #empty>
          <div class="py-10 text-center text-sm opacity-60">
            {{ hasFilters ? t('job.noMatches') : t('job.noData') }}
          </div>
        </template>
      </NDataTable>
    </div>

    <NDrawer
      :show="drawerJob !== null"
      placement="right"
      :width="720"
      @update:show="(value: boolean) => { if (!value) closeHistory() }"
    >
      <NDrawerContent :native-scrollbar="false" closable>
        <template #header>
          <div class="flex min-w-0 flex-col gap-0.5">
            <span class="truncate text-base font-semibold">{{ drawerJob?.jobName }}</span>
            <code class="truncate text-xs opacity-60">{{ drawerJob?.cronExpression }}</code>
          </div>
        </template>

        <div class="flex flex-col gap-3">
          <div class="flex flex-wrap items-center justify-between gap-2">
            <span class="text-sm opacity-60">{{ t('job.history') }}</span>
            <NButton type="primary" size="small" :disabled="logsLoading" @click="loadLogs">
              <template #icon><RefreshCw :size="16" :class="{ 'animate-spin': logsLoading }" /></template>
              {{ t('common.refresh') }}
            </NButton>
          </div>

          <div class="min-h-64">
            <NDataTable
              remote
              size="small"
              :data="logs"
              :columns="logColumns"
              :loading="logsLoading"
              :pagination="logPagination"
              :row-key="(row: SysJobLog) => row.id"
              @update:page="onLogPageChange"
              @update:page-size="onLogPageSizeChange"
            >
              <template #empty>
                <NEmpty :description="logsFailed ? t('job.loadLogsFailed') : t('job.emptyLogs')">
                  <template v-if="logsFailed" #extra>
                    <NButton size="small" secondary @click="loadLogs">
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
      :title="editing ? t('job.edit') : t('job.create')"
      :closable="!submitting"
      :mask-closable="!submitting"
      style="width: 640px; max-width: 92vw"
      @update:show="(value: boolean) => { if (!value) closeEditor() }"
    >
      <NForm label-placement="top" @submit.prevent="saveJob">
        <div class="grid grid-cols-1 items-start gap-4 sm:grid-cols-2">
          <NFormItem
            :label="t('job.name')"
            :validation-status="errors.jobName ? 'error' : undefined"
            :feedback="fieldFeedback('jobName')"
          >
            <NInput
              v-model:value="draft.jobName"
              maxlength="64"
              clearable
              :disabled="submitting"
              :placeholder="t('job.namePlaceholder')"
            />
          </NFormItem>
          <NFormItem
            :label="t('job.handler')"
            :validation-status="errors.handlerKey ? 'error' : undefined"
            :feedback="fieldFeedback('handlerKey')"
          >
            <NSelect
              v-model:value="draft.handlerKey"
              :options="handlerOptions"
              :loading="handlersLoading"
              filterable
              clearable
              :disabled="submitting || handlersLoading"
              :placeholder="t('job.handlerPlaceholder')"
            />
          </NFormItem>
        </div>

        <NFormItem
          :label="t('job.cron')"
          :validation-status="errors.cronExpression ? 'error' : undefined"
          :feedback="fieldFeedback('cronExpression') || t('job.cronHint')"
        >
          <NInput
            v-model:value="draft.cronExpression"
            maxlength="128"
            clearable
            :disabled="submitting"
            :placeholder="t('job.cronPlaceholder')"
          />
        </NFormItem>

        <NFormItem
          :label="t('job.params')"
          :validation-status="errors.jobParams ? 'error' : undefined"
          :feedback="fieldFeedback('jobParams') || t('job.paramsHint')"
        >
          <NInput
            v-model:value="draft.jobParams"
            type="textarea"
            clearable
            :autosize="{ minRows: 3, maxRows: 8 }"
            :disabled="submitting"
            :placeholder="t('job.paramsPlaceholder')"
          />
        </NFormItem>

        <div class="grid grid-cols-1 items-start gap-4 sm:grid-cols-2">
          <NFormItem
            :label="t('job.status')"
            :validation-status="errors.status ? 'error' : undefined"
            :feedback="fieldFeedback('status')"
          >
            <NRadioGroup v-model:value="draft.status" :disabled="submitting">
              <NRadio :value="1">{{ t('common.enabled') }}</NRadio>
              <NRadio :value="0">{{ t('common.disabled') }}</NRadio>
            </NRadioGroup>
          </NFormItem>
          <NFormItem
            :label="t('job.remark')"
            :validation-status="errors.remark ? 'error' : undefined"
            :feedback="fieldFeedback('remark')"
          >
            <NInput
              v-model:value="draft.remark"
              type="textarea"
              maxlength="255"
              clearable
              :autosize="{ minRows: 2, maxRows: 4 }"
              :disabled="submitting"
              :placeholder="t('job.remarkPlaceholder')"
            />
          </NFormItem>
        </div>
      </NForm>

      <template #footer>
        <div class="flex justify-end gap-2">
          <NButton :disabled="submitting" @click="closeEditor">
            {{ t('common.cancel') }}
          </NButton>
          <NButton v-permission="editPermission" type="primary" :loading="submitting" @click="saveJob">
            {{ t('common.confirm') }}
          </NButton>
        </div>
      </template>
    </NModal>
  </NCard>
</template>
