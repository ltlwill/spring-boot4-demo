<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue'
import { toast } from 'vue-sonner'
import {
  Eye,
  EyeOff,
  Pencil,
  Plus,
  RefreshCw,
  RotateCcw,
  ShieldCheck,
  Trash2,
} from 'lucide-vue-next'
import { NButton, NCard, NDataTable, NInput, NSelect, NTag } from 'naive-ui'
import type { DataTableColumns, SelectOption } from 'naive-ui'
import { deleteMenuApi, menuTreeApi } from '@/api/menu'
import type { MenuEditorTarget, MenuType, SysMenu } from '@/api/menu'
import { confirm } from '@/composables/confirm'
import { usePageAccess } from '@/composables/usePageAccess'
import { useMenuIcon } from '@/composables/useMenuIcon'
import { filterMenuTree, publicMenuIds } from '@/utils/menu-management'
import { menuDisplayName } from '@/utils/menu-display'
import { menuIconMap } from '@/utils/menu-icons'
import { t } from '@/i18n'
import MenuItemDialog from './MenuItemDialog.vue'

const { store, ensureAccess, ensureMutationAccess } = usePageAccess('menu:list')
const pageIcon = useMenuIcon()
const loading = ref(false)
const deletingId = ref<number | null>(null)
const tree = ref<SysMenu[]>([])
const filters = reactive<{ keyword: string; menuType: '' | MenuType; status: '' | 0 | 1 }>({
  keyword: '',
  menuType: '',
  status: '',
})
const editorTarget = ref<MenuEditorTarget | null>(null)

const hasFilters = computed(() => Boolean(filters.keyword.trim() || filters.menuType !== '' || filters.status !== ''))
const data = computed(() => filterMenuTree(tree.value, filters.keyword, filters.menuType, filters.status))
const publicIds = computed(() => publicMenuIds(tree.value))

const typeOptions = computed<SelectOption[]>(() => [
  { label: t('menuPage.allTypes'), value: '' },
  { label: t('menuPage.directory'), value: 1 },
  { label: t('menuPage.page'), value: 2 },
  { label: t('menuPage.button'), value: 3 },
  { label: t('menuPage.external'), value: 4 },
])
const statusOptions = computed<SelectOption[]>(() => [
  { label: t('menuPage.allStatuses'), value: '' },
  { label: t('common.enabled'), value: 1 },
  { label: t('common.disabled'), value: 0 },
])

function menuLabel(menu: SysMenu): string {
  return menuDisplayName(menu)
}

function typeLabel(menu: SysMenu): string {
  return t(
    menu.menuType === 1 ? 'menuPage.directory'
      : menu.menuType === 2 ? 'menuPage.page'
        : menu.menuType === 3 ? 'menuPage.button'
          : 'menuPage.external',
  )
}

function typeTagColor(menu: SysMenu): 'default' | 'info' | 'warning' | 'success' {
  return menu.menuType === 1 ? 'default' : menu.menuType === 2 ? 'info' : menu.menuType === 3 ? 'warning' : 'success'
}

function renderTag(text: string, type: 'default' | 'info' | 'warning' | 'success') {
  return h(NTag, { size: 'small', type, bordered: false }, { default: () => text })
}

const columns = computed<DataTableColumns<SysMenu>>(() => {
  const busy = loading.value || deletingId.value !== null
  return [
    {
      title: t('menuPage.name'),
      key: 'menuName',
      width: 220,
      fixed: 'left',
      render: (row) => {
        const icon = row.icon ? menuIconMap[row.icon] : undefined
        return h('div', { class: 'inline-flex max-w-full flex-wrap items-center gap-1.5 align-middle' }, [
          icon ? h(icon, { size: 15, class: 'shrink-0 opacity-70' }) : null,
          h('span', { class: 'min-w-0 break-words font-medium' }, menuLabel(row)),
          row.builtin === 1
            ? h(NTag, { size: 'small', bordered: false }, {
                icon: () => h(ShieldCheck, { size: 12 }),
                default: () => t('menuPage.builtin'),
              })
            : null,
        ])
      },
    },
    {
      title: t('menuPage.type'),
      key: 'menuType',
      width: 64,
      render: (row) => renderTag(typeLabel(row), typeTagColor(row)),
    },
    {
      title: t('menuPage.accessType'),
      key: 'isPublic',
      width: 96,
      render: (row) => publicIds.value.has(row.id)
        ? renderTag(t('menuPage.accessPublic'), 'info')
        : renderTag(t('menuPage.accessAuthorized'), 'default'),
    },
    {
      title: t('menuPage.route'),
      key: 'routePath',
      minWidth: 90,
      render: (row) => h('code', { class: 'break-all text-xs' }, row.routePath || '-'),
    },
    {
      title: t('menuPage.permission'),
      key: 'permission',
      minWidth: 96,
      render: (row) => h('code', { class: 'break-all text-xs' }, row.permission || '-'),
    },
    { title: t('menuPage.sort'), key: 'sortOrder', width: 50 },
    {
      title: t('menuPage.status'),
      key: 'status',
      width: 92,
      render: (row) =>
        h('div', { class: 'flex items-center gap-1.5 whitespace-nowrap' }, [
          renderTag(row.status === 1 ? t('common.enabled') : t('common.disabled'), row.status === 1 ? 'success' : 'default'),
          h(
            row.visible === 1 ? Eye : EyeOff,
            {
              size: 14,
              class: 'text-base-content/50',
              title: row.visible === 1 ? t('menuPage.shown') : t('menuPage.hidden'),
            },
          ),
        ]),
    },
    {
      title: t('user.actions'),
      key: 'actions',
      width: 260,
      fixed: 'right',
      render: (row) => {
        const buttons = []
        if (store.hasPermission('menu:add') && (row.menuType === 1 || row.menuType === 2)) {
          buttons.push(h(
            NButton,
            {
              size: 'tiny',
              type: 'primary',
              disabled: busy,
              onClick: () => openCreate(row.id),
            },
            { icon: () => h(Plus, { size: 14 }), default: () => t('menuPage.addChild') },
          ))
        }
        if (store.hasPermission('menu:update')) {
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
        if (store.hasPermission('menu:delete') && row.builtin !== 1) {
          const blocked = Boolean(row.children?.length)
          buttons.push(h(
            NButton,
            {
              size: 'tiny',
              type: 'primary',
              disabled: busy || blocked,
              title: blocked ? t('menuPage.hasChildren') : undefined,
              onClick: () => { void deleteMenu(row) },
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
    if (!await ensureAccess('menu:list', force)) return
    tree.value = await menuTreeApi()
  } catch {
    // Request errors are reported by the interceptor.
  } finally {
    loading.value = false
  }
}

/** 菜单增删改后同步侧边栏使用的菜单树，避免需要刷新页面才能看到新名称 */
async function refreshUserMenus(): Promise<void> {
  try {
    await store.fetchInfo()
  } catch {
    // Sidebar refresh is best-effort; the list itself already reflects the change.
  }
}

function afterSaved(): void {
  void loadData(false)
  void refreshUserMenus()
}

function resetFilters(): void {
  Object.assign(filters, { keyword: '', menuType: '', status: '' })
}

function onMenuTypeFilterChange(value: number | string | null): void {
  filters.menuType = value === 1 || value === 2 || value === 3 || value === 4 ? value : ''
}

function onStatusFilterChange(value: number | string | null): void {
  filters.status = value === 1 ? 1 : value === 0 ? 0 : ''
}

function openCreate(parentId = 0): void {
  if (loading.value || !store.hasPermission('menu:add')) return
  editorTarget.value = { menu: null, parentId }
}

function openEdit(row: SysMenu): void {
  if (loading.value || !store.hasPermission('menu:update')) return
  editorTarget.value = { menu: row, parentId: row.parentId }
}

async function deleteMenu(row: SysMenu): Promise<void> {
  if (row.builtin === 1 || row.children?.length || deletingId.value !== null) return
  deletingId.value = row.id
  try {
    const ok = await confirm(t('menuPage.deleteConfirm', { name: menuLabel(row) }), {
      title: t('menuPage.delete'),
      confirmText: t('common.delete'),
      danger: true,
      detail: t('common.dangerHint'),
    })
    if (!ok || !await ensureMutationAccess('menu:delete')) return
    await deleteMenuApi(row.id)
    toast.success(t('menuPage.deleteSuccess'))
    if (await ensureAccess()) await loadData(false)
    void refreshUserMenus()
  } catch {
    // A menu with children or a built-in menu cannot be deleted; show the backend message.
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
          {{ t('menuPage.list') }}
        </h2>
        <div class="flex flex-wrap items-center gap-2">
          <NButton v-permission="'menu:add'" type="primary" size="small" :disabled="loading" @click="openCreate()">
            <template #icon><Plus :size="16" /></template>
            {{ t('menuPage.addRoot') }}
          </NButton>
          <NButton type="primary" size="small" :disabled="loading" @click="loadData()">
            <template #icon><RefreshCw :size="16" :class="{ 'animate-spin': loading }" /></template>
            {{ t('common.refresh') }}
          </NButton>
        </div>
      </div>

      <div class="flex flex-wrap items-center gap-3">
        <div class="min-w-0 flex-1 sm:max-w-64">
          <NInput
            v-model:value="filters.keyword"
            class="w-full"
            size="small"
            clearable
            :disabled="loading"
            :placeholder="t('menuPage.keywordPlaceholder')"
            :aria-label="t('menuPage.keywordPlaceholder')"
          />
        </div>
        <div class="w-full sm:w-32">
          <NSelect
            :value="filters.menuType"
            class="w-full"
            size="small"
            clearable
            :options="typeOptions"
            :disabled="loading"
            :aria-label="t('menuPage.type')"
            @update:value="onMenuTypeFilterChange"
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
            :aria-label="t('menuPage.status')"
            @update:value="onStatusFilterChange"
          />
        </div>
        <NButton type="primary" size="small" :disabled="loading" @click="resetFilters">
          <template #icon><RotateCcw :size="16" /></template>
          {{ t('common.reset') }}
        </NButton>
      </div>

      <NDataTable
        size="small"
        :data="data"
        :columns="columns"
        :loading="loading"
        :scroll-x="tableScrollX"
        :row-key="(row: SysMenu) => row.id"
        default-expand-all
      >
        <template #empty>
          <div class="py-10 text-center text-sm opacity-60">
            {{ hasFilters ? t('menuPage.noMatches') : t('menuPage.noData') }}
          </div>
        </template>
      </NDataTable>
    </div>

    <MenuItemDialog
      :target="editorTarget"
      :tree="tree"
      @close="editorTarget = null"
      @saved="afterSaved"
    />
  </NCard>
</template>
