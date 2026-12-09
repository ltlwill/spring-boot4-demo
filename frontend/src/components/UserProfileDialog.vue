<script setup lang="ts">
import { NModal } from 'naive-ui'
import { useUserStore } from '@/stores/user'
import { t } from '@/i18n'

defineProps<{ show: boolean }>()
const emit = defineEmits<{ (event: 'update:show', value: boolean): void }>()

const userStore = useUserStore()
</script>

<template>
  <NModal
    :show="show"
    preset="card"
    :title="t('profile.title')"
    style="width: 520px; max-width: 92vw"
    @update:show="(value: boolean) => emit('update:show', value)"
  >
    <table class="table table-sm">
      <tbody>
        <tr>
          <th class="w-28 font-normal text-base-content/60">{{ t('profile.loginId') }}</th>
          <td>{{ userStore.loginId ?? t('common.none') }}</td>
        </tr>
        <tr>
          <th class="font-normal text-base-content/60">{{ t('profile.username') }}</th>
          <td>{{ userStore.username || t('common.none') }}</td>
        </tr>
        <tr>
          <th class="font-normal text-base-content/60">{{ t('profile.nickname') }}</th>
          <td>{{ userStore.nickname || t('common.none') }}</td>
        </tr>
        <tr>
          <th class="font-normal text-base-content/60">{{ t('profile.roles') }}</th>
          <td>
            <div class="flex flex-wrap gap-1.5">
              <span v-for="role in userStore.roles" :key="role" class="badge badge-neutral">
                {{ role }}
              </span>
              <span v-if="userStore.roles.length === 0" class="text-base-content/40">
                {{ t('common.none') }}
              </span>
            </div>
          </td>
        </tr>
        <tr>
          <th class="font-normal text-base-content/60">{{ t('profile.permissions') }}</th>
          <td>
            <div class="flex max-h-40 flex-wrap gap-1.5 overflow-y-auto">
              <span
                v-for="permission in userStore.permissions"
                :key="permission"
                class="badge badge-success badge-outline"
              >
                {{ permission }}
              </span>
              <span v-if="userStore.permissions.length === 0" class="text-base-content/40">
                {{ t('common.none') }}
              </span>
            </div>
          </td>
        </tr>
      </tbody>
    </table>
  </NModal>
</template>
