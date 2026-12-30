<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue'
import { toast } from 'vue-sonner'
import dayjs from 'dayjs'
import {
  Download,
  KeyRound,
  Pencil,
  Plus,
  RefreshCw,
  RotateCcw,
  Save,
  Search,
  ShieldCheck,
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
  NRadio,
  NRadioGroup,
  NSelect,
  NTreeSelect,
} from 'naive-ui'
import type { DataTableColumns, PaginationProps, SelectOption, TreeSelectOption } from 'naive-ui'
import { createUserApi, deleteUserApi, exportUsersApi, importUsersApi, pageUsersApi, resetUserPasswordApi, updateUserApi, userImportTemplateApi } from '@/api/user'
import type { SysUser, UserExportQuery } from '@/api/user'
import { deptOptionsApi } from '@/api/dept'
import type { SysDept } from '@/api/dept'
import { confirm } from '@/composables/confirm'
import { i18n, t } from '@/i18n'
import { usePageAccess } from '@/composables/usePageAccess'
import { useMenuIcon } from '@/composables/useMenuIcon'
import { useDict } from '@/composables/useDict'
import { canDeleteUser, passwordError, passwordStrengthError, userStatusPayload } from '@/utils/role-management'
import { buildDeptFilterOptions, buildDeptSelectOptions, buildDeptTree, deptDisplayName, findDept } from '@/utils/dept-management'
import type { DeptTreeOption } from '@/utils/dept-management'
import { readExportError, saveBlob } from '@/utils/audit-log'
import DictTag from '@/components/DictTag.vue'
import ExcelImportDialog from '@/components/ExcelImportDialog.vue'
import UserRolesDialog from './UserRolesDialog.vue'
import PasswordStrengthMeter from '@/components/PasswordStrengthMeter.vue'

const { store, ensureAccess, ensureMutationAccess } = usePageAccess('user:list')
const pageIcon = useMenuIcon()
const { options: statusDictOptions } = useDict('common_status')
const { options: genderDictOptions } = useDict('common_gender')
const assignmentUser = ref<SysUser | null>(null)
const editingUser = ref<SysUser | null>(null)
const deletingId = ref<number | null>(null)
const loading = ref(false)
const exporting = ref(false)
const importVisible = ref(false)
const tableData = ref<SysUser[]>([])
const total = ref(0)
const deptTree = ref<SysDept[]>([])
const deptLoading = ref(false)
const pageQuery = reactive({ current: 1, size: 10 })
const filters = reactive<{ username: string; nickname: string; phone: string; deptId: number | null; status: '' | '0' | '1' }>({
  username: '',
  nickname: '',
  phone: '',
  deptId: null,
  status: '',
})
const hasFilters = computed(
  () => Boolean(
    filters.username.trim()
    || filters.nickname.trim()
    || filters.phone.trim()
    || filters.deptId !== null
    || filters.status !== '',
  ),
)
function toTreeOptions(options: DeptTreeOption[]): TreeSelectOption[] {
  return options.map(({ value, label, disabled, children }) => ({
    key: value,
    value,
    label,
    disabled,
    children: children ? toTreeOptions(children) : undefined,
  }))
}

const deptFilterOptions = computed<TreeSelectOption[]>(() =>
  toTreeOptions(buildDeptFilterOptions(deptTree.value, i18n.global.locale.value)))
const deptEditorOptions = computed<TreeSelectOption[]>(() =>
  toTreeOptions(buildDeptSelectOptions(deptTree.value, editingUser.value?.deptId ?? null, i18n.global.locale.value)))
const currentDeptDisabled = computed(() => {
  const deptId = editingUser.value?.deptId
  if (!deptId) return false
  const dept = findDept(deptTree.value, deptId)
  return Boolean(dept && dept.status !== 1)
})
const importRules = computed(() => [
  t('excel.importRulesBasic'),
  t('user.importRuleMatch'),
  t('user.importRuleDept'),
  t('user.importRuleAdmin'),
  t('user.importRuleColumns'),
])

const dialogVisible = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const submitting = ref(false)
const attempted = ref(false)
const editorForm = reactive({ username: '', nickname: '', phone: '', gender: 0, email: '', deptId: null as number | null, remark: '', status: 1, password: '', passwordConfirm: '' })

const PHONE_RE = /^1[3-9]\d{9}$/
const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

const resetTarget = ref<SysUser | null>(null)
const resetForm = reactive({ password: '', confirm: '' })
const resetAttempted = ref(false)
const resetSubmitting = ref(false)

const usernameError = computed(() =>
  attempted.value && !editorForm.username.trim() ? t('user.usernamePlaceholder') : '',
)
const phoneFeedback = computed(() =>
  attempted.value && editorForm.phone.trim() && !PHONE_RE.test(editorForm.phone.trim()) ? t('user.phoneInvalid') : '',
)
const emailFeedback = computed(() =>
  attempted.value && editorForm.email.trim() && !EMAIL_RE.test(editorForm.email.trim()) ? t('user.emailInvalid') : '',
)
const passwordFeedback = computed(() => {
  if (dialogMode.value !== 'create' || !attempted.value) return ''
  const key = passwordStrengthError(editorForm.password)
  return key ? t(key) : ''
})
const passwordConfirmFeedback = computed(() => {
  if (dialogMode.value !== 'create' || !attempted.value) return ''
  return editorForm.password !== editorForm.passwordConfirm ? t('user.passwordMismatch') : ''
})
const resetFeedback = computed(() => {
  if (!resetAttempted.value) return ''
  const key = passwordStrengthError(resetForm.password)
  return key ? t(key) : ''
})
const resetConfirmFeedback = computed(() => {
  if (!resetAttempted.value) return ''
  return resetForm.password !== resetForm.confirm ? t('user.passwordMismatch') : ''
})

const statusOptions = computed<SelectOption[]>(() => {
  const items: SelectOption[] = statusDictOptions.value.length
    ? statusDictOptions.value.map(option => ({ label: option.label, value: option.value }))
    : [
        { label: t('common.enabled'), value: '1' },
        { label: t('common.disabled'), value: '0' },
      ]
  return [{ label: t('user.allStatuses'), value: '' }, ...items]
})

const statusRadioOptions = computed(() =>
  statusDictOptions.value.length
    ? statusDictOptions.value.map(option => ({ label: option.label, value: Number(option.value) }))
    : [
        { label: t('common.enabled'), value: 1 },
        { label: t('common.disabled'), value: 0 },
      ],
)

const genderOptions = computed<SelectOption[]>(() =>
  genderDictOptions.value.length
    ? genderDictOptions.value.map(option => ({ label: option.label, value: Number(option.value) }))
    : [
        { label: t('user.genderUnknown'), value: 0 },
        { label: t('user.genderMale'), value: 1 },
        { label: t('user.genderFemale'), value: 2 },
      ],
)

function genderText(value?: number | null): string {
  const hit = genderOptions.value.find(option => option.value === value)
  return hit ? String(hit.label) : '-'
}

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

const columns = computed<DataTableColumns<SysUser>>(() => {
  const busy = loading.value || deletingId.value !== null
  const actions: DataTableColumns<SysUser>[number] = {
    title: t('user.actions'),
    key: 'actions',
    width: 356,
    fixed: 'right',
    render: (row) => {
      const buttons = []
      if (store.hasPermission('user:update')) {
        buttons.push(
          h(
            NButton,
            { size: 'tiny', type: 'primary', disabled: busy, onClick: () => openEdit(row) },
            { icon: () => h(Pencil, { size: 14 }), default: () => t('common.edit') },
          ),
        )
      }
      if (store.hasPermission('user:assign-role')) {
        buttons.push(
          h(
            NButton,
            {
              size: 'tiny',
              type: 'primary',
              disabled: busy || row.id === undefined,
              onClick: () => { assignmentUser.value = row },
            },
            { icon: () => h(ShieldCheck, { size: 14 }), default: () => t('assignment.title') },
          ),
        )
      }
      if (store.hasPermission('user:reset-password')) {
        buttons.push(
          h(
            NButton,
            {
              size: 'tiny',
              type: 'primary',
              disabled: busy || row.id === undefined,
              onClick: () => openReset(row),
            },
            { icon: () => h(KeyRound, { size: 14 }), default: () => t('user.resetPassword') },
          ),
        )
      }
      if (store.hasPermission('user:delete')) {
        buttons.push(
          h(
            NButton,
            {
              size: 'tiny',
              type: 'primary',
              disabled: !canDeleteUser(row) || busy,
              onClick: () => { void handleDelete(row) },
            },
            {
              icon: () => h(deletingId.value === row.id ? RefreshCw : Trash2, {
                size: 14,
                class: deletingId.value === row.id ? 'animate-spin' : '',
              }),
              default: () => t('common.delete'),
            },
          ),
        )
      }
      return h('div', { class: 'flex items-center gap-1 whitespace-nowrap' }, buttons)
    },
  }
  const startIndex = (pageQuery.current - 1) * pageQuery.size
  return [
    {
      title: t('common.index'),
      key: 'index',
      width: 48,
      fixed: 'left',
      render: (_row, index) => startIndex + index + 1,
    },
    {
      title: t('user.username'),
      key: 'username',
      width: 96,
      fixed: 'left',
      render: (row) => h('span', { class: 'font-medium' }, row.username),
    },
    { title: t('user.nickname'), key: 'nickname', width: 96, fixed: 'left', render: (row) => row.nickname || '-' },
    { title: t('user.phone'), key: 'phone', width: 120, render: (row) => row.phone || '-' },
    {
      title: t('user.gender'),
      key: 'gender',
      width: 76,
      render: (row) => genderDictOptions.value.length
        ? h(DictTag, { code: 'common_gender', value: row.gender })
        : genderText(row.gender),
    },
    { title: t('user.email'), key: 'email', width: 180, render: (row) => row.email || '-' },
    {
      title: t('user.dept'),
      key: 'deptName',
      width: 150,
      render: (row) => {
        if (!row.deptName && !row.deptNameEn && !row.deptCode) return '-'
        return h('div', { class: 'flex min-w-0 flex-col leading-tight' }, [
          h('span', { class: 'break-words' }, deptDisplayName(row, i18n.global.locale.value) || '-'),
          row.deptCode ? h('span', { class: 'break-all text-xs opacity-60' }, row.deptCode) : null,
        ])
      },
    },
    { title: t('user.status'), key: 'status', width: 76, render: (row) => h(DictTag, { code: 'common_status', value: row.status }) },
    { title: t('user.createdAt'), key: 'createTime', width: 156, render: (row) => formatTime(row.createTime) },
    { title: t('user.updatedAt'), key: 'updateTime', width: 156, render: (row) => formatTime(row.updateTime) },
    actions,
  ]
})

const tableScrollX = computed(() =>
  columns.value.reduce((sum, column) => sum + (typeof column.width === 'number' ? column.width : 0), 0),
)

function filterQuery(): UserExportQuery {
  return {
    ...(filters.username.trim() ? { username: filters.username.trim() } : {}),
    ...(filters.nickname.trim() ? { nickname: filters.nickname.trim() } : {}),
    ...(filters.phone.trim() ? { phone: filters.phone.trim() } : {}),
    ...(filters.deptId !== null ? { deptId: filters.deptId } : {}),
    ...(filters.status !== '' ? { status: Number(filters.status) } : {}),
  }
}

async function loadDeptOptions(): Promise<void> {
  if (deptLoading.value) return
  deptLoading.value = true
  try {
    deptTree.value = buildDeptTree(await deptOptionsApi())
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    deptLoading.value = false
  }
}

async function loadData(force = true): Promise<void> {
  if (loading.value) return
  loading.value = true
  try {
    if (!await ensureAccess('user:list', force)) return
    const res = await pageUsersApi({
      current: pageQuery.current,
      size: pageQuery.size,
      ...filterQuery(),
    })
    tableData.value = res.records ?? []
    total.value = res.total ?? 0
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    loading.value = false
  }
}

async function exportUsers(): Promise<void> {
  if (exporting.value) return
  exporting.value = true
  try {
    if (!await ensureAccess('user:export')) return
    const blob = await exportUsersApi(filterQuery())
    const error = await readExportError(blob)
    if (error !== null) throw new Error(error || t('excel.exportFailed'))
    saveBlob(blob, `users-${dayjs().format('YYYYMMDDHHmmss')}.xlsx`)
    toast.success(t('excel.exportSuccess'))
  } catch (error) {
    toast.error((error as Error)?.message || t('excel.exportFailed'))
  } finally {
    exporting.value = false
  }
}

async function openImport(): Promise<void> {
  if (!await ensureAccess('user:import')) return
  importVisible.value = true
}

function onImported(): void {
  void loadData(false)
}

function handleSearch(): void {
  if (loading.value) return
  pageQuery.current = 1
  void loadData()
}

function onStatusFilterChange(value: string | number | null): void {
  filters.status = value === '1' || value === 1 ? '1' : value === '0' || value === 0 ? '0' : ''
  handleSearch()
}

function onDeptFilterChange(value: number | null): void {
  filters.deptId = typeof value === 'number' ? value : null
  handleSearch()
}

function handleReset(): void {
  if (loading.value) return
  filters.username = ''
  filters.nickname = ''
  filters.phone = ''
  filters.deptId = null
  filters.status = ''
  pageQuery.current = 1
  void loadData()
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

function openCreate(): void {
  if (loading.value || !store.hasPermission('user:add')) return
  editingUser.value = null
  dialogMode.value = 'create'
  Object.assign(editorForm, { username: '', nickname: '', phone: '', gender: 0, email: '', deptId: null, remark: '', status: 1, password: '', passwordConfirm: '' })
  attempted.value = false
  dialogVisible.value = true
  void loadDeptOptions()
}

function openEdit(row: SysUser): void {
  if (!store.hasPermission('user:update')) return
  editingUser.value = row
  dialogMode.value = 'edit'
  Object.assign(editorForm, {
    username: row.username,
    nickname: row.nickname ?? '',
    phone: row.phone ?? '',
    gender: row.gender ?? 0,
    email: row.email ?? '',
    deptId: row.deptId ?? null,
    remark: row.remark ?? '',
    status: userStatusPayload(row) ?? 1,
    password: '',
    passwordConfirm: '',
  })
  attempted.value = false
  dialogVisible.value = true
  void loadDeptOptions()
}

function openReset(row: SysUser): void {
  if (!store.hasPermission('user:reset-password') || row.id === undefined) return
  resetTarget.value = row
  resetForm.password = ''
  resetForm.confirm = ''
  resetAttempted.value = false
}

function closeReset(): void {
  if (!resetSubmitting.value) resetTarget.value = null
}

async function onResetSubmit(): Promise<void> {
  const target = resetTarget.value
  if (!target?.id || resetSubmitting.value) return
  resetAttempted.value = true
  if (passwordError(resetForm.password, resetForm.confirm)) return
  resetSubmitting.value = true
  try {
    if (!await ensureMutationAccess('user:reset-password')) return
    await resetUserPasswordApi(target.id, resetForm.password)
    toast.success(t('user.resetPasswordSuccess'))
    resetTarget.value = null
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    resetSubmitting.value = false
  }
}

function closeEditor(): void {
  if (!submitting.value) dialogVisible.value = false
}

async function onSubmit(): Promise<void> {
  if (submitting.value) return
  attempted.value = true
  if (!editorForm.username.trim()) return
  if (phoneFeedback.value || emailFeedback.value) return
  if (dialogMode.value === 'create' && passwordError(editorForm.password, editorForm.passwordConfirm)) return
  submitting.value = true
  try {
    if (!await ensureMutationAccess(dialogMode.value === 'create' ? 'user:add' : 'user:update')) return
    const profile = {
      nickname: editorForm.nickname,
      phone: editorForm.phone.trim() || undefined,
      gender: editorForm.gender,
      email: editorForm.email.trim() || undefined,
      deptId: editorForm.deptId ?? null,
      remark: editorForm.remark.trim() || undefined,
    }
    if (dialogMode.value === 'create') {
      await createUserApi({
        username: editorForm.username,
        ...profile,
        status: editorForm.status,
        password: editorForm.password,
      })
      toast.success(t('user.createSuccess'))
    } else {
      const current = editingUser.value
      await updateUserApi({
        ...current,
        username: editorForm.username,
        ...profile,
        status: userStatusPayload({ id: current?.id, status: editorForm.status }),
      })
      toast.success(t('user.updateSuccess'))
    }
    dialogVisible.value = false
    if (await ensureAccess()) await loadData(false)
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row: SysUser): Promise<void> {
  if (!canDeleteUser(row) || row.id === undefined || deletingId.value !== null) return
  deletingId.value = row.id
  try {
    const ok = await confirm(t('user.deleteConfirm', { username: row.username }), {
      title: t('user.delete'),
      confirmText: t('common.delete'),
      danger: true,
      detail: t('common.dangerHint'),
    })
    if (!ok || !await ensureMutationAccess('user:delete')) return
    await deleteUserApi(row.id)
    toast.success(t('user.deleteSuccess'))
    if (tableData.value.length === 1 && pageQuery.current > 1) pageQuery.current -= 1
    if (await ensureAccess()) await loadData(false)
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    deletingId.value = null
  }
}

onMounted(() => {
  void loadData(false)
  void loadDeptOptions()
})
</script>

<template>
  <NCard size="small">
    <div class="flex flex-col gap-4">
      <div class="flex flex-wrap items-center justify-between gap-3">
        <h2 class="flex items-center gap-2 text-base font-semibold">
          <component :is="pageIcon" v-if="pageIcon" :size="18" />
          {{ t('user.list') }}
        </h2>
        <div class="flex flex-wrap items-center gap-2">
          <NButton v-permission="'user:add'" type="primary" size="small" :disabled="loading" @click="openCreate">
            <template #icon><Plus :size="16" /></template>
            {{ t('user.create') }}
          </NButton>
          <NButton v-permission="'user:export'" type="primary" size="small" :disabled="loading || exporting" @click="exportUsers">
            <template #icon>
              <RefreshCw v-if="exporting" :size="16" class="animate-spin" />
              <Download v-else :size="16" />
            </template>
            {{ t('excel.export') }}
          </NButton>
          <NButton v-permission="'user:import'" type="primary" size="small" :disabled="loading || exporting" @click="openImport">
            <template #icon><Upload :size="16" /></template>
            {{ t('excel.import') }}
          </NButton>
          <NButton type="primary" size="small" :disabled="loading" @click="loadData()">
            <template #icon><RefreshCw :size="16" :class="{ 'animate-spin': loading }" /></template>
            {{ t('common.refresh') }}
          </NButton>
        </div>
      </div>

      <form class="flex flex-wrap items-center gap-3" @submit.prevent="handleSearch">
        <div class="w-full sm:w-44">
          <NInput
            v-model:value="filters.username"
            class="w-full"
            size="small"
            clearable
            :disabled="loading"
            :placeholder="t('user.username')"
            :aria-label="t('user.username')"
          />
        </div>
        <div class="w-full sm:w-44">
          <NInput
            v-model:value="filters.nickname"
            class="w-full"
            size="small"
            clearable
            :disabled="loading"
            :placeholder="t('user.nickname')"
            :aria-label="t('user.nickname')"
          />
        </div>
        <div class="w-full sm:w-40">
          <NInput
            v-model:value="filters.phone"
            class="w-full"
            size="small"
            clearable
            :disabled="loading"
            :placeholder="t('user.phone')"
            :aria-label="t('user.phone')"
          />
        </div>
        <div class="w-full sm:w-48">
          <NTreeSelect
            :value="filters.deptId"
            class="w-full"
            size="small"
            clearable
            filterable
            :options="deptFilterOptions"
            :loading="deptLoading"
            :disabled="loading"
            :placeholder="t('user.allDepts')"
            :aria-label="t('user.dept')"
            @update:value="onDeptFilterChange"
          />
        </div>
        <div class="w-full sm:w-32">
          <NSelect
            :value="filters.status"
            class="w-full"
            size="small"
            clearable
            :options="statusOptions"
            :disabled="loading"
            :aria-label="t('user.status')"
            @update:value="onStatusFilterChange"
          />
        </div>
        <NButton attr-type="submit" type="primary" size="small" :disabled="loading">
          <template #icon><Search :size="16" /></template>
          {{ t('common.search') }}
        </NButton>
        <NButton type="primary" size="small" :disabled="loading" @click="handleReset">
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
        :pagination="pagination"
        :scroll-x="tableScrollX"
        :row-key="(row: SysUser) => row.id ?? 0"
        @update:page="onPageChange"
        @update:page-size="onPageSizeChange"
      >
        <template #empty>
          <div class="py-10 text-center text-sm opacity-60">
            {{ hasFilters ? t('user.noMatches') : t('user.noData') }}
          </div>
        </template>
      </NDataTable>
    </div>

    <NModal
      :show="dialogVisible"
      preset="card"
      :title="dialogMode === 'create' ? t('user.create') : t('user.edit')"
      :closable="!submitting"
      :mask-closable="!submitting"
      style="width: 680px; max-width: 92vw"
      @update:show="(value: boolean) => { if (!value) closeEditor() }"
    >
      <NForm class="grid grid-cols-1 gap-x-4 items-start sm:grid-cols-2" label-placement="top" @submit.prevent="onSubmit">
        <NFormItem
          :label="t('user.username')"
          :validation-status="usernameError ? 'error' : undefined"
          :feedback="usernameError"
        >
          <NInput
            v-model:value="editorForm.username"
            clearable
            :disabled="submitting || dialogMode === 'edit'"
            :placeholder="t('user.usernamePlaceholder')"
          />
        </NFormItem>
        <NFormItem :label="t('user.nickname')">
          <NInput
            v-model:value="editorForm.nickname"
            clearable
            :placeholder="t('user.nicknamePlaceholder')"
            :disabled="submitting"
          />
        </NFormItem>
        <NFormItem
          :label="t('user.phone')"
          :validation-status="phoneFeedback ? 'error' : undefined"
          :feedback="phoneFeedback"
        >
          <NInput
            v-model:value="editorForm.phone"
            clearable
            :placeholder="t('user.phonePlaceholder')"
            :disabled="submitting"
          />
        </NFormItem>
        <NFormItem :label="t('user.gender')">
          <NRadioGroup v-model:value="editorForm.gender" :disabled="submitting">
            <NRadio v-for="option in genderOptions" :key="option.value" :value="option.value">
              {{ option.label }}
            </NRadio>
          </NRadioGroup>
        </NFormItem>
        <NFormItem
          :label="t('user.email')"
          :validation-status="emailFeedback ? 'error' : undefined"
          :feedback="emailFeedback"
        >
          <NInput
            v-model:value="editorForm.email"
            clearable
            :placeholder="t('user.emailPlaceholder')"
            :disabled="submitting"
          />
        </NFormItem>
        <NFormItem
          :label="t('user.dept')"
          :validation-status="currentDeptDisabled ? 'warning' : undefined"
          :feedback="currentDeptDisabled ? t('user.deptDisabledHint') : ''"
        >
          <NTreeSelect
            v-model:value="editorForm.deptId"
            class="w-full"
            clearable
            filterable
            :options="deptEditorOptions"
            :loading="deptLoading"
            :disabled="submitting"
            :placeholder="t('user.deptPlaceholder')"
          />
        </NFormItem>
        <NFormItem :label="t('user.status')">
          <NRadioGroup v-model:value="editorForm.status" :disabled="submitting || editingUser?.id === 1">
            <NRadio v-for="option in statusRadioOptions" :key="option.value" :value="option.value">
              {{ option.label }}
            </NRadio>
          </NRadioGroup>
        </NFormItem>
        <NFormItem class="col-span-1 sm:col-span-2" :label="t('user.remark')">
          <NInput
            v-model:value="editorForm.remark"
            type="textarea"
            clearable
            :autosize="{ minRows: 2, maxRows: 4 }"
            :maxlength="200"
            show-count
            :placeholder="t('user.remarkPlaceholder')"
            :disabled="submitting"
          />
        </NFormItem>
        <NFormItem
          v-if="dialogMode === 'create'"
          :label="t('user.password')"
          :validation-status="passwordFeedback ? 'error' : undefined"
          :feedback="passwordFeedback"
        >
          <div class="w-full">
            <NInput
              v-model:value="editorForm.password"
              type="password"
              show-password-on="click"
              clearable
              :placeholder="t('user.passwordPlaceholder')"
              :disabled="submitting"
            />
            <PasswordStrengthMeter :password="editorForm.password" />
          </div>
        </NFormItem>
        <NFormItem
          v-if="dialogMode === 'create'"
          :label="t('user.passwordConfirm')"
          :validation-status="passwordConfirmFeedback ? 'error' : undefined"
          :feedback="passwordConfirmFeedback"
        >
          <NInput
            v-model:value="editorForm.passwordConfirm"
            type="password"
            show-password-on="click"
            clearable
            :placeholder="t('user.passwordConfirmPlaceholder')"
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
          <NButton
            v-permission="dialogMode === 'create' ? 'user:add' : 'user:update'"
            type="primary"
            :loading="submitting"
            @click="onSubmit"
          >
            <template #icon><Save :size="16" /></template>
            {{ t('common.confirm') }}
          </NButton>
        </div>
      </template>
    </NModal>

    <NModal
      :show="resetTarget !== null"
      preset="card"
      :title="t('user.resetPasswordFor', { username: resetTarget?.username ?? '' })"
      :closable="!resetSubmitting"
      :mask-closable="!resetSubmitting"
      style="width: 440px; max-width: 92vw"
      @update:show="(value: boolean) => { if (!value) closeReset() }"
    >
      <NForm label-placement="top" @submit.prevent="onResetSubmit">
        <NFormItem
          :label="t('user.password')"
          :validation-status="resetFeedback ? 'error' : undefined"
          :feedback="resetFeedback"
        >
          <div class="w-full">
            <NInput
              v-model:value="resetForm.password"
              type="password"
              show-password-on="click"
              clearable
              :placeholder="t('user.passwordPlaceholder')"
              :disabled="resetSubmitting"
            />
            <PasswordStrengthMeter :password="resetForm.password" />
          </div>
        </NFormItem>
        <NFormItem
          :label="t('user.passwordConfirm')"
          :validation-status="resetConfirmFeedback ? 'error' : undefined"
          :feedback="resetConfirmFeedback"
        >
          <NInput
            v-model:value="resetForm.confirm"
            type="password"
            show-password-on="click"
            clearable
            :placeholder="t('user.passwordConfirmPlaceholder')"
            :disabled="resetSubmitting"
          />
        </NFormItem>
        <p class="text-xs opacity-60">{{ t('user.resetPasswordHint') }}</p>
      </NForm>

      <template #footer>
        <div class="flex flex-wrap justify-end gap-2">
          <NButton :disabled="resetSubmitting" @click="closeReset">
            <template #icon><X :size="16" /></template>
            {{ t('common.cancel') }}
          </NButton>
          <NButton type="primary" :loading="resetSubmitting" @click="onResetSubmit">
            <template #icon><KeyRound :size="16" /></template>
            {{ t('common.confirm') }}
          </NButton>
        </div>
      </template>
    </NModal>

    <UserRolesDialog :user="assignmentUser" @close="assignmentUser = null" @saved="loadData(false)" />
    <ExcelImportDialog
      v-model:show="importVisible"
      :title="t('user.importTitle')"
      template-name="users-template.xlsx"
      :download-template="userImportTemplateApi"
      :import-file="importUsersApi"
      :rules="importRules"
      @imported="onImported"
    />
  </NCard>
</template>
