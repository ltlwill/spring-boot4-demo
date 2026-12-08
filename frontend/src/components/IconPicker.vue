<script setup lang="ts">
import { computed, nextTick, ref } from 'vue'
import { NButton, NInput, NPopover } from 'naive-ui'
import { Check, ChevronDown, CircleSlash, Search } from 'lucide-vue-next'
import { groupMenuIcons, menuIconMap } from '@/utils/menu-icons'
import type { MenuIconGroupKey } from '@/utils/menu-icons'
import { t } from '@/i18n'
import type { MessageKey } from '@/i18n'

const props = defineProps<{
  value: string
  disabled?: boolean
}>()
const emit = defineEmits<{ 'update:value': [value: string] }>()

const show = ref(false)
const term = ref('')
const searchRef = ref<InstanceType<typeof NInput> | null>(null)
const current = computed(() => (props.value ? menuIconMap[props.value] : undefined))
const sections = computed(() => groupMenuIcons(term.value))

const groupLabelKeys: Record<MenuIconGroupKey, MessageKey> = {
  nav: 'menuPage.iconGroupNav',
  people: 'menuPage.iconGroupPeople',
  system: 'menuPage.iconGroupSystem',
  files: 'menuPage.iconGroupFiles',
  data: 'menuPage.iconGroupData',
  comm: 'menuPage.iconGroupComm',
  time: 'menuPage.iconGroupTime',
  actions: 'menuPage.iconGroupActions',
  business: 'menuPage.iconGroupBusiness',
}

function groupLabel(group: MenuIconGroupKey): string {
  return t(groupLabelKeys[group])
}

async function open(): Promise<void> {
  if (props.disabled) return
  term.value = ''
  show.value = true
  await nextTick()
  searchRef.value?.focus()
}

function close(): void {
  show.value = false
}

function select(name: string): void {
  emit('update:value', name)
  close()
}
</script>

<template>
  <NPopover
    trigger="manual"
    placement="bottom-start"
    :show="show"
    :disabled="disabled"
    @update:show="(value: boolean) => { if (!value) close() }"
  >
    <template #trigger>
      <NButton class="w-full" style="width: 100%" :disabled="disabled" @click="show ? close() : open()">
        <span class="flex w-full min-w-0 items-center gap-2">
          <component :is="current" v-if="current" :size="16" />
          <CircleSlash v-else :size="16" class="opacity-60" />
          <span class="truncate">{{ value || t('menuPage.iconPlaceholder') }}</span>
          <ChevronDown :size="14" class="ml-auto opacity-60" />
        </span>
      </NButton>
    </template>

    <div class="w-80">
      <NInput
        ref="searchRef"
        v-model:value="term"
        size="small"
        clearable
        :placeholder="t('menuPage.iconSearch')"
      >
        <template #prefix><Search :size="14" /></template>
      </NInput>

      <div class="mt-2 max-h-72 overflow-y-auto">
        <div v-if="!sections.length" class="py-8 text-center text-xs opacity-60">
          {{ t('menuPage.iconNoMatch') }}
        </div>
        <template v-else>
          <section v-for="section in sections" :key="section.group" class="pb-1.5">
            <div class="sticky top-0 z-10 bg-[var(--n-color)] px-1 py-1.5 text-xs font-medium">
              <span class="opacity-60">{{ groupLabel(section.group) }}</span>
            </div>
            <div class="grid grid-cols-8 gap-1">
              <button
                v-for="item in section.icons"
                :key="item.name"
                type="button"
                :title="item.name"
                :aria-label="item.name"
                class="flex h-9 cursor-pointer items-center justify-center rounded-md transition-colors hover:bg-base-200"
                :class="item.name === value ? 'bg-primary/15 text-primary ring-1 ring-primary' : ''"
                @click="select(item.name)"
              >
                <component :is="item.component" :size="16" />
              </button>
            </div>
          </section>
        </template>
      </div>

      <div class="mt-2 flex items-center justify-between gap-2 border-t border-base-200 pt-2">
        <span class="flex min-w-0 items-center gap-1 text-xs opacity-60">
          <Check v-if="value" :size="12" />
          <span class="truncate">{{ value || '—' }}</span>
        </span>
        <NButton size="tiny" quaternary :disabled="!value" @click="select('')">
          {{ t('menuPage.iconClear') }}
        </NButton>
      </div>
    </div>
  </NPopover>
</template>
