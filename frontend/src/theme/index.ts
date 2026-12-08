export type Theme = 'light' | 'dark'
export type SidebarStyle = 'dark' | 'light'
export type TabMode = 'single' | 'multi'

const STORAGE_KEY = 'app-theme'
const SIDEBAR_STORAGE_KEY = 'app-sidebar-style'
const TAB_MODE_STORAGE_KEY = 'app-tab-mode'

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

/** 侧边栏深浅配色仅在浅色主题下生效，默认浅色 */
export function resolveInitialSidebarStyle(): SidebarStyle {
  const saved = localStorage.getItem(SIDEBAR_STORAGE_KEY)
  return saved === 'dark' ? 'dark' : 'light'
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
