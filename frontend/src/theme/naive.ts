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
    primaryColor: '#422ad5',
    primaryColorHover: '#5240dd',
    primaryColorPressed: '#3620b8',
    primaryColorSuppl: '#5240dd',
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
    borderRadius: '6px',
    borderRadiusSmall: '4px',
    fontFamily: FONT_FAMILY,
  },
}
