<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { init } from '@/utils/echarts'
import type { ECharts, EChartsCoreOption } from '@/utils/echarts'

const props = withDefaults(defineProps<{
  option: EChartsCoreOption
  height?: number
  ariaLabel?: string
}>(), {
  height: 300,
  ariaLabel: undefined,
})

const container = ref<HTMLDivElement | null>(null)
let chart: ECharts | null = null
let observer: ResizeObserver | null = null

onMounted(() => {
  if (!container.value) return
  chart = init(container.value, undefined, { renderer: 'canvas' })
  chart.setOption(props.option)
  observer = new ResizeObserver(() => chart?.resize())
  observer.observe(container.value)
})

watch(
  () => props.option,
  (option) => chart?.setOption(option, true),
  { deep: true },
)

onBeforeUnmount(() => {
  observer?.disconnect()
  chart?.dispose()
  chart = null
})
</script>

<template>
  <div
    ref="container"
    role="img"
    :aria-label="ariaLabel"
    :style="{ height: `${height}px`, width: '100%' }"
  />
</template>
