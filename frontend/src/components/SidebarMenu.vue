<script setup lang="ts">
import { computed, h, ref, watch } from 'vue'
import type { Component } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Folder } from 'lucide-vue-next'
import { NMenu } from 'naive-ui'
import type { MenuOption } from 'naive-ui'
import { buildSidebarOptions, resolveExpandedKeys } from '@/utils/sidebar-menu'
import type { SidebarNode, SidebarOption } from '@/utils/sidebar-menu'
import { sidebarMenuOverrides, sidebarMenuStyleVars } from '@/theme/sidebar'
import type { SidebarVariant } from '@/theme/sidebar'
import { DEFAULT_ACCENT } from '@/theme'
import { useAppStore } from '@/stores/app'

const props = withDefaults(defineProps<{
  nodes: SidebarNode[]
  collapsed?: boolean
  variant?: SidebarVariant
  accent?: string
}>(), { collapsed: false, variant: 'light', accent: DEFAULT_ACCENT })

const route = useRoute()
const router = useRouter()
const appStore = useAppStore()

const options = computed(() => buildSidebarOptions(props.nodes) as unknown as MenuOption[])
const selectedKey = computed(() => route.path)
const overrides = computed(() => sidebarMenuOverrides(props.variant, props.accent))
const menuStyle = computed(() => sidebarMenuStyleVars(props.variant, props.accent))

const expandedKeys = ref<string[]>(
  resolveExpandedKeys(appStore.menuExpandMode, props.nodes, [], route.path),
)

function syncExpanded(): void {
  const nextKeys = resolveExpandedKeys(appStore.menuExpandMode, props.nodes, expandedKeys.value, route.path)
  if (nextKeys.join('\u0000') !== expandedKeys.value.join('\u0000')) expandedKeys.value = nextKeys
}

watch(() => route.path, syncExpanded)
watch(() => props.nodes, syncExpanded)
watch(() => appStore.menuExpandMode, syncExpanded)

function onSelect(key: string): void {
  if (key !== route.path) void router.push(key)
}

function renderIcon(option: MenuOption) {
  const icon = (option as SidebarOption).nodeIcon ?? Folder
  return h(icon as Component, { class: 'size-5 shrink-0' })
}
</script>

<template>
  <div class="sidebar-menu p-2" :style="menuStyle">
    <NMenu
      v-model:expanded-keys="expandedKeys"
      :options="options"
      :value="selectedKey"
      :collapsed="collapsed"
      :collapsed-width="48"
      :icon-size="20"
      :collapsed-icon-size="20"
      :indent="8"
      :root-indent="12"
      :render-icon="renderIcon"
      :theme-overrides="overrides"
      @update:value="onSelect"
    />
  </div>
</template>
