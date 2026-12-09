import type { Locale, MessageKey } from '../i18n'
import type { SidebarStyle, TabMode, Theme } from '../theme'

export interface PreferenceContext {
  isDark: boolean
}

export interface PreferenceValues {
  sidebarStyle: SidebarStyle
  tabMode: TabMode
  locale: Locale
  theme: Theme
}

export interface PreferenceDefinition<K extends keyof PreferenceValues = keyof PreferenceValues> {
  key: K
  labelKey: MessageKey
  hintKey: MessageKey
  lockedHintKey?: MessageKey
  options: { value: PreferenceValues[K]; labelKey: MessageKey }[]
  locked?: (context: PreferenceContext) => boolean
}

/** 新增偏好只需在此登记，设置抽屉自动渲染对应分组 */
export const preferenceDefinitions: PreferenceDefinition[] = [
  {
    key: 'locale',
    labelKey: 'settings.locale',
    hintKey: 'settings.localeHint',
    options: [
      { value: 'zh-CN', labelKey: 'settings.localeZh' },
      { value: 'en-US', labelKey: 'settings.localeEn' },
    ],
  },
  {
    key: 'theme',
    labelKey: 'settings.theme',
    hintKey: 'settings.themeHint',
    options: [
      { value: 'light', labelKey: 'settings.themeLight' },
      { value: 'dark', labelKey: 'settings.themeDark' },
    ],
  },
  {
    key: 'sidebarStyle',
    labelKey: 'settings.sidebarStyle',
    hintKey: 'settings.sidebarStyleHint',
    lockedHintKey: 'settings.sidebarStyleLockedHint',
    options: [
      { value: 'dark', labelKey: 'layout.sidebarDark' },
      { value: 'light', labelKey: 'layout.sidebarLight' },
    ],
    locked: (context) => context.isDark,
  },
  {
    key: 'tabMode',
    labelKey: 'settings.tabMode',
    hintKey: 'settings.tabModeHint',
    options: [
      { value: 'single', labelKey: 'layout.tabSingle' },
      { value: 'multi', labelKey: 'layout.tabMulti' },
    ],
  },
]
