<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { Component } from 'vue'
import { useRoute } from 'vue-router'
import { ChevronDown, Folder } from 'lucide-vue-next'
import { NPopover, NTooltip } from 'naive-ui'
import SidebarFlyout from '@/components/SidebarFlyout.vue'

export interface SidebarNode {
  id: number
  path?: string
  title: string
  icon?: Component
  children?: SidebarNode[]
}

const props = withDefaults(defineProps<{
  nodes: SidebarNode[]
  collapsed?: boolean
  panelSidebar?: boolean
  depth?: number
}>(), { collapsed: false, panelSidebar: false, depth: 0 })

const route = useRoute()

const visibleNodes = computed(() => props.nodes.filter(node => node.path || node.children?.length))

function firstPath(node: SidebarNode): string {
  if (node.path) return node.path
  for (const child of node.children ?? []) {
    const path = firstPath(child)
    if (path) return path
  }
  return '/dashboard'
}

function branchActive(node: SidebarNode): boolean {
  if (route.path === node.path) return true
  return (node.children ?? []).some(branchActive)
}

function linkClass(active: boolean): (string | Record<string, boolean>)[] {
  return [
    'flex items-center gap-3 rounded-lg',
    active
      ? 'menu-active'
      : props.panelSidebar
        ? 'text-base-content/70'
        : 'text-neutral-content/70',
    { 'justify-center': props.collapsed },
  ]
}

/** 同一时间只展开一个折叠态悬浮子菜单；点击子项跳转后关闭 */
const openFlyoutId = ref<number | null>(null)

function setFlyoutShow(id: number, value: boolean): void {
  if (value) {
    openFlyoutId.value = id
  } else if (openFlyoutId.value === id) {
    openFlyoutId.value = null
  }
}

watch(() => props.collapsed, () => {
  openFlyoutId.value = null
})
</script>

<template>
  <ul class="menu w-full gap-1" :class="depth === 0 ? 'p-2' : 'pl-2'">
    <template v-for="node in visibleNodes" :key="node.id">
      <li v-if="!node.children?.length && node.path">
        <NTooltip v-if="collapsed" placement="right" :delay="120">
          <template #trigger>
            <router-link
              :to="node.path"
              :aria-label="node.title"
              :class="linkClass(route.path === node.path)"
            >
              <component :is="node.icon" v-if="node.icon" class="size-5 shrink-0" />
            </router-link>
          </template>
          {{ node.title }}
        </NTooltip>
        <router-link v-else :to="node.path" :class="linkClass(route.path === node.path)">
          <component :is="node.icon" v-if="node.icon" class="size-5 shrink-0" />
          <span>{{ node.title }}</span>
        </router-link>
      </li>

      <li v-else-if="collapsed">
        <NPopover
          :show="openFlyoutId === node.id"
          trigger="hover"
          placement="right-start"
          :delay="100"
          :content-style="{ padding: '6px', maxHeight: '70vh', overflowY: 'auto' }"
          @update:show="(value: boolean) => setFlyoutShow(node.id, value)"
        >
          <template #trigger>
            <router-link
              :to="firstPath(node)"
              :aria-label="node.title"
              :class="linkClass(branchActive(node))"
            >
              <component :is="node.icon ?? Folder" class="size-5 shrink-0" />
            </router-link>
          </template>
          <div class="w-52">
            <div class="truncate px-2 pt-1 pb-1.5 text-xs font-semibold text-base-content/60">
              {{ node.title }}
            </div>
            <SidebarFlyout :nodes="node.children!" @navigate="openFlyoutId = null" />
          </div>
        </NPopover>
      </li>

      <li v-else>
        <details :open="branchActive(node)">
          <summary
            class="flex cursor-pointer list-none items-center gap-3 rounded-lg after:hidden"
            :class="branchActive(node) ? 'menu-active' : panelSidebar ? 'text-base-content/70' : 'text-neutral-content/70'"
          >
            <component :is="node.icon ?? Folder" class="size-5 shrink-0" />
            <span class="min-w-0 flex-1 truncate">{{ node.title }}</span>
            <ChevronDown class="chevron-toggle size-4 shrink-0 transition-transform" />
          </summary>
          <SidebarMenu :nodes="node.children!" :collapsed="false" :panel-sidebar="panelSidebar" :depth="depth + 1" />
        </details>
      </li>
    </template>
  </ul>
</template>
