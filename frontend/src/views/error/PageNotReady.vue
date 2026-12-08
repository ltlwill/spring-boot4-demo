<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { Construction } from 'lucide-vue-next'
import { resolveTitle, t } from '@/i18n'

const route = useRoute()

const title = computed(() => {
  return resolveTitle(route.meta.titleKey, route.meta.title, route.meta.titleEn)
})
</script>

<template>
  <div class="flex min-h-[60vh] flex-col items-center justify-center gap-3 px-6 text-center">
    <div class="flex size-14 items-center justify-center rounded-2xl bg-warning/15 text-warning">
      <Construction class="size-7" />
    </div>
    <p v-if="title" class="text-lg font-semibold">{{ title }}</p>
    <p class="text-sm text-base-content/60">{{ t('error.pageNotReady') }}</p>
  </div>
</template>
