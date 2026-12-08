<script setup lang="ts">
import { computed } from 'vue'
import { NTag } from 'naive-ui'
import { useDict } from '@/composables/useDict'

const props = withDefaults(defineProps<{
  code: string
  value?: string | number | null
  size?: 'small' | 'medium' | 'large'
}>(), {
  value: null,
  size: 'small',
})

const { labelOf, tagTypeOf } = useDict(() => props.code)
const label = computed(() => labelOf(props.value))
const type = computed(() => tagTypeOf(props.value))
</script>

<template>
  <NTag :type="type" :size="size" :bordered="false">{{ label }}</NTag>
</template>
