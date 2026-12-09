<script setup lang="ts">
import { computed } from 'vue'
import { NModal } from 'naive-ui'
import { useUserStore } from '@/stores/user'
import { useDict } from '@/composables/useDict'
import { t } from '@/i18n'

defineProps<{ show: boolean }>()
const emit = defineEmits<{ (event: 'update:show', value: boolean): void }>()

const userStore = useUserStore()
const { options: genderOptions, labelOf } = useDict('common_gender')

const genderLabel = computed(() => {
  if (userStore.gender === null || userStore.gender === undefined) return ''
  if (genderOptions.value.length) return labelOf(userStore.gender)
  return userStore.gender === 1
    ? t('user.genderMale')
    : userStore.gender === 2 ? t('user.genderFemale') : t('user.genderUnknown')
})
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
          <th class="w-28 font-normal text-base-content/60">{{ t('profile.username') }}</th>
          <td>{{ userStore.username || t('common.none') }}</td>
        </tr>
        <tr>
          <th class="font-normal text-base-content/60">{{ t('profile.nickname') }}</th>
          <td>{{ userStore.nickname || t('common.none') }}</td>
        </tr>
        <tr>
          <th class="font-normal text-base-content/60">{{ t('profile.gender') }}</th>
          <td>{{ genderLabel || t('common.none') }}</td>
        </tr>
        <tr>
          <th class="font-normal text-base-content/60">{{ t('profile.phone') }}</th>
          <td>{{ userStore.phone || t('common.none') }}</td>
        </tr>
        <tr>
          <th class="font-normal text-base-content/60">{{ t('profile.email') }}</th>
          <td class="break-all">{{ userStore.email || t('common.none') }}</td>
        </tr>
      </tbody>
    </table>
  </NModal>
</template>
