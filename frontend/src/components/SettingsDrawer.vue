<script setup lang="ts">
import { computed } from 'vue'
import { Info, RotateCcw } from 'lucide-vue-next'
import { NButton, NColorPicker, NDrawer, NDrawerContent, NRadioButton, NRadioGroup, NTooltip } from 'naive-ui'
import { toast } from 'vue-sonner'
import { useAppStore } from '@/stores/app'
import { i18n, resetLocale, setLocale, t } from '@/i18n'
import type { Locale } from '@/i18n'
import { preferenceDefinitions } from '@/preferences'
import type { PreferenceDefinition, PreferenceValues } from '@/preferences'
import type { HeaderStyle, InputBorder, MenuExpandMode, SidebarStyle, TabMode, Theme } from '@/theme'

defineProps<{ show: boolean }>()
const emit = defineEmits<{ (event: 'update:show', value: boolean): void }>()

const appStore = useAppStore()

const context = computed(() => ({ isDark: appStore.isDark }))

const bindings: { [K in keyof PreferenceValues]: { value: () => PreferenceValues[K]; apply: (value: PreferenceValues[K]) => void } } = {
  locale: {
    value: () => i18n.global.locale.value,
    apply: (value: Locale) => setLocale(value),
  },
  theme: {
    value: () => appStore.theme,
    apply: (value: Theme) => appStore.setTheme(value),
  },
  accentColor: {
    value: () => appStore.accentColor,
    apply: (value: string) => appStore.setAccentColor(value),
  },
  headerStyle: {
    value: () => appStore.headerStyle,
    apply: (value: HeaderStyle) => appStore.setHeaderStyle(value),
  },
  sidebarStyle: {
    value: () => appStore.sidebarStyle,
    apply: (value: SidebarStyle) => appStore.setSidebarStyle(value),
  },
  inputBorder: {
    value: () => appStore.inputBorder,
    apply: (value: InputBorder) => appStore.setInputBorder(value),
  },
  tabMode: {
    value: () => appStore.tabMode,
    apply: (value: TabMode) => appStore.setTabMode(value),
  },
  menuExpandMode: {
    value: () => appStore.menuExpandMode,
    apply: (value: MenuExpandMode) => appStore.setMenuExpandMode(value),
  },
}

function currentValue(definition: PreferenceDefinition): string {
  return bindings[definition.key].value()
}

function isLocked(definition: PreferenceDefinition): boolean {
  return definition.locked?.(context.value) ?? false
}

function apply(definition: PreferenceDefinition, value: string): void {
  if (!value || isLocked(definition)) {
    return
  }
  const binding = bindings[definition.key] as { apply: (value: string) => void }
  binding.apply(value)
}

function isActiveSwatch(definition: PreferenceDefinition, swatch: string): boolean {
  return definition.type === 'color' && currentValue(definition).toLowerCase() === swatch.toLowerCase()
}

function resetPreferences(): void {
  resetLocale()
  appStore.resetPreferences()
  toast.success(t('settings.resetDone'))
}
</script>

<template>
  <NDrawer
    :show="show"
    placement="right"
    :width="400"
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
            <div v-if="definition.type === 'color'" class="flex shrink-0 items-center gap-1.5">
              <button
                v-for="swatch in definition.swatches"
                :key="swatch"
                type="button"
                class="size-6 rounded-full border border-base-300 transition-transform hover:scale-110"
                :class="isActiveSwatch(definition, swatch) ? 'ring-2 ring-offset-2 ring-offset-base-100' : ''"
                :style="{ backgroundColor: swatch, '--tw-ring-color': swatch }"
                :aria-label="swatch"
                :title="swatch"
                @click="apply(definition, swatch)"
              />
              <NColorPicker
                :value="currentValue(definition)"
                :modes="['hex']"
                :show-alpha="false"
                size="small"
                class="w-8"
                :title="t('settings.accentColorCustom')"
                @update:value="(value: string) => apply(definition, value)"
              />
            </div>
            <NRadioGroup
              v-else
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

        <section class="pt-3">
          <NButton block size="small" @click="resetPreferences">
            <template #icon><RotateCcw :size="15" /></template>
            {{ t('settings.reset') }}
          </NButton>
          <p class="mt-2 text-xs leading-5 opacity-60">{{ t('settings.resetHint') }}</p>
        </section>
      </div>
    </NDrawerContent>
  </NDrawer>
</template>
