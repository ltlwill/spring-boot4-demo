<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ExternalLink, RefreshCw } from 'lucide-vue-next'
import { NButton } from 'naive-ui'
import { t } from '@/i18n'

const route = useRoute()
const url = computed(() => String(route.meta.iframeUrl ?? ''))
const loading = ref(true)
const frameKey = ref(0)

watch(url, () => {
  loading.value = true
  frameKey.value = 0
})

function reload(): void {
  loading.value = true
  frameKey.value += 1
}
</script>

<template>
  <div class="flex h-full min-h-0 flex-col gap-2">
    <div class="flex shrink-0 items-center gap-2">
      <span class="min-w-0 flex-1 truncate text-xs opacity-60" :title="url">{{ url }}</span>
      <NButton size="small" secondary :disabled="!url" @click="reload">
        <template #icon><RefreshCw :size="14" /></template>
        {{ t('common.refresh') }}
      </NButton>
      <NButton size="small" secondary tag="a" :href="url || undefined" target="_blank" rel="noopener" :disabled="!url">
        <template #icon><ExternalLink :size="14" /></template>
        {{ t('external.openNewWindow') }}
      </NButton>
    </div>

    <div v-if="!url" class="flex min-h-0 flex-1 items-center justify-center rounded-lg border border-dashed border-base-300 text-sm opacity-60">
      {{ t('external.invalid') }}
    </div>
    <div v-else class="relative min-h-0 flex-1">
      <div
        v-if="loading"
        class="absolute inset-0 z-10 flex flex-col items-center justify-center gap-2 rounded-lg bg-base-100/80 text-sm opacity-70"
      >
        <RefreshCw :size="18" class="animate-spin" />
        {{ t('external.loading') }}
      </div>
      <iframe
        :key="frameKey"
        :src="url"
        :title="url"
        class="h-full w-full rounded-lg border border-base-300 bg-base-100"
        referrerpolicy="no-referrer"
        @load="loading = false"
      />
    </div>
  </div>
</template>
