import type { GlobalThemeOverrides } from 'naive-ui'

/** 与 daisyUI light 主题保持一致的字体栈（见 style.css） */
const FONT_FAMILY =
  '-apple-system, BlinkMacSystemFont, "Segoe UI", "PingFang SC", "Hiragino Sans GB", "Microsoft YaHei", Arial, sans-serif'

/**
 * Naive UI 主题桥接。
 *
 * <p>daisyUI 使用 oklch 颜色变量，Naive UI 内部需要做颜色运算，因此这里使用等值的 hex。</p>
 */
export const naiveThemeOverrides: GlobalThemeOverrides = {
  common: {
    // 与 daisyUI secondary 按钮（现有页面主操作色）一致
    primaryColor: '#f43098',
    primaryColorHover: '#f75aa8',
    primaryColorPressed: '#d81f80',
    primaryColorSuppl: '#f75aa8',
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
export const naiveDarkThemeOverrides: GlobalThemeOverrides = {
  common: {
    primaryColor: '#f43098',
    primaryColorHover: '#f75aa8',
    primaryColorPressed: '#d81f80',
    primaryColorSuppl: '#f75aa8',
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
