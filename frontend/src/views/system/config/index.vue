<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { toast } from 'vue-sonner'
import { RefreshCw, Save } from 'lucide-vue-next'
import { NButton, NCard, NInput, NSwitch, NTag } from 'naive-ui'
import { getConfigsApi, updateConfigApi } from '@/api/config'
import type { SysConfig } from '@/api/config'
import { usePageAccess } from '@/composables/usePageAccess'
import { useMenuIcon } from '@/composables/useMenuIcon'
import { t } from '@/i18n'
import {
  SYS_CONFIG_GROUPS,
  SYS_CONFIG_INPUT_ITEMS,
  SYS_CONFIG_PERMISSION_EDIT,
  SYS_CONFIG_PERMISSION_LIST,
  SYS_CONFIG_SWITCH_ITEMS,
  isConfigEnabled,
  normalizeSysConfigInput,
} from '@/utils/sys-config'
import type { SysConfigInputKey, SysConfigSwitchItem } from '@/utils/sys-config'

const { ensureAccess, ensureMutationAccess } = usePageAccess(SYS_CONFIG_PERMISSION_LIST)
const pageIcon = useMenuIcon()
const loading = ref(false)
const loaded = ref(false)
const loadFailed = ref(false)
const savingKey = ref<string | null>(null)
const configs = ref<SysConfig[]>([])
const drafts = reactive<Record<string, string>>({})

const configMap = computed(() => new Map(configs.value.map(item => [item.configKey, item])))
const switches = computed(() => SYS_CONFIG_SWITCH_ITEMS.map(item => {
  const config = configMap.value.get(item.key)
  return {
    ...item,
    enabled: isConfigEnabled(config?.configValue),
    missing: loaded.value && !config,
  }
}))
const groups = computed(() => SYS_CONFIG_GROUPS.map(group => ({
  id: group.id,
  titleKey: group.titleKey,
  descriptionKey: group.descriptionKey,
  switches: switches.value.filter(item => item.group === group.id),
  inputs: SYS_CONFIG_INPUT_ITEMS
    .filter(item => item.group === group.id)
    .map(item => ({
      ...item,
      value: drafts[item.key] ?? '',
      savedValue: configMap.value.get(item.key)?.configValue ?? '',
      missing: loaded.value && !configMap.value.has(item.key),
    })),
})))

function syncDrafts(): void {
  for (const item of SYS_CONFIG_INPUT_ITEMS) {
    drafts[item.key] = configMap.value.get(item.key)?.configValue ?? ''
  }
}

async function loadConfigs(force = true): Promise<void> {
  if (loading.value || savingKey.value !== null) return
  loading.value = true
  loadFailed.value = false
  try {
    if (!await ensureAccess(SYS_CONFIG_PERMISSION_LIST, force)) return
    configs.value = await getConfigsApi()
    loaded.value = true
    syncDrafts()
  } catch {
    loadFailed.value = true
  } finally {
    loading.value = false
  }
}

async function toggle(item: SysConfigSwitchItem & { enabled: boolean; missing: boolean }, next: boolean): Promise<void> {
  if (savingKey.value !== null || loading.value || !loaded.value || item.missing) return
  savingKey.value = item.key
  try {
    if (!await ensureMutationAccess(SYS_CONFIG_PERMISSION_EDIT)) return
    const updated = await updateConfigApi(item.key, next ? 'true' : 'false')
    configs.value = configs.value.map(config =>
      config.configKey === updated.configKey ? updated : config)
    toast.success(t('configPage.saveSuccess'))
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    savingKey.value = null
  }
}

function setDraft(key: SysConfigInputKey, value: string): void {
  drafts[key] = value
}

function inputFeedback(item: {
  key: SysConfigInputKey
  min?: number
  max?: number
  value: string
  savedValue: string
}): string {
  if (item.value === item.savedValue) return ''
  const result = normalizeSysConfigInput(item.key, item.value)
  if (result.ok) return ''
  switch (result.reason) {
    case 'empty':
      return t('configPage.valueRequired')
    case 'number':
      return t('configPage.integerInvalid')
    case 'range':
      return t('configPage.rangeInvalid', { min: item.min ?? '', max: item.max ?? '' })
    case 'extFormat':
      return t('configPage.extsFormat')
    case 'tooLong':
      return t('configPage.extsTooLong')
    default:
      return ''
  }
}

async function saveInput(item: {
  key: SysConfigInputKey
  value: string
  savedValue: string
  missing: boolean
}): Promise<void> {
  if (savingKey.value !== null || loading.value || !loaded.value || item.missing) return
  if (item.value === item.savedValue) return
  const normalized = normalizeSysConfigInput(item.key, item.value)
  if (!normalized.ok) return
  savingKey.value = item.key
  try {
    if (!await ensureMutationAccess(SYS_CONFIG_PERMISSION_EDIT)) return
    const updated = await updateConfigApi(item.key, normalized.value)
    configs.value = configs.value.map(config =>
      config.configKey === updated.configKey ? updated : config)
    drafts[item.key] = updated.configValue
    toast.success(t('configPage.saveSuccess'))
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    savingKey.value = null
  }
}

onMounted(() => {
  void loadConfigs(false)
})
</script>

<template>
  <NCard size="small">
    <div class="flex flex-col gap-5">
      <div class="flex flex-wrap items-start justify-between gap-3">
        <div class="flex min-w-0 flex-col gap-1">
          <h2 class="flex items-center gap-2 text-base font-semibold">
            <component :is="pageIcon" v-if="pageIcon" :size="18" />
            {{ t('configPage.title') }}
          </h2>
          <p class="text-xs leading-5 opacity-60">{{ t('configPage.description') }}</p>
          <p v-if="loadFailed" class="text-xs text-error">{{ t('configPage.loadFailed') }}</p>
        </div>
        <NButton type="primary" size="small" :disabled="loading || savingKey !== null" @click="loadConfigs()">
          <template #icon><RefreshCw :size="16" :class="{ 'animate-spin': loading }" /></template>
          {{ t('common.refresh') }}
        </NButton>
      </div>

      <section v-for="group in groups" :key="group.id" class="flex min-w-0 flex-col gap-2">
        <div class="flex min-w-0 flex-col gap-0.5">
          <h3 class="text-sm font-semibold">{{ t(group.titleKey) }}</h3>
          <p class="text-xs leading-5 opacity-60">{{ t(group.descriptionKey) }}</p>
        </div>
        <div class="flex flex-col divide-y divide-base-300/70 rounded-lg border border-base-300">
          <div
            v-for="item in group.switches"
            :key="item.key"
            class="flex items-center justify-between gap-4 px-4 py-3"
          >
            <div class="min-w-0 flex-1">
              <div class="flex flex-wrap items-center gap-2">
                <span class="font-medium">{{ t(item.titleKey) }}</span>
                <NTag size="small" :bordered="false" :type="item.enabled ? 'success' : 'default'">
                  {{ t(item.enabled ? 'configPage.switchOn' : 'configPage.switchOff') }}
                </NTag>
                <NTag v-if="item.missing" size="small" :bordered="false" type="warning">
                  {{ t('configPage.missing') }}
                </NTag>
              </div>
              <p class="mt-1 text-xs leading-5 opacity-60">{{ t(item.descriptionKey) }}</p>
            </div>
            <NSwitch
              :value="item.enabled"
              :loading="savingKey === item.key"
              :disabled="loading || !loaded || savingKey !== null || item.missing"
              :aria-label="t(item.titleKey)"
              @update:value="(value: boolean) => toggle(item, value)"
            />
          </div>

          <div
            v-for="item in group.inputs"
            :key="item.key"
            class="flex flex-col gap-3 px-4 py-3 sm:flex-row sm:items-start sm:justify-between"
          >
            <div class="min-w-0 flex-1">
              <div class="flex flex-wrap items-center gap-2">
                <span class="font-medium">{{ t(item.titleKey) }}</span>
                <NTag v-if="item.missing" size="small" :bordered="false" type="warning">
                  {{ t('configPage.missing') }}
                </NTag>
              </div>
              <p class="mt-1 break-words text-xs leading-5 opacity-60">{{ t(item.descriptionKey) }}</p>
            </div>
            <div class="flex w-full shrink-0 flex-col gap-0.5 sm:w-80">
              <div class="flex items-start gap-2">
                <NInput
                  class="min-w-0 flex-1"
                  :value="drafts[item.key]"
                  :type="item.kind === 'string' ? 'textarea' : 'text'"
                  :autosize="item.kind === 'string' ? { minRows: 2, maxRows: 2 } : undefined"
                  :resize="item.kind === 'string' ? 'none' : undefined"
                  :placeholder="item.placeholderKey ? t(item.placeholderKey) : ''"
                  :disabled="loading || savingKey !== null || !loaded || item.missing"
                  :aria-label="t(item.titleKey)"
                  @update:value="(value: string) => setDraft(item.key, value)"
                />
                <NButton
                  type="primary"
                  :disabled="loading || savingKey !== null || !loaded || item.missing || item.value === item.savedValue || inputFeedback(item) !== ''"
                  @click="saveInput(item)"
                >
                  <template #icon>
                    <RefreshCw v-if="savingKey === item.key" :size="16" class="animate-spin" />
                    <Save v-else :size="16" />
                  </template>
                  {{ t('configPage.save') }}
                </NButton>
              </div>
              <p class="min-h-5 break-words text-xs leading-5 text-error">{{ inputFeedback(item) }}</p>
            </div>
          </div>
        </div>
      </section>
    </div>
  </NCard>
</template>
