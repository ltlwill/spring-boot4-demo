import { computed } from 'vue'
import type { Component } from 'vue'
import { useRoute } from 'vue-router'
import { menuIconMap } from '@/utils/menu-icons'
import { findMenuByRoute } from '@/utils/menu-management'
import { useUserStore } from '@/stores/user'

/** 页面标题图标：与侧边栏、菜单列表共用同一注册表，取当前路由对应菜单配置的图标；查不到时不渲染 */
export function useMenuIcon() {
  const route = useRoute()
  const store = useUserStore()
  return computed<Component | null>(() => {
    const icon = findMenuByRoute(store.menus, route.path)?.icon
    return (icon && menuIconMap[icon]) || null
  })
}
