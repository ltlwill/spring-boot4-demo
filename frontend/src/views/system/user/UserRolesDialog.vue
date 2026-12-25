<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { RefreshCw, Save, Search, X } from 'lucide-vue-next'
import { NButton, NCheckbox, NCheckboxGroup, NInput, NModal, NSpin, NTag } from 'naive-ui'
import { toast } from 'vue-sonner'
import { getUserRolesApi, roleOptionsApi, saveUserRolesApi } from '@/api/role'
import type { SysRole } from '@/api/role'
import type { SysUser } from '@/api/user'
import { usePageAccess } from '@/composables/usePageAccess'
import { canToggleRole, filterRoles, groupRolesForAssignment, isAdminAssignmentLocked, roleSelectionError } from '@/utils/role-management'
import type { RoleGroup, RoleGroupKey } from '@/utils/role-management'
import { roleDisplayName } from '@/utils/role-display'
import { t } from '@/i18n'
import type { MessageKey } from '@/i18n'

const props = defineProps<{ user: SysUser | null }>()
const emit = defineEmits<{ close: []; saved: [] }>()
const { store, ensureAccess, ensureMutationAccess } = usePageAccess('user:list')
const loading = ref(false)
const saving = ref(false)
const ready = ref(false)
const options = ref<SysRole[]>([])
const selected = ref<number[]>([])
const original = ref<number[]>([])
const version = ref<number | null>(null)
const query = ref('')
let requestId = 0

const groups = computed(() => groupRolesForAssignment(filterRoles(options.value, query.value), selected.value))
const showAdminHint = computed(() => isAdminAssignmentLocked(options.value, props.user?.id ?? 0, store.roles))

const GROUP_LABEL: Record<RoleGroupKey, MessageKey> = {
  selected: 'assignment.groupSelected',
  enabled: 'assignment.groupEnabled',
  disabled: 'assignment.groupDisabled',
}
function groupLabel(group: RoleGroup): string {
  return t(GROUP_LABEL[group.key], { count: group.roles.length })
}
function isLocked(role: SysRole): boolean {
  return role.status === 1 && !canToggleRole(role, original.value, props.user?.id ?? 0, store.roles)
}

function close(): void {
  if (!saving.value) emit('close')
}
async function load(): Promise<void> {
  const id = props.user?.id
  if (id === undefined) return
  const current = ++requestId
  loading.value = true
  ready.value = false
  selected.value = []
  original.value = []
  version.value = null
  query.value = ''
  try {
    if (!await ensureAccess('user:assign-role', true, () => current === requestId)) return
    const [roles, assignments] = await Promise.all([roleOptionsApi(), getUserRolesApi(id)])
    if (current !== requestId) return
    options.value = roles
    original.value = [...assignments.roleIds]
    selected.value = [...assignments.roleIds]
    version.value = assignments.version
    ready.value = true
  } catch {
    // The request interceptor reports the error; keep a retry action available.
  } finally {
    if (current === requestId) loading.value = false
  }
}
async function save(): Promise<void> {
  const id = props.user?.id
  if (id === undefined || version.value === null || !ready.value || saving.value) return
  saving.value = true
  try {
    if (!await ensureMutationAccess('user:assign-role')) return
    const error = roleSelectionError(selected.value, original.value, options.value, id, store.roles)
    if (error) {
      toast.error(t(error))
      return
    }
    await saveUserRolesApi(id, { roleIds: [...selected.value], version: version.value })
    toast.success(t('assignment.success'))
    emit('close')
    if (await ensureAccess()) emit('saved')
  } catch {
    // Keep user choices intact after business/version errors.
  } finally {
    saving.value = false
  }
}
watch(() => props.user, (user, _previous, onCleanup) => {
  onCleanup(() => { requestId++ })
  if (user) void load()
})
</script>

<template>
  <NModal
    :show="Boolean(user)"
    preset="card"
    :title="t('assignment.forUser', { name: user?.username ?? '' })"
    :closable="!saving"
    :mask-closable="!saving"
    style="width: 560px; max-width: 92vw"
    @update:show="(value: boolean) => { if (!value) close() }"
  >
    <div class="space-y-1 text-sm leading-relaxed opacity-60">
      <p>{{ t('assignment.hint') }}</p>
      <p>{{ t('assignment.disabledHint') }}</p>
      <p v-if="showAdminHint">{{ t('assignment.adminHint') }}</p>
    </div>

    <div class="relative mt-4 min-h-56 max-h-[min(55vh,32rem)] overflow-y-auto pr-1" :aria-busy="loading">
      <div v-if="loading" class="absolute inset-0 z-20 flex items-center justify-center">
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
          <div class="w-full sm:w-64">
            <NInput
              v-model:value="query"
              size="small"
              clearable
              :placeholder="t('assignment.searchPlaceholder')"
              :aria-label="t('assignment.searchPlaceholder')"
            >
              <template #prefix><Search :size="14" /></template>
            </NInput>
          </div>
          <span class="text-xs tabular-nums opacity-60">{{ t('assignment.selected', { count: selected.length }) }}</span>
        </div>

        <form id="user-roles-form" @submit.prevent="save">
          <NCheckboxGroup v-model:value="selected" :disabled="saving" class="pt-1">
            <div v-for="group in groups" :key="group.key" class="min-w-0">
              <p class="px-1 pb-1 pt-2 text-xs font-medium opacity-60">{{ groupLabel(group) }}</p>
              <div
                v-for="role in group.roles"
                :key="role.id"
                class="flex min-w-0 items-center gap-2 rounded-md px-1 py-1.5 hover:bg-base-200/60"
              >
                <NCheckbox
                  :value="role.id"
                  :disabled="!canToggleRole(role, original, user?.id ?? 0, store.roles)"
                  class="min-w-0 flex-1"
                >
                  <span class="flex min-w-0 items-baseline gap-2" :title="`${roleDisplayName(role)} (${role.roleCode})`">
                    <span class="truncate text-sm font-medium">{{ roleDisplayName(role) }}</span>
                    <code class="truncate text-xs opacity-50">{{ role.roleCode }}</code>
                  </span>
                </NCheckbox>
                <NTag v-if="isLocked(role)" size="small" :bordered="false" type="warning">
                  {{ t('assignment.locked') }}
                </NTag>
                <NTag :type="role.status === 1 ? 'success' : 'default'" size="small" :bordered="false">
                  {{ role.status === 1 ? t('common.enabled') : t('common.disabled') }}
                </NTag>
              </div>
            </div>
            <p v-if="options.length === 0" class="py-12 text-center text-sm opacity-60">
              {{ t('assignment.noOptions') }}
            </p>
            <p v-else-if="groups.length === 0" class="py-12 text-center text-sm opacity-60">
              {{ t('assignment.noMatch') }}
            </p>
          </NCheckboxGroup>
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
          v-permission="'user:assign-role'"
          attr-type="submit"
          form="user-roles-form"
          type="primary"
          :loading="saving"
          :disabled="loading || !ready"
        >
          <template #icon><Save :size="16" /></template>
          {{ t('common.confirm') }}
        </NButton>
      </div>
    </template>
  </NModal>
</template>
