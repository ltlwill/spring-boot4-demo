<script setup lang="ts">
import { computed } from 'vue'
import { Info } from 'lucide-vue-next'
import { NDrawer, NDrawerContent, NRadioButton, NRadioGroup, NTooltip } from 'naive-ui'
import { useAppStore } from '@/stores/app'
import { i18n, setLocale, t } from '@/i18n'
import type { Locale } from '@/i18n'
import { preferenceDefinitions } from '@/preferences'
import type { PreferenceDefinition, PreferenceValues } from '@/preferences'
import type { SidebarStyle, TabMode, Theme } from '@/theme'

defineProps<{ show: boolean }>()
const emit = defineEmits<{ (event: 'update:show', value: boolean): void }>()

const appStore = useAppStore()

const context = computed(() => ({ isDark: appStore.isDark }))

const bindings: { [K in keyof PreferenceValues]: { value: () => PreferenceValues[K]; apply: (value: PreferenceValues[K]) => void } } = {
  sidebarStyle: {
    value: () => appStore.sidebarStyle,
    apply: (value: SidebarStyle) => appStore.setSidebarStyle(value),
  },
  tabMode: {
    value: () => appStore.tabMode,
    apply: (value: TabMode) => appStore.setTabMode(value),
  },
  locale: {
    value: () => i18n.global.locale.value,
    apply: (value: Locale) => setLocale(value),
  },
  theme: {
    value: () => appStore.theme,
    apply: (value: Theme) => appStore.setTheme(value),
  },
}

function currentValue(definition: PreferenceDefinition): string {
  return bindings[definition.key].value()
}

function isLocked(definition: PreferenceDefinition): boolean {
  return definition.locked?.(context.value) ?? false
}

function apply(definition: PreferenceDefinition, value: string): void {
  if (isLocked(definition)) {
    return
  }
  const binding = bindings[definition.key] as { apply: (value: string) => void }
  binding.apply(value)
}
</script>

<template>
  <NDrawer
    :show="show"
    placement="right"
    :width="360"
    @update:show="(value: boolean) => emit('update:show', value)"
  >
    <NDrawerContent :native-scrollbar="false" closable :title="t('settings.title')">
      <div class="flex flex-col divide-y divide-base-300/70">
        <section
          v-for="definition in preferenceDefinitions"
          :key="definition.key"
          class="py-2.5"
        >
          <div class="flex items-center justify-between gap-3">
            <div class="flex min-w-0 items-center gap-1">
              <h3 class="truncate text-sm font-medium">{{ t(definition.labelKey) }}</h3>
              <NTooltip :style="{ maxWidth: '260px' }" placement="top">
                <template #trigger>
                  <span
                    tabindex="0"
                    class="inline-flex cursor-help text-base-content/40 transition-colors hover:text-base-content/70"
                    :aria-label="t(definition.hintKey)"
                  >
                    <Info :size="14" />
                  </span>
                </template>
                {{ t(definition.hintKey) }}
              </NTooltip>
            </div>
            <NRadioGroup
              :value="currentValue(definition)"
              :disabled="isLocked(definition)"
              @update:value="(value: string | number | boolean) => apply(definition, String(value))"
            >
              <NRadioButton
                v-for="option in definition.options"
                :key="option.value"
                :value="option.value"
                class="cursor-pointer"
              >
                {{ t(option.labelKey) }}
              </NRadioButton>
            </NRadioGroup>
          </div>
          <p
            v-if="isLocked(definition) && definition.lockedHintKey"
            class="mt-2 text-xs leading-5 text-warning"
          >
            {{ t(definition.lockedHintKey) }}
          </p>
        </section>
      </div>
    </NDrawerContent>
  </NDrawer>
</template>
