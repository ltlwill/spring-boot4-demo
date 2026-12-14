<script setup lang="ts">
import { computed } from 'vue'
import { t } from '@/i18n'
import { passwordStrength } from '@/utils/role-management'
import type { PasswordStrength } from '@/utils/role-management'

const props = defineProps<{ password: string }>()

const levelMeta: Record<PasswordStrength, { level: number; bar: string; text: string; key: 'user.passwordStrengthWeak' | 'user.passwordStrengthMedium' | 'user.passwordStrengthStrong' }> = {
  weak: { level: 1, bar: 'bg-error', text: 'text-error', key: 'user.passwordStrengthWeak' },
  medium: { level: 2, bar: 'bg-warning', text: 'text-warning', key: 'user.passwordStrengthMedium' },
  strong: { level: 3, bar: 'bg-success', text: 'text-success', key: 'user.passwordStrengthStrong' },
}

const meta = computed(() => {
  const strength = passwordStrength(props.password)
  return strength ? levelMeta[strength] : undefined
})
</script>

<template>
  <div v-if="meta" class="mt-1.5 flex items-center gap-2">
    <div class="flex flex-1 gap-1">
      <span
        v-for="step in 3"
        :key="step"
        class="h-1 flex-1 rounded-full transition-colors"
        :class="step <= meta.level ? meta.bar : 'bg-base-300'"
      ></span>
    </div>
    <span class="text-xs font-medium" :class="meta.text">{{ t(meta.key) }}</span>
  </div>
</template>
