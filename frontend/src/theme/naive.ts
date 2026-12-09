import type { GlobalThemeOverrides } from 'naive-ui'
import { mixHex, withAlpha } from './color.ts'
import type { InputBorder } from './index.ts'

/** 与 daisyUI light 主题保持一致的字体栈（见 style.css） */
const FONT_FAMILY =
  '-apple-system, BlinkMacSystemFont, "Segoe UI", "PingFang SC", "Hiragino Sans GB", "Microsoft YaHei", Arial, sans-serif'

/**
 * Naive UI 主题桥接。
 *
 * <p>daisyUI 使用 oklch 颜色变量，Naive UI 内部需要做颜色运算，因此这里使用等值的 hex。</p>
 */
const LIGHT_BASE: GlobalThemeOverrides = {
  common: {
    infoColor: '#00bafe',
    successColor: '#00d390',
    warningColor: '#fcb700',
    errorColor: '#ff637d',
    textColorBase: '#18181b',
    bodyColor: '#ffffff',
    cardColor: '#ffffff',
    modalColor: '#ffffff',
    popoverColor: '#ffffff',
    tableHeaderColor: '#f8f8f8',
    borderRadius: '8px',
    borderRadiusSmall: '4px',
    fontFamily: FONT_FAMILY,
  },
  Button: {
    borderRadiusTiny: '4px',
    borderRadiusSmall: '6px',
    borderRadiusMedium: '8px',
    borderRadiusLarge: '8px',
  },
}

/**
 * Naive UI 暗色主题桥接。
 *
 * <p>色值取自 daisyUI 5 内置 dark 主题（node_modules/daisyui/theme/dark.css）的 oklch 等值 hex；
 * 表面色、边框、悬停等由 Naive 的 darkTheme 自行派生。</p>
 */
const DARK_BASE: GlobalThemeOverrides = {
  common: {
    infoColor: '#00bafe',
    successColor: '#00d390',
    warningColor: '#fcb700',
    errorColor: '#ff627d',
    textColorBase: '#ecf9ff',
    bodyColor: '#1d232a',
    cardColor: '#1d232a',
    modalColor: '#1d232a',
    popoverColor: '#1d232a',
    tableHeaderColor: '#191e24',
    borderRadius: '8px',
    borderRadiusSmall: '4px',
    fontFamily: FONT_FAMILY,
  },
  Button: {
    borderRadiusTiny: '4px',
    borderRadiusSmall: '6px',
    borderRadiusMedium: '8px',
    borderRadiusLarge: '8px',
  },
}

export interface NaiveThemeOptions {
  isDark: boolean
  accent: string
  inputBorder: InputBorder
}

/** 按当前主题与偏好构建 Naive UI 覆盖：主色动态派生 hover/pressed，可选输入框强调边框 */
export function buildNaiveThemeOverrides({ isDark, accent, inputBorder }: NaiveThemeOptions): GlobalThemeOverrides {
  const base = isDark ? DARK_BASE : LIGHT_BASE
  const primaryHover = mixHex(accent, '#ffffff', 0.14)
  const common = {
    ...base.common,
    primaryColor: accent,
    primaryColorHover: primaryHover,
    primaryColorPressed: mixHex(accent, '#000000', 0.12),
    primaryColorSuppl: primaryHover,
  }
  if (inputBorder !== 'accent') {
    return { ...base, common }
  }
  const border = withAlpha(accent, isDark ? 0.55 : 0.45)
  const borderHover = withAlpha(accent, 0.75)
  return {
    ...base,
    common,
    Input: { border, borderHover },
    InputNumber: { peers: { Input: { border, borderHover } } },
    DatePicker: { peers: { Input: { border, borderHover } } },
    Select: { peers: { InternalSelection: { border, borderHover } } },
  }
}
