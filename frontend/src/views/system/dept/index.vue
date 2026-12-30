<script setup lang="ts">
import { computed, h, onMounted, ref } from 'vue'
import { toast } from 'vue-sonner'
import { Pencil, Plus, RefreshCw, Trash2 } from 'lucide-vue-next'
import { NButton, NCard, NDataTable, NTag } from 'naive-ui'
import type { DataTableColumns } from 'naive-ui'
import { deleteDeptApi, deptTreeApi } from '@/api/dept'
import type { DeptEditorTarget, SysDept } from '@/api/dept'
import { confirm } from '@/composables/confirm'
import { useMenuIcon } from '@/composables/useMenuIcon'
import { usePageAccess } from '@/composables/usePageAccess'
import { buildDeptTree, canDeleteDept } from '@/utils/dept-management'
import { t } from '@/i18n'
import DeptEditorDialog from './DeptEditorDialog.vue'

const { store, ensureAccess, ensureMutationAccess } = usePageAccess('dept:list')
const pageIcon = useMenuIcon()
const loading = ref(false)
const deletingId = ref<number | null>(null)
const tree = ref<SysDept[]>([])
const editorTarget = ref<DeptEditorTarget | null>(null)

function renderStatus(status: 0 | 1) {
  return h(
    NTag,
    { size: 'small', type: status === 1 ? 'success' : 'default', bordered: false },
    { default: () => t(status === 1 ? 'common.enabled' : 'common.disabled') },
  )
}

const columns = computed<DataTableColumns<SysDept>>(() => {
  const busy = loading.value || deletingId.value !== null
  return [
    {
      title: t('dept.name'),
      key: 'deptName',
      minWidth: 170,
      fixed: 'left',
      render: (row) => h('span', { class: 'break-words font-medium' }, row.deptName),
    },
    {
      title: t('dept.nameEn'),
      key: 'deptNameEn',
      minWidth: 150,
      render: (row) => h('span', { class: 'break-words' }, row.deptNameEn || '-'),
    },
    {
      title: t('dept.code'),
      key: 'deptCode',
      width: 112,
      render: (row) => h('code', { class: 'break-all text-xs' }, row.deptCode),
    },
    { title: t('dept.sort'), key: 'sortOrder', width: 56 },
    {
      title: t('user.status'),
      key: 'status',
      width: 78,
      render: (row) => renderStatus(row.status),
    },
    {
      title: t('dept.remark'),
      key: 'remark',
      minWidth: 110,
      render: (row) => h('span', { class: 'break-words opacity-80' }, row.remark || '-'),
    },
    {
      title: t('user.actions'),
      key: 'actions',
      width: 224,
      fixed: 'right',
      render: (row) => {
        const buttons = []
        if (store.hasPermission('dept:add')) {
          const blocked = row.status !== 1
          buttons.push(h(
            NButton,
            {
              size: 'tiny',
              type: 'primary',
              disabled: busy || blocked,
              title: blocked ? t('dept.parentDisabledHint') : undefined,
              onClick: () => openCreate(row.id),
            },
            { icon: () => h(Plus, { size: 14 }), default: () => t('dept.addChild') },
          ))
        }
        if (store.hasPermission('dept:update')) {
          buttons.push(h(
            NButton,
            {
              size: 'tiny',
              type: 'primary',
              disabled: busy,
              onClick: () => openEdit(row),
            },
            { icon: () => h(Pencil, { size: 14 }), default: () => t('common.edit') },
          ))
        }
        if (store.hasPermission('dept:delete')) {
          const deletable = canDeleteDept(row)
          const blockedHint = row.parentId === 0 ? t('dept.rootProtected') : t('dept.hasChildren')
          buttons.push(h(
            NButton,
            {
              size: 'tiny',
              type: 'primary',
              disabled: busy || !deletable,
              title: deletable ? undefined : blockedHint,
              onClick: () => { void deleteDept(row) },
            },
            {
              icon: () => h(deletingId.value === row.id ? RefreshCw : Trash2, {
                size: 14,
                class: deletingId.value === row.id ? 'animate-spin' : '',
              }),
              default: () => t('common.delete'),
            },
          ))
        }
        return h('div', { class: 'flex items-center gap-1 whitespace-nowrap' }, buttons)
      },
    },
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
    if (!await ensureAccess('dept:list', force)) return
    tree.value = buildDeptTree(await deptTreeApi())
  } catch {
    // Request errors are reported by the interceptor.
  } finally {
    loading.value = false
  }
}

function openCreate(parentId = 0): void {
  if (loading.value || !store.hasPermission('dept:add')) return
  editorTarget.value = { dept: null, parentId }
}

function openEdit(row: SysDept): void {
  if (loading.value || !store.hasPermission('dept:update')) return
  editorTarget.value = { dept: row, parentId: row.parentId }
}

async function deleteDept(row: SysDept): Promise<void> {
  if (!canDeleteDept(row) || deletingId.value !== null) return
  deletingId.value = row.id
  try {
    const ok = await confirm(t('dept.deleteConfirm', { name: row.deptName }), {
      title: t('dept.delete'),
      confirmText: t('common.delete'),
      danger: true,
      detail: t('common.dangerHint'),
    })
    if (!ok || !await ensureMutationAccess('dept:delete')) return
    await deleteDeptApi(row.id)
    toast.success(t('dept.deleteSuccess'))
    if (await ensureAccess()) await loadData(false)
  } catch {
    // A department with children or users cannot be deleted; show the backend message.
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
          {{ t('dept.list') }}
        </h2>
        <div class="flex flex-wrap items-center gap-2">
          <NButton v-permission="'dept:add'" type="primary" size="small" :disabled="loading" @click="openCreate()">
            <template #icon><Plus :size="16" /></template>
            {{ t('dept.add') }}
          </NButton>
          <NButton type="primary" size="small" :disabled="loading" @click="loadData()">
            <template #icon><RefreshCw :size="16" :class="{ 'animate-spin': loading }" /></template>
            {{ t('common.refresh') }}
          </NButton>
        </div>
      </div>

      <NDataTable
        size="small"
        :data="tree"
        :columns="columns"
        :loading="loading"
        :scroll-x="tableScrollX"
        :row-key="(row: SysDept) => row.id"
        default-expand-all
      >
        <template #empty>
          <div class="py-10 text-center text-sm opacity-60">
            {{ t('dept.noData') }}
          </div>
        </template>
      </NDataTable>
    </div>

    <DeptEditorDialog
      :target="editorTarget"
      :tree="tree"
      @close="editorTarget = null"
      @saved="loadData(false)"
    />
  </NCard>
</template>
