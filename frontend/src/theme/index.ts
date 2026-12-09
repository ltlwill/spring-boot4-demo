import { isHexColor, readableContent } from './color.ts'

export type Theme = 'light' | 'dark'
export type SidebarStyle = 'dark' | 'light' | 'primary'
export type TabMode = 'single' | 'multi'
export type HeaderStyle = 'auto' | 'dark' | 'sidebar'
export type InputBorder = 'default' | 'accent'

const STORAGE_KEY = 'app-theme'
const SIDEBAR_STORAGE_KEY = 'app-sidebar-style'
const TAB_MODE_STORAGE_KEY = 'app-tab-mode'
const ACCENT_STORAGE_KEY = 'app-accent-color'
const HEADER_STORAGE_KEY = 'app-header-style'
const INPUT_BORDER_STORAGE_KEY = 'app-input-border'

/** 主色预设色板，首个为品牌粉 */
export const ACCENT_PRESETS = ['#f43098', '#8b5cf6', '#3b82f6', '#10b981', '#f59e0b', '#06b6d4', '#ef4444']
export const DEFAULT_ACCENT = ACCENT_PRESETS[0]

/** 优先取用户上次手动选择，否则跟随系统偏好 */
export function resolveInitialTheme(): Theme {
  const saved = localStorage.getItem(STORAGE_KEY)
  if (saved === 'light' || saved === 'dark') {
    return saved
  }
  return window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light'
}

export function applyTheme(theme: Theme): void {
  const root = document.documentElement
  root.dataset.theme = theme
  root.style.colorScheme = theme
}

export function persistTheme(theme: Theme): void {
  localStorage.setItem(STORAGE_KEY, theme)
}

/** 自定义主色写回 daisyUI CSS 变量，Naive UI 侧由主题构建器读取同一值 */
export function applyAccent(color: string): void {
  const root = document.documentElement
  root.style.setProperty('--color-primary', color)
  root.style.setProperty('--color-primary-content', readableContent(color))
}

export function resolveInitialAccentColor(): string {
  const saved = localStorage.getItem(ACCENT_STORAGE_KEY)
  return saved && isHexColor(saved) ? saved : DEFAULT_ACCENT
}

export function persistAccentColor(color: string): void {
  localStorage.setItem(ACCENT_STORAGE_KEY, color)
}

/** 侧边栏深浅配色仅在浅色主题下生效，默认浅色 */
export function resolveInitialSidebarStyle(): SidebarStyle {
  const saved = localStorage.getItem(SIDEBAR_STORAGE_KEY)
  return saved === 'dark' || saved === 'primary' ? saved : 'light'
}

export function persistSidebarStyle(style: SidebarStyle): void {
  localStorage.setItem(SIDEBAR_STORAGE_KEY, style)
}

/** 页面标签模式，默认多标签 */
export function resolveInitialTabMode(): TabMode {
  return localStorage.getItem(TAB_MODE_STORAGE_KEY) === 'single' ? 'single' : 'multi'
}

export function persistTabMode(mode: TabMode): void {
  localStorage.setItem(TAB_MODE_STORAGE_KEY, mode)
}

/** 顶部区域配色，默认跟随主题 */
export function resolveInitialHeaderStyle(): HeaderStyle {
  const saved = localStorage.getItem(HEADER_STORAGE_KEY)
  return saved === 'dark' || saved === 'sidebar' ? saved : 'auto'
}

export function persistHeaderStyle(style: HeaderStyle): void {
  localStorage.setItem(HEADER_STORAGE_KEY, style)
}

/** 输入框默认边框配色，默认中性灰 */
export function resolveInitialInputBorder(): InputBorder {
  return localStorage.getItem(INPUT_BORDER_STORAGE_KEY) === 'accent' ? 'accent' : 'default'
}

export function persistInputBorder(border: InputBorder): void {
  localStorage.setItem(INPUT_BORDER_STORAGE_KEY, border)
}

/** 清除全部外观偏好，使 resolveInitial* 重新按系统默认解析 */
export function clearThemePreferences(): void {
  for (const key of [
    STORAGE_KEY,
    SIDEBAR_STORAGE_KEY,
    TAB_MODE_STORAGE_KEY,
    ACCENT_STORAGE_KEY,
    HEADER_STORAGE_KEY,
    INPUT_BORDER_STORAGE_KEY,
  ]) {
    localStorage.removeItem(key)
  }
}
