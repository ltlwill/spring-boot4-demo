<script setup lang="ts">
import { useRoute } from 'vue-router'
import { Folder } from 'lucide-vue-next'
import type { SidebarNode } from '@/components/SidebarMenu.vue'

withDefaults(defineProps<{
  nodes: SidebarNode[]
  depth?: number
}>(), { depth: 0 })

const emit = defineEmits<{ navigate: [] }>()

const route = useRoute()
</script>

<template>
  <ul class="flex flex-col gap-0.5" :class="depth > 0 ? 'pl-3' : ''">
    <template v-for="node in nodes" :key="node.id">
      <li v-if="node.children?.length">
        <div class="flex items-center gap-2 px-2 pt-1.5 pb-0.5 text-xs font-medium text-base-content/50">
          <component :is="node.icon ?? Folder" class="size-3.5 shrink-0" />
          <span class="truncate">{{ node.title }}</span>
        </div>
        <SidebarFlyout :nodes="node.children" :depth="depth + 1" />
      </li>
      <li v-else-if="node.path">
        <router-link
          :to="node.path"
          class="flex items-center gap-2 rounded-md px-2 py-1.5 text-sm transition-colors hover:bg-base-200"
          :class="route.path === node.path
            ? 'bg-primary/10 font-medium text-primary'
            : 'text-base-content/80'"
          @click="emit('navigate')"
        >
          <component :is="node.icon" v-if="node.icon" class="size-4 shrink-0" />
          <span class="truncate">{{ node.title }}</span>
        </router-link>
      </li>
    </template>
  </ul>
</template>
