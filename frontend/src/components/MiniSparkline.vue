<script setup lang="ts">
import { computed } from 'vue'

const props = defineProps<{ points: number[] }>()

const line = computed(() => {
  const max = Math.max(...props.points)
  const min = Math.min(...props.points)
  const span = max - min || 1
  return props.points
    .map((point, index) => {
      const x = (index / (props.points.length - 1)) * 100
      const y = 33 - ((point - min) / span) * 30
      return `${x},${y}`
    })
    .join(' ')
})

const area = computed(() => `0,36 ${line.value} 100,36`)
</script>

<template>
  <svg viewBox="0 0 100 36" preserveAspectRatio="none" aria-hidden="true">
    <polygon :points="area" fill="currentColor" opacity="0.14" />
    <polyline
      :points="line"
      fill="none"
      stroke="currentColor"
      stroke-width="2"
      stroke-linecap="round"
      stroke-linejoin="round"
      vector-effect="non-scaling-stroke"
    />
  </svg>
</template>
