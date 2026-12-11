<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { logoInitial, normalizeLogoUrl } from '@/utils/provider-logo'

const props = withDefaults(defineProps<{
  name?: string | null
  logoUrl?: string | null
  size?: number
}>(), {
  name: '',
  logoUrl: null,
  size: 20,
})

const failed = ref(false)
const src = computed(() => normalizeLogoUrl(props.logoUrl))
const showImage = computed(() => src.value !== null && !failed.value)

watch(src, () => { failed.value = false })
</script>

<template>
  <span
    class="inline-flex shrink-0 items-center justify-center overflow-hidden rounded-md bg-base-200 text-base-content/70 select-none"
    :style="{ width: `${size}px`, height: `${size}px`, fontSize: `${Math.round(size * 0.55)}px` }"
    aria-hidden="true"
  >
    <img
      v-if="showImage"
      :src="src || undefined"
      alt=""
      class="h-full w-full object-contain"
      @error="failed = true"
    />
    <span v-else class="font-semibold leading-none">{{ logoInitial(name) }}</span>
  </span>
</template>
