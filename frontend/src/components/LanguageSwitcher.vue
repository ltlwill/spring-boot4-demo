<script setup lang="ts">
import { ref } from 'vue'
import { Check, Languages } from 'lucide-vue-next'
import { i18n, setLocale, t } from '@/i18n'
import type { Locale } from '@/i18n'

const dropdown = ref<HTMLDetailsElement>()
const locale = i18n.global.locale
const options: { value: Locale; label: string }[] = [
  { value: 'zh-CN', label: '中文' },
  { value: 'en-US', label: 'English' },
]

function close(): void {
  if (dropdown.value) {
    dropdown.value.open = false
    dropdown.value.querySelector('summary')?.focus()
  }
}

function selectLanguage(value: Locale): void {
  setLocale(value)
  close()
}
</script>

<template>
  <details ref="dropdown" class="dropdown dropdown-end" @keydown.esc.prevent="close">
    <summary
      role="button"
      class="btn btn-square btn-ghost btn-sm list-none [&::-webkit-details-marker]:hidden"
      :aria-label="t('common.language')"
      :title="t('common.language')"
    >
      <Languages class="size-5" />
    </summary>
    <ul class="menu dropdown-content z-30 mt-2 w-36 rounded-box border border-base-300 bg-base-100 p-2 shadow-lg">
      <li v-for="option in options" :key="option.value">
        <button
          type="button"
          class="flex items-center justify-between gap-3"
          :aria-pressed="locale === option.value"
          @click="selectLanguage(option.value)"
        >
          <span :lang="option.value">{{ option.label }}</span>
          <Check class="size-4 shrink-0" :class="{ invisible: locale !== option.value }" />
        </button>
      </li>
    </ul>
  </details>
</template>
