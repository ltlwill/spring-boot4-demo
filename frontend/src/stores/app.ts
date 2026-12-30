import { computed, ref, watch } from 'vue'
import { defineStore } from 'pinia'
import {
  applyAccent,
  applyTheme,
  clearThemePreferences,
  persistAccentColor,
  persistHeaderStyle,
  persistInputBorder,
  persistMenuExpandMode,
  persistSidebarStyle,
  persistTabMode,
  persistTheme,
  resolveInitialAccentColor,
  resolveInitialHeaderStyle,
  resolveInitialInputBorder,
  resolveInitialMenuExpandMode,
  resolveInitialSidebarStyle,
  resolveInitialTabMode,
  resolveInitialTheme,
} from '@/theme'
import type { HeaderStyle, InputBorder, MenuExpandMode, SidebarStyle, TabMode, Theme } from '@/theme'

export const useAppStore = defineStore('app', () => {
  const sidebarCollapsed = ref(false)
  const theme = ref<Theme>(resolveInitialTheme())
  const sidebarStyle = ref<SidebarStyle>(resolveInitialSidebarStyle())
  const tabMode = ref<TabMode>(resolveInitialTabMode())
  const accentColor = ref<string>(resolveInitialAccentColor())
  const headerStyle = ref<HeaderStyle>(resolveInitialHeaderStyle())
  const inputBorder = ref<InputBorder>(resolveInitialInputBorder())
  const menuExpandMode = ref<MenuExpandMode>(resolveInitialMenuExpandMode())
  const isDark = computed(() => theme.value === 'dark')

  applyTheme(theme.value)
  applyAccent(accentColor.value)
  watch(theme, (value) => {
    applyTheme(value)
    persistTheme(value)
  })
  watch(accentColor, (value) => {
    applyAccent(value)
    persistAccentColor(value)
  })
  watch(sidebarStyle, (value) => {
    persistSidebarStyle(value)
  })
  watch(tabMode, (value) => {
    persistTabMode(value)
  })
  watch(headerStyle, (value) => {
    persistHeaderStyle(value)
  })
  watch(inputBorder, (value) => {
    persistInputBorder(value)
  })
  watch(menuExpandMode, (value) => {
    persistMenuExpandMode(value)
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

  function setAccentColor(color: string): void {
    accentColor.value = color
  }

  function setHeaderStyle(style: HeaderStyle): void {
    headerStyle.value = style
  }

  function setInputBorder(border: InputBorder): void {
    inputBorder.value = border
  }

  function setMenuExpandMode(mode: MenuExpandMode): void {
    menuExpandMode.value = mode
  }

  /** 恢复外观偏好到系统默认（主题跟随系统、主色回品牌色、其余回初始外观） */
  function resetPreferences(): void {
    clearThemePreferences()
    theme.value = resolveInitialTheme()
    accentColor.value = resolveInitialAccentColor()
    headerStyle.value = resolveInitialHeaderStyle()
    sidebarStyle.value = resolveInitialSidebarStyle()
    inputBorder.value = resolveInitialInputBorder()
    tabMode.value = resolveInitialTabMode()
    menuExpandMode.value = resolveInitialMenuExpandMode()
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
    accentColor,
    setAccentColor,
    headerStyle,
    setHeaderStyle,
    inputBorder,
    setInputBorder,
    menuExpandMode,
    setMenuExpandMode,
    resetPreferences,
  }
})
