import type { MenuProps } from 'naive-ui'
import { mixHex, readableContent, withAlpha } from './color.ts'
import { DEFAULT_ACCENT } from './index.ts'

export type SidebarVariant = 'neutral' | 'light' | 'panel' | 'primary'

type MenuThemeOverrides = NonNullable<MenuProps['themeOverrides']>
type AccentVariant = Exclude<SidebarVariant, 'primary'>

interface AccentPalette {
  hoverBackground: string
  activeBackground: string
  activeHoverBackground: string
  parentBackground: string
  hoverForeground: string
  activeForeground: string
  indicator: string
}

/** 侧边栏底色为浅色时，主色向白底淡染、文字向深色压暗以保证可读性 */
function lightPalette(accent: string): AccentPalette {
  const ink = mixHex(accent, '#18181b', 0.45)
  return {
    hoverBackground: mixHex(accent, '#ffffff', 0.9),
    activeBackground: mixHex(accent, '#ffffff', 0.84),
    activeHoverBackground: mixHex(accent, '#ffffff', 0.8),
    parentBackground: mixHex(accent, '#ffffff', 0.93),
    hoverForeground: ink,
    activeForeground: ink,
    indicator: accent,
  }
}

/** 侧边栏底色为深色时，主色以透明度叠加并提亮文字 */
function darkPalette(accent: string): AccentPalette {
  const ink = mixHex(accent, '#ffffff', 0.36)
  return {
    hoverBackground: withAlpha(accent, 0.22),
    activeBackground: withAlpha(accent, 0.3),
    activeHoverBackground: withAlpha(accent, 0.34),
    parentBackground: withAlpha(accent, 0.13),
    hoverForeground: ink,
    activeForeground: ink,
    indicator: accent,
  }
}

const BASE_TEXT: Record<AccentVariant, string> = {
  neutral: 'rgba(228, 228, 231, 0.7)',
  light: 'rgba(24, 24, 27, 0.7)',
  panel: 'rgba(236, 249, 255, 0.7)',
}

function accentVariant(text: string, palette: AccentPalette): MenuThemeOverrides {
  return {
    itemTextColor: text,
    itemTextColorHover: palette.hoverForeground,
    itemTextColorActive: palette.activeForeground,
    itemTextColorActiveHover: palette.activeForeground,
    itemTextColorChildActive: palette.activeForeground,
    itemTextColorChildActiveHover: palette.activeForeground,
    itemIconColor: text,
    itemIconColorHover: palette.hoverForeground,
    itemIconColorActive: palette.activeForeground,
    itemIconColorActiveHover: palette.activeForeground,
    itemIconColorChildActive: palette.activeForeground,
    itemIconColorChildActiveHover: palette.activeForeground,
    itemIconColorCollapsed: text,
    itemColorHover: palette.hoverBackground,
    itemColorActive: palette.activeBackground,
    itemColorActiveHover: palette.activeHoverBackground,
    itemColorActiveCollapsed: palette.activeBackground,
    arrowColor: text,
    arrowColorHover: palette.hoverForeground,
    arrowColorActive: palette.activeForeground,
    arrowColorActiveHover: palette.activeForeground,
    arrowColorChildActive: palette.activeForeground,
    arrowColorChildActiveHover: palette.activeForeground,
    itemHeight: '34px',
    borderRadius: '8px',
  }
}

function paletteFor(variant: AccentVariant, accent: string): AccentPalette {
  return variant === 'light' ? lightPalette(accent) : darkPalette(accent)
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
  if (variant === 'primary') {
    return primaryVariant(accent)
  }
  return accentVariant(BASE_TEXT[variant], paletteFor(variant, accent))
}

/** 交给 CSS 的高亮变量：当前分支目录的淡染底色与选中项左侧指示条 */
export function sidebarMenuStyleVars(
  variant: SidebarVariant,
  accent: string = DEFAULT_ACCENT,
): Record<string, string> {
  if (variant === 'primary') {
    const content = readableContent(accent)
    return {
      '--sidebar-active-bg': withAlpha(content, 0.16),
      '--sidebar-active-indicator': 'transparent',
    }
  }
  const palette = paletteFor(variant, accent)
  return {
    '--sidebar-active-bg': palette.parentBackground,
    '--sidebar-active-indicator': palette.indicator,
  }
}
