<script setup lang="ts">
import { computed, h } from 'vue'
import { Check, Languages } from 'lucide-vue-next'
import { NDropdown } from 'naive-ui'
import type { DropdownOption } from 'naive-ui'
import { i18n, setLocale, t } from '@/i18n'
import type { Locale } from '@/i18n'

const props = withDefaults(defineProps<{ tone?: 'default' | 'neutral' | 'primary' }>(), { tone: 'default' })
const locale = i18n.global.locale
const buttonClass = computed(() => {
  if (props.tone === 'neutral') return 'text-neutral-content hover:bg-white/10'
  if (props.tone === 'primary') return 'text-primary-content hover:bg-white/10'
  return ''
})
const options = computed<DropdownOption[]>(() => [
  { key: 'zh-CN', label: '中文', icon: locale.value === 'zh-CN' ? () => h(Check, { size: 16 }) : undefined },
  { key: 'en-US', label: 'English', icon: locale.value === 'en-US' ? () => h(Check, { size: 16 }) : undefined },
])

function onSelect(key: string): void {
  if (key === 'zh-CN' || key === 'en-US') {
    setLocale(key as Locale)
  }
}
</script>

<template>
  <NDropdown trigger="click" placement="bottom-end" :options="options" @select="onSelect">
    <button
      type="button"
      class="btn btn-square btn-ghost btn-sm"
      :class="buttonClass"
      :aria-label="t('common.language')"
      :title="t('common.language')"
    >
      <Languages class="size-5" />
    </button>
  </NDropdown>
</template>
