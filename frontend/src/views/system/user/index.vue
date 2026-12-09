<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue'
import { toast } from 'vue-sonner'
import dayjs from 'dayjs'
import {
  KeyRound,
  Pencil,
  Plus,
  RefreshCw,
  RotateCcw,
  Save,
  Search,
  ShieldCheck,
  Trash2,
  Users,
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
  NSelect,
  NSwitch,
} from 'naive-ui'
import type { DataTableColumns, PaginationProps, SelectOption } from 'naive-ui'
import { createUserApi, deleteUserApi, pageUsersApi, resetUserPasswordApi, updateUserApi } from '@/api/user'
import type { SysUser } from '@/api/user'
import { confirm } from '@/composables/confirm'
import { t } from '@/i18n'
import { usePageAccess } from '@/composables/usePageAccess'
import { useDict } from '@/composables/useDict'
import { canDeleteUser, passwordError, passwordStrengthError, userStatusPayload } from '@/utils/role-management'
import DictTag from '@/components/DictTag.vue'
import UserRolesDialog from './UserRolesDialog.vue'
import PasswordStrengthMeter from './PasswordStrengthMeter.vue'

const { store, ensureAccess } = usePageAccess('user:list')
const { options: statusDictOptions } = useDict('common_status')
const assignmentUser = ref<SysUser | null>(null)
const editingUser = ref<SysUser | null>(null)
const deletingId = ref<number | null>(null)
const loading = ref(false)
const tableData = ref<SysUser[]>([])
const total = ref(0)
const pageQuery = reactive({ current: 1, size: 10 })
const filters = reactive<{ username: string; nickname: string; status: '' | '0' | '1' }>({
  username: '',
  nickname: '',
  status: '',
})
const hasFilters = computed(
  () => Boolean(filters.username.trim() || filters.nickname.trim() || filters.status !== ''),
)

const dialogVisible = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const submitting = ref(false)
const attempted = ref(false)
const editorForm = reactive({ username: '', nickname: '', status: 1, password: '', passwordConfirm: '' })

const resetTarget = ref<SysUser | null>(null)
const resetForm = reactive({ password: '', confirm: '' })
const resetAttempted = ref(false)
const resetSubmitting = ref(false)

const usernameError = computed(() =>
  attempted.value && !editorForm.username.trim() ? t('user.usernamePlaceholder') : '',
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

function statusText(value: number): string {
  return statusDictOptions.value.find(option => option.value === String(value))?.label
    ?? (value === 1 ? t('common.enabled') : t('common.disabled'))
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
    { title: t('user.status'), key: 'status', width: 76, render: (row) => h(DictTag, { code: 'common_status', value: row.status }) },
    { title: t('user.createdAt'), key: 'createTime', width: 156, render: (row) => formatTime(row.createTime) },
    { title: t('user.updatedAt'), key: 'updateTime', width: 156, render: (row) => formatTime(row.updateTime) },
    actions,
  ]
})

const tableScrollX = computed(() =>
  columns.value.reduce((sum, column) => sum + (typeof column.width === 'number' ? column.width : 0), 0),
)

async function loadData(force = true): Promise<void> {
  if (loading.value) return
  loading.value = true
  try {
    if (!await ensureAccess('user:list', force)) return
    const res = await pageUsersApi({
      current: pageQuery.current,
      size: pageQuery.size,
      ...(filters.username.trim() ? { username: filters.username.trim() } : {}),
      ...(filters.nickname.trim() ? { nickname: filters.nickname.trim() } : {}),
      ...(filters.status !== '' ? { status: Number(filters.status) } : {}),
    })
    tableData.value = res.records ?? []
    total.value = res.total ?? 0
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    loading.value = false
  }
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

function handleReset(): void {
  if (loading.value) return
  filters.username = ''
  filters.nickname = ''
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
  Object.assign(editorForm, { username: '', nickname: '', status: 1, password: '', passwordConfirm: '' })
  attempted.value = false
  dialogVisible.value = true
}

function openEdit(row: SysUser): void {
  if (!store.hasPermission('user:update')) return
  editingUser.value = row
  dialogMode.value = 'edit'
  Object.assign(editorForm, {
    username: row.username,
    nickname: row.nickname ?? '',
    status: userStatusPayload(row) ?? 1,
    password: '',
    passwordConfirm: '',
  })
  attempted.value = false
  dialogVisible.value = true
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
    if (!await ensureAccess('user:reset-password')) return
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
  if (dialogMode.value === 'create' && passwordError(editorForm.password, editorForm.passwordConfirm)) return
  submitting.value = true
  try {
    if (!await ensureAccess(dialogMode.value === 'create' ? 'user:add' : 'user:update')) return
    if (dialogMode.value === 'create') {
      await createUserApi({
        username: editorForm.username,
        nickname: editorForm.nickname,
        status: editorForm.status,
        password: editorForm.password,
      })
      toast.success(t('user.createSuccess'))
    } else {
      const current = editingUser.value
      await updateUserApi({
        ...current,
        username: editorForm.username,
        nickname: editorForm.nickname,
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
    })
    if (!ok || !await ensureAccess('user:delete')) return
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
})
</script>

<template>
  <NCard size="small">
    <div class="flex flex-col gap-4">
      <div class="flex flex-wrap items-center justify-between gap-3">
        <h2 class="flex items-center gap-2 text-base font-semibold">
          <Users :size="18" />
          {{ t('user.list') }}
        </h2>
        <div class="flex flex-wrap items-center gap-2">
          <NButton v-permission="'user:add'" type="primary" size="small" :disabled="loading" @click="openCreate">
            <template #icon><Plus :size="16" /></template>
            {{ t('user.create') }}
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
        <div class="w-full sm:w-32">
          <NSelect
            :value="filters.status"
            class="w-full"
            size="small"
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
      style="width: 480px; max-width: 92vw"
      @update:show="(value: boolean) => { if (!value) closeEditor() }"
    >
      <NForm label-placement="top" @submit.prevent="onSubmit">
        <NFormItem
          :label="t('user.username')"
          :validation-status="usernameError ? 'error' : undefined"
          :feedback="usernameError"
        >
          <NInput
            v-model:value="editorForm.username"
            :disabled="submitting || dialogMode === 'edit'"
            :placeholder="t('user.usernamePlaceholder')"
          />
        </NFormItem>
        <NFormItem :label="t('user.nickname')">
          <NInput
            v-model:value="editorForm.nickname"
            :placeholder="t('user.nicknamePlaceholder')"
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
            :placeholder="t('user.passwordConfirmPlaceholder')"
            :disabled="submitting"
          />
        </NFormItem>
        <NFormItem :label="t('user.status')">
          <div class="flex items-center gap-3">
            <NSwitch
              v-model:value="editorForm.status"
              :checked-value="1"
              :unchecked-value="0"
              :disabled="submitting || editingUser?.id === 1"
            />
            <span class="text-sm opacity-60">
              {{ statusText(editorForm.status) }}
            </span>
          </div>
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
  </NCard>
</template>
