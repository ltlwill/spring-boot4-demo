<script setup lang="ts">
import { ref, watch } from 'vue'
import { RefreshCw, Save, X } from 'lucide-vue-next'
import { NButton, NCheckbox, NCheckboxGroup, NModal, NSpin, NTag } from 'naive-ui'
import { toast } from 'vue-sonner'
import { getUserRolesApi, roleOptionsApi, saveUserRolesApi } from '@/api/role'
import type { SysRole } from '@/api/role'
import type { SysUser } from '@/api/user'
import { usePageAccess } from '@/composables/usePageAccess'
import { canToggleRole, roleSelectionError } from '@/utils/role-management'
import { t } from '@/i18n'

const props = defineProps<{ user: SysUser | null }>()
const emit = defineEmits<{ close: []; saved: [] }>()
const { store, ensureAccess } = usePageAccess('user:list')
const loading = ref(false)
const saving = ref(false)
const ready = ref(false)
const options = ref<SysRole[]>([])
const selected = ref<number[]>([])
const original = ref<number[]>([])
const version = ref<number | null>(null)
let requestId = 0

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
    if (!await ensureAccess('user:assign-role')) return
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
    <form id="user-roles-form" @submit.prevent="save">
      <div class="space-y-1 text-sm leading-relaxed opacity-60">
        <p>{{ t('assignment.hint') }}</p>
        <p>{{ t('assignment.disabledHint') }}</p>
        <p>{{ t('assignment.adminHint') }}</p>
      </div>

      <div class="mt-4 min-h-48">
        <div v-if="!ready && !loading" class="flex min-h-48 flex-col items-center justify-center gap-3">
          <p class="text-sm opacity-60">{{ t('role.loadFailed') }}</p>
          <NButton type="primary" size="small" @click="load">
            <template #icon><RefreshCw :size="16" /></template>
            {{ t('common.refresh') }}
          </NButton>
        </div>
        <NSpin v-else :show="loading">
          <NCheckboxGroup v-model:value="selected" :disabled="saving" class="flex flex-col gap-2">
            <div
              v-for="role in options"
              :key="role.id"
              class="flex items-start gap-3 rounded-lg border border-base-300 p-3"
            >
              <NCheckbox
                :value="role.id"
                :disabled="!canToggleRole(role, original, user?.id ?? 0, store.roles)"
                class="min-w-0 flex-1"
              >
                <span class="min-w-0">
                  <span class="block break-words text-sm font-medium">{{ role.roleName }}</span>
                  <code class="block break-all text-xs opacity-60">{{ role.roleCode }}</code>
                </span>
              </NCheckbox>
              <NTag :type="role.status === 1 ? 'success' : 'default'" size="small" :bordered="false">
                {{ role.status === 1 ? t('common.enabled') : t('common.disabled') }}
              </NTag>
            </div>
            <p v-if="options.length === 0" class="py-12 text-center text-sm opacity-60">
              {{ t('assignment.noOptions') }}
            </p>
          </NCheckboxGroup>
        </NSpin>
      </div>

      <p class="mt-4 text-sm opacity-60">{{ t('assignment.selected', { count: selected.length }) }}</p>
      <p class="mt-2 text-xs leading-relaxed opacity-60">{{ t('role.versionHint') }}</p>
    </form>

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
