import { isHexColor, readableContent } from './color.ts'
import { STORAGE_KEYS } from '../utils/storage.ts'

export type Theme = 'light' | 'dark'
export type SidebarStyle = 'dark' | 'light' | 'primary'
export type TabMode = 'single' | 'multi'
export type HeaderStyle = 'auto' | 'dark' | 'sidebar'
export type InputBorder = 'default' | 'accent'
export type MenuExpandMode = 'keep' | 'collapse'

/** 主色预设色板，首个为品牌粉 */
export const ACCENT_PRESETS = ['#f43098', '#8b5cf6', '#3b82f6', '#10b981', '#f59e0b', '#06b6d4', '#ef4444']
export const DEFAULT_ACCENT = ACCENT_PRESETS[0]

/** 优先取用户上次手动选择，否则跟随系统偏好 */
export function resolveInitialTheme(): Theme {
  const saved = localStorage.getItem(STORAGE_KEYS.theme)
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
  localStorage.setItem(STORAGE_KEYS.theme, theme)
}

/** 自定义主色写回 daisyUI CSS 变量，Naive UI 侧由主题构建器读取同一值 */
export function applyAccent(color: string): void {
  const root = document.documentElement
  root.style.setProperty('--color-primary', color)
  root.style.setProperty('--color-primary-content', readableContent(color))
}

export function resolveInitialAccentColor(): string {
  const saved = localStorage.getItem(STORAGE_KEYS.accentColor)
  return saved && isHexColor(saved) ? saved : DEFAULT_ACCENT
}

export function persistAccentColor(color: string): void {
  localStorage.setItem(STORAGE_KEYS.accentColor, color)
}

/** 侧边栏深浅配色仅在浅色主题下生效，默认浅色 */
export function resolveInitialSidebarStyle(): SidebarStyle {
  const saved = localStorage.getItem(STORAGE_KEYS.sidebarStyle)
  return saved === 'dark' || saved === 'primary' ? saved : 'light'
}

export function persistSidebarStyle(style: SidebarStyle): void {
  localStorage.setItem(STORAGE_KEYS.sidebarStyle, style)
}

/** 页面标签模式，默认多标签 */
export function resolveInitialTabMode(): TabMode {
  return localStorage.getItem(STORAGE_KEYS.tabMode) === 'single' ? 'single' : 'multi'
}

export function persistTabMode(mode: TabMode): void {
  localStorage.setItem(STORAGE_KEYS.tabMode, mode)
}

/** 顶部区域配色，默认跟随主题 */
export function resolveInitialHeaderStyle(): HeaderStyle {
  const saved = localStorage.getItem(STORAGE_KEYS.headerStyle)
  return saved === 'dark' || saved === 'sidebar' ? saved : 'auto'
}

export function persistHeaderStyle(style: HeaderStyle): void {
  localStorage.setItem(STORAGE_KEYS.headerStyle, style)
}

/** 输入框默认边框配色，默认中性灰 */
export function resolveInitialInputBorder(): InputBorder {
  return localStorage.getItem(STORAGE_KEYS.inputBorder) === 'accent' ? 'accent' : 'default'
}

export function persistInputBorder(border: InputBorder): void {
  localStorage.setItem(STORAGE_KEYS.inputBorder, border)
}

/** 点击其他菜单时已展开目录的处理方式，默认保持展开 */
export function resolveInitialMenuExpandMode(): MenuExpandMode {
  return localStorage.getItem(STORAGE_KEYS.menuExpandMode) === 'collapse' ? 'collapse' : 'keep'
}

export function persistMenuExpandMode(mode: MenuExpandMode): void {
  localStorage.setItem(STORAGE_KEYS.menuExpandMode, mode)
}

/** 清除全部外观偏好，使 resolveInitial* 重新按系统默认解析 */
export function clearThemePreferences(): void {
  for (const key of [
    STORAGE_KEYS.theme,
    STORAGE_KEYS.sidebarStyle,
    STORAGE_KEYS.tabMode,
    STORAGE_KEYS.accentColor,
    STORAGE_KEYS.headerStyle,
    STORAGE_KEYS.inputBorder,
    STORAGE_KEYS.menuExpandMode,
  ]) {
    localStorage.removeItem(key)
  }
}
