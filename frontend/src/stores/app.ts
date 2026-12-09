import { computed, ref, watch } from 'vue'
import { defineStore } from 'pinia'
import {
  applyTheme,
  persistSidebarStyle,
  persistTabMode,
  persistTheme,
  resolveInitialSidebarStyle,
  resolveInitialTabMode,
  resolveInitialTheme,
} from '@/theme'
import type { SidebarStyle, TabMode, Theme } from '@/theme'

export const useAppStore = defineStore('app', () => {
  const sidebarCollapsed = ref(false)
  const theme = ref<Theme>(resolveInitialTheme())
  const sidebarStyle = ref<SidebarStyle>(resolveInitialSidebarStyle())
  const tabMode = ref<TabMode>(resolveInitialTabMode())
  const isDark = computed(() => theme.value === 'dark')

  applyTheme(theme.value)
  watch(theme, (value) => {
    applyTheme(value)
    persistTheme(value)
  })
  watch(sidebarStyle, (value) => {
    persistSidebarStyle(value)
  })
  watch(tabMode, (value) => {
    persistTabMode(value)
  })

  function toggleSidebar(): void {
    sidebarCollapsed.value = !sidebarCollapsed.value
  }

  function setTheme(value: Theme): void {
    theme.value = value
  }

  function toggleTheme(): void {
    theme.value = theme.value === 'dark' ? 'light' : 'dark'
  }

  function setSidebarStyle(style: SidebarStyle): void {
    sidebarStyle.value = style
  }

  function setTabMode(mode: TabMode): void {
    tabMode.value = mode
  }

  return {
    sidebarCollapsed,
    toggleSidebar,
    theme,
    isDark,
    setTheme,
    toggleTheme,
    sidebarStyle,
    setSidebarStyle,
    tabMode,
    setTabMode,
  }
})
