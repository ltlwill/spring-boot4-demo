import type { MenuProps } from 'naive-ui'
import { readableContent, withAlpha } from './color.ts'
import { DEFAULT_ACCENT } from './index.ts'

export type SidebarVariant = 'neutral' | 'light' | 'panel' | 'primary'

type MenuThemeOverrides = NonNullable<MenuProps['themeOverrides']>

const TEXT_NEUTRAL = '#e4e4e7'
const TEXT_BASE = '#18181b'
const TEXT_PANEL = '#ecf9ff'

/** hex 为 daisyUI 主题 oklch 的等值换算（与 theme/naive.ts 口径一致） */
const VARIANTS: Record<Exclude<SidebarVariant, 'primary'>, MenuThemeOverrides> = {
  // 亮色主题 + 深色侧边栏（bg-neutral）
  neutral: {
    itemTextColor: 'rgba(228, 228, 231, 0.7)',
    itemTextColorHover: 'rgba(228, 228, 231, 0.7)',
    itemTextColorActive: TEXT_NEUTRAL,
    itemTextColorActiveHover: TEXT_NEUTRAL,
    itemTextColorChildActive: TEXT_NEUTRAL,
    itemTextColorChildActiveHover: TEXT_NEUTRAL,
    itemIconColor: 'rgba(228, 228, 231, 0.7)',
    itemIconColorHover: 'rgba(228, 228, 231, 0.7)',
    itemIconColorActive: TEXT_NEUTRAL,
    itemIconColorActiveHover: TEXT_NEUTRAL,
    itemIconColorChildActive: TEXT_NEUTRAL,
    itemIconColorChildActiveHover: TEXT_NEUTRAL,
    itemIconColorCollapsed: 'rgba(228, 228, 231, 0.7)',
    itemColorHover: 'rgba(255, 255, 255, 0.06)',
    itemColorActive: 'rgba(255, 255, 255, 0.06)',
    itemColorActiveHover: 'rgba(255, 255, 255, 0.09)',
    itemColorActiveCollapsed: 'rgba(255, 255, 255, 0.06)',
    arrowColor: 'rgba(228, 228, 231, 0.7)',
    arrowColorHover: 'rgba(228, 228, 231, 0.7)',
    arrowColorActive: TEXT_NEUTRAL,
    arrowColorActiveHover: TEXT_NEUTRAL,
    arrowColorChildActive: TEXT_NEUTRAL,
    arrowColorChildActiveHover: TEXT_NEUTRAL,
    itemHeight: '34px',
    borderRadius: '8px',
  },
  // 亮色主题 + 浅色侧边栏（bg-base-100）
  light: {
    itemTextColor: 'rgba(24, 24, 27, 0.7)',
    itemTextColorHover: 'rgba(24, 24, 27, 0.7)',
    itemTextColorActive: TEXT_BASE,
    itemTextColorActiveHover: TEXT_BASE,
    itemTextColorChildActive: TEXT_BASE,
    itemTextColorChildActiveHover: TEXT_BASE,
    itemIconColor: 'rgba(24, 24, 27, 0.7)',
    itemIconColorHover: 'rgba(24, 24, 27, 0.7)',
    itemIconColorActive: TEXT_BASE,
    itemIconColorActiveHover: TEXT_BASE,
    itemIconColorChildActive: TEXT_BASE,
    itemIconColorChildActiveHover: TEXT_BASE,
    itemIconColorCollapsed: 'rgba(24, 24, 27, 0.7)',
    itemColorHover: '#f8f8f8',
    itemColorActive: '#eeeeee',
    itemColorActiveHover: '#eeeeee',
    itemColorActiveCollapsed: '#eeeeee',
    arrowColor: 'rgba(24, 24, 27, 0.7)',
    arrowColorHover: 'rgba(24, 24, 27, 0.7)',
    arrowColorActive: TEXT_BASE,
    arrowColorActiveHover: TEXT_BASE,
    arrowColorChildActive: TEXT_BASE,
    arrowColorChildActiveHover: TEXT_BASE,
    itemHeight: '34px',
    borderRadius: '8px',
  },
  // 暗色主题（固定面板色 bg-base-100）
  panel: {
    itemTextColor: 'rgba(236, 249, 255, 0.7)',
    itemTextColorHover: 'rgba(236, 249, 255, 0.7)',
    itemTextColorActive: TEXT_PANEL,
    itemTextColorActiveHover: TEXT_PANEL,
    itemTextColorChildActive: TEXT_PANEL,
    itemTextColorChildActiveHover: TEXT_PANEL,
    itemIconColor: 'rgba(236, 249, 255, 0.7)',
    itemIconColorHover: 'rgba(236, 249, 255, 0.7)',
    itemIconColorActive: TEXT_PANEL,
    itemIconColorActiveHover: TEXT_PANEL,
    itemIconColorChildActive: TEXT_PANEL,
    itemIconColorChildActiveHover: TEXT_PANEL,
    itemIconColorCollapsed: 'rgba(236, 249, 255, 0.7)',
    itemColorHover: 'rgba(255, 255, 255, 0.06)',
    itemColorActive: '#15191e',
    itemColorActiveHover: '#15191e',
    itemColorActiveCollapsed: '#15191e',
    arrowColor: 'rgba(236, 249, 255, 0.7)',
    arrowColorHover: 'rgba(236, 249, 255, 0.7)',
    arrowColorActive: TEXT_PANEL,
    arrowColorActiveHover: TEXT_PANEL,
    arrowColorChildActive: TEXT_PANEL,
    arrowColorChildActiveHover: TEXT_PANEL,
    itemHeight: '34px',
    borderRadius: '8px',
  },
}

/** 品牌色侧边栏：底色为主色，文字按主色亮度取白/深色并叠加同色透明度 */
function primaryVariant(accent: string): MenuThemeOverrides {
  const content = readableContent(accent)
  const text = withAlpha(content, 0.7)
  return {
    itemTextColor: text,
    itemTextColorHover: text,
    itemTextColorActive: content,
    itemTextColorActiveHover: content,
    itemTextColorChildActive: content,
    itemTextColorChildActiveHover: content,
    itemIconColor: text,
    itemIconColorHover: text,
    itemIconColorActive: content,
    itemIconColorActiveHover: content,
    itemIconColorChildActive: content,
    itemIconColorChildActiveHover: content,
    itemIconColorCollapsed: text,
    itemColorHover: withAlpha(content, 0.08),
    itemColorActive: withAlpha(content, 0.16),
    itemColorActiveHover: withAlpha(content, 0.2),
    itemColorActiveCollapsed: withAlpha(content, 0.16),
    arrowColor: text,
    arrowColorHover: text,
    arrowColorActive: content,
    arrowColorActiveHover: content,
    arrowColorChildActive: content,
    arrowColorChildActiveHover: content,
    itemHeight: '34px',
    borderRadius: '8px',
  }
}

export function sidebarMenuOverrides(variant: SidebarVariant, accent: string = DEFAULT_ACCENT): MenuThemeOverrides {
  return variant === 'primary' ? primaryVariant(accent) : VARIANTS[variant]
}
