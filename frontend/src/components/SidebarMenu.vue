<script setup lang="ts">
import { computed, h, ref, watch } from 'vue'
import type { Component } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Folder } from 'lucide-vue-next'
import { NMenu } from 'naive-ui'
import type { MenuOption } from 'naive-ui'
import { buildSidebarOptions, expandedKeysForPath } from '@/utils/sidebar-menu'
import type { SidebarNode, SidebarOption } from '@/utils/sidebar-menu'
import { sidebarMenuOverrides, sidebarMenuStyleVars } from '@/theme/sidebar'
import type { SidebarVariant } from '@/theme/sidebar'
import { DEFAULT_ACCENT } from '@/theme'

const props = withDefaults(defineProps<{
  nodes: SidebarNode[]
  collapsed?: boolean
  variant?: SidebarVariant
  accent?: string
}>(), { collapsed: false, variant: 'light', accent: DEFAULT_ACCENT })

const route = useRoute()
const router = useRouter()

const options = computed(() => buildSidebarOptions(props.nodes) as unknown as MenuOption[])
const selectedKey = computed(() => route.path)
const overrides = computed(() => sidebarMenuOverrides(props.variant, props.accent))
const menuStyle = computed(() => sidebarMenuStyleVars(props.variant, props.accent))

const expandedKeys = ref<string[]>(expandedKeysForPath(props.nodes, route.path))

/** 与旧版 details :open 语义一致：只展开当前路由所在分支，其余目录自动收起 */
function syncExpanded(): void {
  const branchKeys = expandedKeysForPath(props.nodes, route.path)
  if (branchKeys.join('\u0000') !== expandedKeys.value.join('\u0000')) expandedKeys.value = branchKeys
}

watch(() => route.path, syncExpanded)
watch(() => props.nodes, syncExpanded)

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
