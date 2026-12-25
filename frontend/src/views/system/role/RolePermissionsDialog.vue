<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ChevronDown, ChevronRight, ChevronsDownUp, ChevronsUpDown, KeyRound, RefreshCw, Save, Search, X } from 'lucide-vue-next'
import { toast } from 'vue-sonner'
import { NButton, NInput, NModal, NSelect, NSpin, NTag } from 'naive-ui'
import type { SelectOption } from 'naive-ui'
import { getRoleMenusApi, saveRoleMenusApi } from '@/api/role'
import type { SysRole } from '@/api/role'
import { menuGrantTreeApi } from '@/api/menu'
import type { MenuType, SysMenu } from '@/api/menu'
import { usePageAccess } from '@/composables/usePageAccess'
import {
  canGrantMenuSelection,
  filterMenuTree,
  findMenu,
  menuSelectionSummaries,
  publicMenuIds,
  selectableMenuIds,
  toggleMenuSelection,
} from '@/utils/menu-management'
import { menuDisplayName } from '@/utils/menu-display'
import { canManageRole } from '@/utils/role-management'
import { roleDisplayName } from '@/utils/role-display'
import { t } from '@/i18n'

const props = defineProps<{ role: SysRole | null }>()
const emit = defineEmits<{ close: []; saved: [] }>()
const { store, ensureAccess, ensureMutationAccess } = usePageAccess('role:list')
const loading = ref(false)
const saving = ref(false)
const ready = ref(false)
const tree = ref<SysMenu[]>([])
const selected = ref<number[]>([])
const original = ref<number[]>([])
const version = ref<number | null>(null)
const keyword = ref('')
const typeFilter = ref<'' | MenuType>('')
const expanded = ref<Set<number>>(new Set())
let requestId = 0

const filtering = computed(() => Boolean(keyword.value.trim() || typeFilter.value !== ''))
const visibleTree = computed(() => filterMenuTree(tree.value, keyword.value, typeFilter.value))
const selectable = computed(() => selectableMenuIds(tree.value, store.roles, store.permissions))
const publicIds = computed(() => publicMenuIds(tree.value))
/** 统计包含公开节点与已授予但超出范围的节点，避免阻塞态下勾选项被隐藏或半选态失真 */
const counted = computed(() => new Set([...selectable.value, ...selected.value, ...publicIds.value]))
const autoSelected = computed(() => [...selected.value, ...publicIds.value])
const summaries = computed(() => menuSelectionSummaries(tree.value, autoSelected.value, counted.value))
const canGrantOriginal = computed(() => original.value.every((id) => selectable.value.has(id) || publicIds.value.has(id)))
const typeOptions = computed<SelectOption[]>(() => [
  { label: t('role.grantTypeAll'), value: '' },
  { label: t('menuPage.directory'), value: 1 },
  { label: t('menuPage.page'), value: 2 },
  { label: t('menuPage.button'), value: 3 },
  { label: t('menuPage.external'), value: 4 },
])

/** 只把展开状态作用于可见行，筛选时强制展开全部命中路径 */
const rows = computed(() => {
  const out: { menu: SysMenu; depth: number }[] = []
  const walk = (nodes: SysMenu[], depth: number): void => {
    for (const node of nodes) {
      out.push({ menu: node, depth })
      const children = node.children ?? []
      if (children.length && (filtering.value || expanded.value.has(node.id))) walk(children, depth + 1)
    }
  }
  walk(visibleTree.value, 0)
  return out
})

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

function summaryOf(menu: SysMenu): { chosen: number; total: number } {
  return summaries.value.get(menu.id) ?? { chosen: 0, total: 0 }
}

function selectionState(menu: SysMenu): 'checked' | 'indeterminate' | 'unchecked' {
  const { chosen, total } = summaryOf(menu)
  if (!total || !chosen) return 'unchecked'
  return chosen === total ? 'checked' : 'indeterminate'
}

function isOpen(menu: SysMenu): boolean {
  return filtering.value || expanded.value.has(menu.id)
}

function toggleExpanded(id: number): void {
  const next = new Set(expanded.value)
  if (next.has(id)) next.delete(id)
  else next.add(id)
  expanded.value = next
}

function expandAll(): void {
  const open = new Set<number>()
  const walk = (nodes: SysMenu[]): void => {
    for (const node of nodes) {
      if (node.children?.length) open.add(node.id)
      walk(node.children ?? [])
    }
  }
  walk(visibleTree.value)
  expanded.value = open
}

function collapseAll(): void {
  expanded.value = new Set()
}

/** 打开时自动展开包含已选按钮的分支，避免已选项藏起来看不见 */
function expandedForSelection(): Set<number> {
  const stats = menuSelectionSummaries(tree.value, autoSelected.value, counted.value)
  const open = new Set<number>()
  const walk = (nodes: SysMenu[]): void => {
    for (const node of nodes) {
      if (node.children?.length && (stats.get(node.id)?.chosen ?? 0) > 0) open.add(node.id)
      walk(node.children ?? [])
    }
  }
  walk(tree.value)
  return open
}

function onTypeFilterChange(value: string | number | null): void {
  typeFilter.value = value === 1 || value === 2 || value === 3 || value === 4 ? value : ''
}

function close(): void {
  if (!saving.value) emit('close')
}

async function load(): Promise<void> {
  const role = props.role
  if (!role || !canManageRole(role)) return
  const current = ++requestId
  loading.value = true
  ready.value = false
  selected.value = []
  original.value = []
  version.value = null
  keyword.value = ''
  typeFilter.value = ''
  expanded.value = new Set()
  try {
    if (!await ensureAccess('role:grant', true, () => current === requestId)) return
    const [menus, grants] = await Promise.all([menuGrantTreeApi(), getRoleMenusApi(role.id)])
    if (current !== requestId) return
    tree.value = menus
    const publicSet = publicMenuIds(menus)
    const granted = grants.menuIds.filter((id) => !publicSet.has(id))
    original.value = [...granted]
    selected.value = [...granted]
    version.value = grants.version
    expanded.value = expandedForSelection()
    ready.value = true
  } catch {
    // The dialog stays open with an explicit retry action.
  } finally {
    if (current === requestId) loading.value = false
  }
}

function toggle(id: number, event: Event): void {
  const input = event.target as HTMLInputElement
  const checked = input.checked
  if (saving.value || !ready.value || !canGrantOriginal.value || !selectable.value.has(id)) {
    const menu = findMenu(tree.value, id)
    if (menu) {
      const state = selectionState(menu)
      input.checked = state === 'checked'
      input.indeterminate = state === 'indeterminate'
    }
    return
  }
  selected.value = toggleMenuSelection(selected.value, tree.value, id, checked, selectable.value)
    .filter((nodeId) => !publicIds.value.has(nodeId))
}

async function save(): Promise<void> {
  const role = props.role
  if (!role || !canManageRole(role) || !ready.value || version.value === null || saving.value) return
  saving.value = true
  try {
    if (!await ensureMutationAccess('role:grant')) return
    if (!canGrantOriginal.value || !canGrantMenuSelection(tree.value, selected.value, store.roles, store.permissions)) {
      toast.error(t('role.grantDenied'))
      return
    }
    await saveRoleMenusApi(role.id, { menuIds: [...selected.value], version: version.value })
    toast.success(t('role.grantSuccess'))
    emit('close')
    if (await ensureAccess()) emit('saved')
  } catch {
    // Preserve the selection; the version hint explains how to recover conflicts.
  } finally {
    saving.value = false
  }
}

watch(() => props.role, (role, _previous, onCleanup) => {
  onCleanup(() => { requestId++ })
  if (role) void load()
  else requestId++
}, { flush: 'post' })
</script>

<template>
  <NModal
    :show="Boolean(role)"
    preset="card"
    :closable="!saving"
    :mask-closable="!saving"
    style="width: 640px; max-width: 92vw"
    @update:show="(value: boolean) => { if (!value) close() }"
  >
    <template #header>
      <h3 class="flex items-start gap-2 text-base font-semibold">
        <KeyRound class="mt-1 size-5 shrink-0" />
        <span class="min-w-0 break-words">{{ t('role.grantFor', { name: role ? roleDisplayName(role) : '' }) }}</span>
      </h3>
    </template>

    <p class="text-sm leading-relaxed opacity-60">{{ t('role.grantHint') }}</p>
    <p v-if="!store.roles.includes('admin')" class="mt-2 text-sm leading-relaxed opacity-70">{{ t('role.grantLimit') }}</p>
    <p v-if="ready && !canGrantOriginal" role="alert" class="mt-2 text-sm leading-relaxed text-warning">{{ t('role.grantBlocked') }}</p>

    <div class="relative mt-4 min-h-56 max-h-[min(55vh,32rem)] overflow-y-auto pr-1" :aria-busy="loading">
      <div v-if="loading" class="absolute inset-0 flex items-center justify-center">
        <NSpin size="medium" :aria-label="t('common.refresh')" />
      </div>
      <div v-else-if="!ready" class="flex min-h-56 flex-col items-center justify-center gap-3">
        <p class="text-sm opacity-60">{{ t('role.loadFailed') }}</p>
        <NButton type="primary" size="small" @click="load">
          <template #icon><RefreshCw :size="16" /></template>
          {{ t('common.refresh') }}
        </NButton>
      </div>
      <template v-else>
        <div class="sticky top-0 z-10 flex flex-wrap items-center gap-2 border-b border-base-300 bg-base-100 py-2">
          <div class="w-full sm:w-44">
            <NInput
              v-model:value="keyword"
              size="small"
              clearable
              :placeholder="t('role.grantSearch')"
              :aria-label="t('role.grantSearch')"
            >
              <template #prefix><Search :size="14" /></template>
            </NInput>
          </div>
          <div class="w-full sm:w-28">
            <NSelect
              :value="typeFilter"
              size="small"
              clearable
              :options="typeOptions"
              :aria-label="t('role.grantType')"
              @update:value="onTypeFilterChange"
            />
          </div>
          <span class="text-xs tabular-nums opacity-60">{{ t('role.grantSelected', { count: selected.length }) }}</span>
          <div class="ml-auto flex items-center gap-1">
            <NButton size="tiny" text @click="expandAll">
              <template #icon><ChevronsUpDown :size="14" /></template>
              {{ t('role.grantExpandAll') }}
            </NButton>
            <NButton size="tiny" text @click="collapseAll">
              <template #icon><ChevronsDownUp :size="14" /></template>
              {{ t('role.grantCollapseAll') }}
            </NButton>
          </div>
        </div>

        <form id="role-grant-form" @submit.prevent="save">
          <fieldset :disabled="saving || !canGrantOriginal" class="min-w-0 pt-1">
            <div
              v-for="row in rows"
              :key="row.menu.id"
              class="flex min-w-0 items-start gap-1 rounded-md px-1 py-1.5 hover:bg-base-200/60"
              :style="{ paddingLeft: `${row.depth * 1.25 + 0.25}rem` }"
            >
              <button
                v-if="row.menu.children?.length"
                type="button"
                class="mt-0.5 flex size-5 shrink-0 cursor-pointer items-center justify-center rounded text-base-content/60 hover:bg-base-300 disabled:cursor-default disabled:opacity-50"
                :disabled="filtering"
                :aria-expanded="isOpen(row.menu)"
                :aria-label="isOpen(row.menu) ? t('role.grantCollapseNode') : t('role.grantExpandNode')"
                @click="toggleExpanded(row.menu.id)"
              >
                <ChevronDown v-if="isOpen(row.menu)" :size="14" />
                <ChevronRight v-else :size="14" />
              </button>
              <span v-else class="size-5 shrink-0" aria-hidden="true" />
              <label class="flex min-w-0 flex-1 cursor-pointer items-start gap-2">
                <input
                  type="checkbox"
                  class="checkbox checkbox-sm mt-0.5 shrink-0 cursor-pointer"
                  :value="row.menu.id"
                  :checked="selectionState(row.menu) === 'checked'"
                  :indeterminate="selectionState(row.menu) === 'indeterminate'"
                  :disabled="saving || !canGrantOriginal || !selectable.has(row.menu.id)"
                  @change="toggle(row.menu.id, $event)"
                />
                <span class="min-w-0 flex-1 text-sm">
                  <span class="block break-words font-medium">{{ menuLabel(row.menu) }}</span>
                  <span class="flex flex-wrap items-center gap-2 text-xs opacity-60">
                    <span>{{ typeLabel(row.menu) }}</span>
                    <NTag v-if="publicIds.has(row.menu.id)" size="small" type="info" :bordered="false">
                      {{ t('role.grantPublic') }}
                    </NTag>
                    <code v-if="row.menu.permission" class="break-all">{{ row.menu.permission }}</code>
                    <span v-if="row.menu.children?.length && summaryOf(row.menu).total" class="tabular-nums">
                      {{ summaryOf(row.menu).chosen }}/{{ summaryOf(row.menu).total }}
                    </span>
                  </span>
                </span>
              </label>
            </div>
            <p v-if="rows.length === 0" class="py-12 text-center text-sm opacity-60">
              {{ filtering ? t('role.grantNoMatch') : t('role.noPermissions') }}
            </p>
          </fieldset>
        </form>
      </template>
    </div>
    <p class="mt-3 text-xs leading-relaxed opacity-60">{{ t('role.versionHint') }}</p>

    <template #footer>
      <div class="flex flex-wrap justify-end gap-2">
        <NButton :disabled="saving" @click="close">
          <template #icon><X :size="16" /></template>
          {{ t('common.cancel') }}
        </NButton>
        <NButton
          v-permission="'role:grant'"
          attr-type="submit"
          form="role-grant-form"
          type="primary"
          :loading="saving"
          :disabled="loading || !ready || !canGrantOriginal"
        >
          <template #icon><Save :size="16" /></template>
          {{ t('common.confirm') }}
        </NButton>
      </div>
    </template>
  </NModal>
</template>
