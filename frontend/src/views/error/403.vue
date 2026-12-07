<script setup lang="ts">
import { useRouter } from 'vue-router'
import { ShieldAlert } from 'lucide-vue-next'
import { t } from '@/i18n'

const router = useRouter()

function goHome(): void {
  void router.replace('/dashboard')
}
</script>

<template>
  <div class="flex min-h-screen flex-col items-center justify-center gap-4 bg-base-200 px-6 text-center">
    <div class="flex size-16 items-center justify-center rounded-2xl bg-warning/15 text-warning">
      <ShieldAlert class="size-8" />
    </div>
    <p class="text-6xl font-black text-base-content">403</p>
    <p class="text-base-content/60">{{ t('error.forbidden') }}</p>
    <button class="btn btn-primary" @click="goHome">{{ t('common.backHome') }}</button>
  </div>
</template>
