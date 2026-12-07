import { computed, ref, watch } from 'vue'
import { defineStore } from 'pinia'
import { applyTheme, persistTheme, resolveInitialTheme } from '@/theme'
import type { Theme } from '@/theme'

export const useAppStore = defineStore('app', () => {
  const sidebarCollapsed = ref(false)
  const theme = ref<Theme>(resolveInitialTheme())
  const isDark = computed(() => theme.value === 'dark')

  applyTheme(theme.value)
  watch(theme, (value) => {
    applyTheme(value)
    persistTheme(value)
  })

  function toggleSidebar(): void {
    sidebarCollapsed.value = !sidebarCollapsed.value
  }

  function toggleTheme(): void {
    theme.value = theme.value === 'dark' ? 'light' : 'dark'
  }

  return { sidebarCollapsed, toggleSidebar, theme, isDark, toggleTheme }
})
