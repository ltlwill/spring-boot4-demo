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
  NInputNumber,
  NModal,
  NRadio,
  NRadioGroup,
  NSelect,
  NTag,
} from 'naive-ui'
import type { DataTableColumns, PaginationProps, SelectOption } from 'naive-ui'
import { createRoleApi, deleteRoleApi, exportRolesApi, importRolesApi, pageRolesApi, roleImportTemplateApi, updateRoleApi } from '@/api/role'
import type { RoleExportQuery, SysRole } from '@/api/role'
import { confirm } from '@/composables/confirm'
import { usePageAccess } from '@/composables/usePageAccess'
import { useMenuIcon } from '@/composables/useMenuIcon'
import { canManageRole, newRoleDraft, roleDraftFrom, rolePayload, validateRoleDraft } from '@/utils/role-management'
import { roleDisplayName } from '@/utils/role-display'
import { t } from '@/i18n'
import { readExportError, saveBlob } from '@/utils/audit-log'
import ExcelImportDialog from '@/components/ExcelImportDialog.vue'
import RolePermissionsDialog from './RolePermissionsDialog.vue'

const { store, ensureAccess, ensureMutationAccess } = usePageAccess('role:list')
const pageIcon = useMenuIcon()
const loading = ref(false)
const exporting = ref(false)
const importVisible = ref(false)
const deletingId = ref<number | null>(null)
const tableData = ref<SysRole[]>([])
const total = ref(0)
const pageQuery = reactive({ current: 1, size: 10 })
const filters = reactive<{ roleName: string; roleCode: string; status: '' | 0 | 1 }>({
  roleName: '',
  roleCode: '',
  status: '',
})
const hasFilters = computed(() => Boolean(filters.roleName.trim() || filters.roleCode.trim() || filters.status !== ''))
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageQuery.size)))
const importRules = computed(() => [
  t('excel.importRulesBasic'),
  t('role.importRuleMatch'),
  t('role.importRuleAdmin'),
  t('role.importRuleColumns'),
])

const dialogVisible = ref(false)
const editing = ref<SysRole | null>(null)
const draft = reactive(newRoleDraft())
const attempted = ref(false)
const errors = computed(() => (attempted.value ? validateRoleDraft(draft) : {}))
const submitting = ref(false)
const grantRole = ref<SysRole | null>(null)
const editPermission = computed(() => (editing.value ? 'role:update' : 'role:add'))

const statusOptions = computed<SelectOption[]>(() => [
  { label: t('user.allStatuses'), value: '' },
  { label: t('common.enabled'), value: 1 },
  { label: t('common.disabled'), value: 0 },
])
const editorStatusOptions = computed<SelectOption[]>(() => [
  { label: t('common.enabled'), value: 1 },
  { label: t('common.disabled'), value: 0 },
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

function renderStatus(status?: number) {
  return h(
    NTag,
    { size: 'small', type: status === 1 ? 'success' : 'default', bordered: false },
    { default: () => (status === 1 ? t('common.enabled') : t('common.disabled')) },
  )
}

const columns = computed<DataTableColumns<SysRole>>(() => {
  const busy = loading.value || deletingId.value !== null
  const startIndex = (pageQuery.current - 1) * pageQuery.size
  return [
    {
      title: t('common.index'),
      key: 'index',
      width: 56,
      fixed: 'left',
      render: (_row, index) => startIndex + index + 1,
    },
    {
      title: t('role.name'),
      key: 'roleName',
      width: 120,
      fixed: 'left',
      render: (row) => h('span', { class: 'break-words font-medium' }, roleDisplayName(row)),
    },
    {
      title: t('role.code'),
      key: 'roleCode',
      width: 96,
      fixed: 'left',
      render: (row) => h('code', { class: 'text-xs' }, row.roleCode),
    },
    { title: t('user.status'), key: 'status', width: 84, render: (row) => renderStatus(row.status) },
    { title: t('role.sort'), key: 'sortOrder', width: 56 },
    {
      title: t('role.remark'),
      key: 'remark',
      width: 80,
      render: (row) => h('span', { class: 'break-words' }, row.remark || '-'),
    },
    { title: t('user.createdAt'), key: 'createTime', width: 148, render: (row) => formatTime(row.createTime) },
    { title: t('user.updatedAt'), key: 'updateTime', width: 148, render: (row) => formatTime(row.updateTime) },
    {
      title: t('user.actions'),
      key: 'actions',
      width: 210,
      fixed: 'right',
      render: (row) => {
        if (!canManageRole(row)) {
          return h(
            'span',
            { title: t('role.builtinHint') },
            h(
              NTag,
              { size: 'small', bordered: false },
              { icon: () => h(ShieldCheck, { size: 12 }), default: () => t('role.builtin') },
            ),
          )
        }
        const buttons = []
        if (store.hasPermission('role:update')) {
          buttons.push(
            h(
              NButton,
              { size: 'tiny', type: 'primary', disabled: busy, onClick: () => openEditor(row) },
              { icon: () => h(Pencil, { size: 14 }), default: () => t('common.edit') },
            ),
          )
        }
        if (store.hasPermission('role:grant')) {
          buttons.push(
            h(
              NButton,
              { size: 'tiny', type: 'primary', disabled: busy, onClick: () => { grantRole.value = row } },
              { icon: () => h(KeyRound, { size: 14 }), default: () => t('role.grant') },
            ),
          )
        }
        if (store.hasPermission('role:delete')) {
          buttons.push(
            h(
              NButton,
              { size: 'tiny', type: 'primary', disabled: busy, onClick: () => { void deleteRole(row) } },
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
    },
  ]
})

const tableScrollX = computed(() =>
  columns.value.reduce((sum, column) => sum + (typeof column.width === 'number' ? column.width : 0), 0),
)

function filterQuery(): RoleExportQuery {
  return {
    ...(filters.roleName.trim() ? { roleName: filters.roleName.trim() } : {}),
    ...(filters.roleCode.trim() ? { roleCode: filters.roleCode.trim() } : {}),
    ...(filters.status !== '' ? { status: filters.status } : {}),
  }
}

async function loadData(force = true): Promise<void> {
  if (loading.value) return
  loading.value = true
  try {
    if (!await ensureAccess('role:list', force)) return
    const res = await pageRolesApi({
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
    // Request errors are reported by the interceptor.
  } finally {
    loading.value = false
  }
}

async function exportRoles(): Promise<void> {
  if (exporting.value) return
  exporting.value = true
  try {
    if (!await ensureAccess('role:export')) return
    const blob = await exportRolesApi(filterQuery())
    const error = await readExportError(blob)
    if (error !== null) throw new Error(error || t('excel.exportFailed'))
    saveBlob(blob, `roles-${dayjs().format('YYYYMMDDHHmmss')}.xlsx`)
    toast.success(t('excel.exportSuccess'))
  } catch (error) {
    toast.error((error as Error)?.message || t('excel.exportFailed'))
  } finally {
    exporting.value = false
  }
}

async function openImport(): Promise<void> {
  if (!await ensureAccess('role:import')) return
  importVisible.value = true
}

function onImported(): void {
  void loadData(false)
}

function search(): void {
  if (loading.value) return
  pageQuery.current = 1
  void loadData()
}

function onStatusFilterChange(value: string | number | null): void {
  filters.status = value === 1 ? 1 : value === 0 ? 0 : ''
  search()
}

function resetFilters(): void {
  Object.assign(filters, { roleName: '', roleCode: '', status: '' })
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

function openEditor(row?: SysRole): void {
  if (loading.value || (row && !canManageRole(row))) return
  if (!store.hasPermission(row ? 'role:update' : 'role:add')) return
  editing.value = row ? { ...row } : null
  Object.assign(draft, row ? roleDraftFrom(row) : newRoleDraft())
  attempted.value = false
  dialogVisible.value = true
}

function closeEditor(): void {
  if (!submitting.value) dialogVisible.value = false
}

async function saveRole(): Promise<void> {
  if (submitting.value) return
  attempted.value = true
  if (Object.keys(validateRoleDraft(draft)).length) return
  if (editing.value && !canManageRole(editing.value)) return
  submitting.value = true
  try {
    if (!await ensureMutationAccess(editPermission.value)) return
    if (editing.value) {
      await updateRoleApi(rolePayload(draft, editing.value))
      toast.success(t('role.updateSuccess'))
    } else {
      await createRoleApi(rolePayload(draft))
      toast.success(t('role.createSuccess'))
    }
    dialogVisible.value = false
    if (await ensureAccess()) await loadData(false)
  } catch {
    // Keep the draft on validation/version errors so the user can correct it.
  } finally {
    submitting.value = false
  }
}

async function deleteRole(row: SysRole): Promise<void> {
  if (!canManageRole(row) || deletingId.value !== null) return
  deletingId.value = row.id
  try {
    const ok = await confirm(t('role.deleteConfirm', { name: roleDisplayName(row) }), {
      title: t('role.delete'),
      confirmText: t('common.delete'),
      danger: true,
      detail: t('common.dangerHint'),
    })
    if (!ok || !await ensureMutationAccess('role:delete')) return
    await deleteRoleApi(row.id)
    toast.success(t('role.deleteSuccess'))
    if (tableData.value.length === 1 && pageQuery.current > 1) pageQuery.current--
    if (await ensureAccess()) await loadData(false)
  } catch {
    // A role still assigned to users cannot be deleted; show the backend message.
  } finally {
    deletingId.value = null
  }
}

function feedback(key: keyof SysRole): string {
  const error = errors.value[key as keyof typeof errors.value]
  return error ? t(error) : ''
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
          {{ t('role.list') }}
        </h2>
        <div class="flex flex-wrap items-center gap-2">
          <NButton v-permission="'role:add'" type="primary" size="small" :disabled="loading" @click="openEditor()">
            <template #icon><Plus :size="16" /></template>
            {{ t('role.create') }}
          </NButton>
          <NButton v-permission="'role:export'" type="primary" size="small" :disabled="loading || exporting" @click="exportRoles">
            <template #icon>
              <RefreshCw v-if="exporting" :size="16" class="animate-spin" />
              <Download v-else :size="16" />
            </template>
            {{ t('excel.export') }}
          </NButton>
          <NButton v-permission="'role:import'" type="primary" size="small" :disabled="loading || exporting" @click="openImport">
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
            v-model:value="filters.roleName"
            class="w-full"
            size="small"
            clearable
            :disabled="loading"
            :placeholder="t('role.name')"
            :aria-label="t('role.name')"
          />
        </div>
        <div class="w-full sm:w-44">
          <NInput
            v-model:value="filters.roleCode"
            class="w-full"
            size="small"
            clearable
            :disabled="loading"
            :placeholder="t('role.code')"
            :aria-label="t('role.code')"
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
        :pagination="pagination"
        :scroll-x="tableScrollX"
        :row-key="(row: SysRole) => row.id"
        @update:page="onPageChange"
        @update:page-size="onPageSizeChange"
      >
        <template #empty>
          <div class="py-10 text-center text-sm opacity-60">
            {{ hasFilters ? t('role.noMatches') : t('role.noData') }}
          </div>
        </template>
      </NDataTable>
    </div>

    <NModal
      :show="dialogVisible"
      preset="card"
      :title="editing ? t('role.edit') : t('role.create')"
      :closable="!submitting"
      :mask-closable="!submitting"
      style="width: 560px; max-width: 92vw"
      @update:show="(value: boolean) => { if (!value) closeEditor() }"
    >
      <NForm label-placement="top" @submit.prevent="saveRole">
        <div class="grid grid-cols-1 items-start gap-4 sm:grid-cols-2">
          <NFormItem
            :label="t('role.name')"
            :validation-status="errors.roleName ? 'error' : undefined"
            :feedback="feedback('roleName')"
          >
            <NInput v-model:value="draft.roleName" maxlength="64" clearable :placeholder="t('role.namePlaceholder')" :disabled="submitting" />
          </NFormItem>
          <NFormItem
            :label="t('role.nameEn')"
            :validation-status="errors.roleNameEn ? 'error' : undefined"
            :feedback="feedback('roleNameEn') || t('role.nameEnHint')"
          >
            <NInput v-model:value="draft.roleNameEn" maxlength="64" clearable :placeholder="t('role.nameEnPlaceholder')" :disabled="submitting" />
          </NFormItem>
        </div>
        <NFormItem
          :label="t('role.code')"
          :validation-status="errors.roleCode ? 'error' : undefined"
          :feedback="feedback('roleCode') || t('role.codeHint')"
        >
          <NInput v-model:value="draft.roleCode" maxlength="64" clearable :placeholder="t('role.codePlaceholder')" :disabled="submitting" />
        </NFormItem>
        <div class="grid grid-cols-1 gap-4 sm:grid-cols-2">
          <NFormItem
            :label="t('user.status')"
            :validation-status="errors.status ? 'error' : undefined"
            :feedback="feedback('status')"
          >
            <NRadioGroup v-model:value="draft.status" :disabled="submitting">
              <NRadio v-for="option in editorStatusOptions" :key="option.value" :value="option.value">
                {{ option.label }}
              </NRadio>
            </NRadioGroup>
          </NFormItem>
          <NFormItem
            :label="t('role.sort')"
            :validation-status="errors.sortOrder ? 'error' : undefined"
            :feedback="feedback('sortOrder')"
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
          :label="t('role.remark')"
          :validation-status="errors.remark ? 'error' : undefined"
          :feedback="feedback('remark')"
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

      <p v-if="editing" class="text-xs leading-relaxed opacity-60">{{ t('role.versionHint') }}</p>

      <template #footer>
        <div class="flex flex-wrap justify-end gap-2">
          <NButton :disabled="submitting" @click="closeEditor">
            <template #icon><X :size="16" /></template>
            {{ t('common.cancel') }}
          </NButton>
          <NButton
            v-permission="editPermission"
            type="primary"
            :loading="submitting"
            @click="saveRole"
          >
            <template #icon><Save :size="16" /></template>
            {{ t('common.confirm') }}
          </NButton>
        </div>
      </template>
    </NModal>

    <RolePermissionsDialog :role="grantRole" @close="grantRole = null" @saved="loadData(false)" />
    <ExcelImportDialog
      v-model:show="importVisible"
      :title="t('role.importTitle')"
      template-name="roles-template.xlsx"
      :download-template="roleImportTemplateApi"
      :import-file="importRolesApi"
      :rules="importRules"
      @imported="onImported"
    />
  </NCard>
</template>
