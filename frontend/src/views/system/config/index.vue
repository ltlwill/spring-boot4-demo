<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { toast } from 'vue-sonner'
import { RefreshCw } from 'lucide-vue-next'
import { NButton, NCard, NSwitch, NTag } from 'naive-ui'
import { getConfigsApi, updateConfigApi } from '@/api/config'
import type { SysConfig } from '@/api/config'
import { usePageAccess } from '@/composables/usePageAccess'
import { useMenuIcon } from '@/composables/useMenuIcon'
import { t } from '@/i18n'
import {
  SYS_CONFIG_GROUP_AUDIT,
  SYS_CONFIG_PERMISSION_EDIT,
  SYS_CONFIG_PERMISSION_LIST,
  SYS_CONFIG_SWITCH_ITEMS,
  isConfigEnabled,
} from '@/utils/sys-config'
import type { SysConfigSwitchItem } from '@/utils/sys-config'

const { ensureAccess } = usePageAccess(SYS_CONFIG_PERMISSION_LIST)
const pageIcon = useMenuIcon()
const loading = ref(false)
const loaded = ref(false)
const loadFailed = ref(false)
const savingKey = ref<string | null>(null)
const configs = ref<SysConfig[]>([])

const configMap = computed(() => new Map(configs.value.map(item => [item.configKey, item])))
const switches = computed(() => SYS_CONFIG_SWITCH_ITEMS.map(item => {
  const config = configMap.value.get(item.key)
  return {
    ...item,
    enabled: isConfigEnabled(config?.configValue),
    missing: loaded.value && !config,
  }
}))

async function loadConfigs(force = true): Promise<void> {
  if (loading.value) return
  loading.value = true
  loadFailed.value = false
  try {
    if (!await ensureAccess(SYS_CONFIG_PERMISSION_LIST, force)) return
    configs.value = await getConfigsApi(SYS_CONFIG_GROUP_AUDIT)
    loaded.value = true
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
    if (!await ensureAccess(SYS_CONFIG_PERMISSION_EDIT)) return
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

onMounted(() => {
  void loadConfigs(false)
})
</script>

<template>
  <NCard size="small">
    <div class="flex flex-col gap-4">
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

      <div class="flex flex-col divide-y divide-base-300/70 rounded-lg border border-base-300">
        <div
          v-for="item in switches"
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
      </div>
    </div>
  </NCard>
</template>
