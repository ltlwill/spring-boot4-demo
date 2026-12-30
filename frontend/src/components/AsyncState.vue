<script setup lang="ts">
import { computed } from 'vue'
import { AlertCircle, Inbox, RefreshCw } from 'lucide-vue-next'
import { NButton } from 'naive-ui'
import { t } from '@/i18n'

const props = withDefaults(defineProps<{
  loading?: boolean
  error?: string | null
  empty?: boolean
  skeleton?: 'list' | 'table' | 'block'
  skeletonRows?: number
  minHeight?: string
  loadingLabel?: string
  emptyTitle?: string
  emptyDescription?: string
}>(), {
  loading: false,
  error: null,
  empty: false,
  skeleton: 'block',
  skeletonRows: 4,
  minHeight: undefined,
  loadingLabel: undefined,
  emptyTitle: undefined,
  emptyDescription: undefined,
})

const emit = defineEmits<{ retry: [] }>()

const rows = computed(() => Array.from({ length: Math.max(1, props.skeletonRows) }, (_, index) => index))
</script>

<template>
  <div
    class="relative"
    :style="minHeight ? { minHeight } : undefined"
    :aria-busy="loading ? 'true' : undefined"
  >
    <div v-if="loading" role="status" aria-live="polite">
      <span class="sr-only">{{ loadingLabel || t('common.loading') }}</span>
      <slot name="skeleton">
        <div v-if="skeleton === 'table'" class="space-y-2" aria-hidden="true">
          <div class="skeleton h-8 w-full rounded-lg" />
          <div v-for="row in rows" :key="row" class="skeleton h-10 w-full rounded-lg" />
        </div>
        <div v-else-if="skeleton === 'list'" class="space-y-2" aria-hidden="true">
          <div v-for="row in rows" :key="row" class="flex items-center gap-2 rounded-lg px-3 py-2">
            <div class="skeleton size-4 shrink-0 rounded" />
            <div class="skeleton h-4 min-w-0 flex-1 rounded" />
          </div>
        </div>
        <div v-else class="space-y-3" aria-hidden="true">
          <div class="skeleton h-4 w-1/3 rounded" />
          <div class="skeleton h-4 w-full rounded" />
          <div class="skeleton h-4 w-4/5 rounded" />
          <div class="skeleton h-4 w-2/3 rounded" />
        </div>
      </slot>
    </div>

    <div
      v-else-if="error"
      role="alert"
      class="flex flex-col items-center justify-center gap-2 rounded-xl border border-error/20 bg-error/5 px-4 py-8 text-center"
    >
      <span class="flex size-10 items-center justify-center rounded-full bg-error/10 text-error">
        <AlertCircle class="size-5" aria-hidden="true" />
      </span>
      <p class="text-sm font-medium text-base-content">{{ error }}</p>
      <NButton size="small" secondary type="primary" @click="emit('retry')">
        <template #icon>
          <RefreshCw class="size-3.5" aria-hidden="true" />
        </template>
        {{ t('common.retry') }}
      </NButton>
    </div>

    <div
      v-else-if="empty"
      class="flex flex-col items-center justify-center gap-1.5 px-4 py-8 text-center"
    >
      <slot name="empty">
        <span class="flex size-10 items-center justify-center rounded-full bg-base-content/5 text-base-content/40">
          <Inbox class="size-5" aria-hidden="true" />
        </span>
        <p class="text-sm font-medium text-base-content/70">{{ emptyTitle || t('common.noData') }}</p>
        <p v-if="emptyDescription" class="max-w-xs text-xs leading-5 text-base-content/50">
          {{ emptyDescription }}
        </p>
      </slot>
    </div>

    <slot v-else />
  </div>
</template>
