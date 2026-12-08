<script setup lang="ts">
import { computed } from 'vue'
import { NSelect } from 'naive-ui'
import type { SelectOption } from 'naive-ui'
import { useDict } from '@/composables/useDict'
import { t } from '@/i18n'

const props = withDefaults(defineProps<{
  code: string
  modelValue?: string | number | null
  allOption?: boolean
  allLabel?: string
  placeholder?: string
  clearable?: boolean
  filterable?: boolean
  disabled?: boolean
  size?: 'small' | 'medium' | 'large'
}>(), {
  modelValue: null,
  allOption: false,
  clearable: true,
  filterable: true,
  disabled: false,
  size: 'small',
})

const emit = defineEmits<{ 'update:modelValue': [value: string | number | null] }>()
const { options: dictOptions } = useDict(() => props.code)

const options = computed<SelectOption[]>(() => {
  const items: SelectOption[] = dictOptions.value.map(option => ({ label: option.label, value: option.value }))
  return props.allOption ? [{ label: props.allLabel ?? t('dict.all'), value: '' }, ...items] : items
})

function handleUpdate(value: string | number | null): void {
  emit('update:modelValue', value)
}
</script>

<template>
  <NSelect
    :value="modelValue"
    :options="options"
    :placeholder="placeholder ?? t('dict.selectPlaceholder')"
    :clearable="clearable"
    :filterable="filterable"
    :disabled="disabled"
    :size="size"
    @update:value="handleUpdate"
  />
</template>
