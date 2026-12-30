import type { Locale, MessageKey } from '../i18n'
import { ACCENT_PRESETS } from '../theme/index.ts'
import type { HeaderStyle, InputBorder, MenuExpandMode, SidebarStyle, TabMode, Theme } from '../theme/index.ts'

export interface PreferenceContext {
  isDark: boolean
}

export interface PreferenceValues {
  locale: Locale
  theme: Theme
  accentColor: string
  headerStyle: HeaderStyle
  sidebarStyle: SidebarStyle
  inputBorder: InputBorder
  tabMode: TabMode
  menuExpandMode: MenuExpandMode
}

interface PreferenceBase<K extends keyof PreferenceValues> {
  key: K
  labelKey: MessageKey
  hintKey: MessageKey
  lockedHintKey?: MessageKey
  locked?: (context: PreferenceContext) => boolean
}

export interface RadioPreferenceDefinition<K extends keyof PreferenceValues = keyof PreferenceValues>
  extends PreferenceBase<K> {
  type: 'radio'
  options: { value: PreferenceValues[K]; labelKey: MessageKey }[]
}

export interface ColorPreferenceDefinition<K extends keyof PreferenceValues = keyof PreferenceValues>
  extends PreferenceBase<K> {
  type: 'color'
  swatches: string[]
}

export type PreferenceDefinition<K extends keyof PreferenceValues = keyof PreferenceValues> =
  | RadioPreferenceDefinition<K>
  | ColorPreferenceDefinition<K>

/** 新增偏好只需在此登记，设置抽屉自动渲染对应分组 */
export const preferenceDefinitions: PreferenceDefinition[] = [
  {
    key: 'locale',
    type: 'radio',
    labelKey: 'settings.locale',
    hintKey: 'settings.localeHint',
    options: [
      { value: 'zh-CN', labelKey: 'settings.localeZh' },
      { value: 'en-US', labelKey: 'settings.localeEn' },
    ],
  },
  {
    key: 'theme',
    type: 'radio',
    labelKey: 'settings.theme',
    hintKey: 'settings.themeHint',
    options: [
      { value: 'light', labelKey: 'settings.themeLight' },
      { value: 'dark', labelKey: 'settings.themeDark' },
    ],
  },
  {
    key: 'accentColor',
    type: 'color',
    labelKey: 'settings.accentColor',
    hintKey: 'settings.accentColorHint',
    swatches: [...ACCENT_PRESETS],
  },
  {
    key: 'headerStyle',
    type: 'radio',
    labelKey: 'settings.headerStyle',
    hintKey: 'settings.headerStyleHint',
    options: [
      { value: 'auto', labelKey: 'settings.headerAuto' },
      { value: 'dark', labelKey: 'settings.headerDark' },
      { value: 'sidebar', labelKey: 'settings.headerSidebar' },
    ],
  },
  {
    key: 'sidebarStyle',
    type: 'radio',
    labelKey: 'settings.sidebarStyle',
    hintKey: 'settings.sidebarStyleHint',
    lockedHintKey: 'settings.sidebarStyleLockedHint',
    options: [
      { value: 'dark', labelKey: 'layout.sidebarDark' },
      { value: 'light', labelKey: 'layout.sidebarLight' },
      { value: 'primary', labelKey: 'layout.sidebarPrimary' },
    ],
    locked: (context) => context.isDark,
  },
  {
    key: 'inputBorder',
    type: 'radio',
    labelKey: 'settings.inputBorder',
    hintKey: 'settings.inputBorderHint',
    options: [
      { value: 'default', labelKey: 'settings.inputBorderDefault' },
      { value: 'accent', labelKey: 'settings.inputBorderAccent' },
    ],
  },
  {
    key: 'tabMode',
    type: 'radio',
    labelKey: 'settings.tabMode',
    hintKey: 'settings.tabModeHint',
    options: [
      { value: 'single', labelKey: 'layout.tabSingle' },
      { value: 'multi', labelKey: 'layout.tabMulti' },
    ],
  },
  {
    key: 'menuExpandMode',
    type: 'radio',
    labelKey: 'settings.menuExpandMode',
    hintKey: 'settings.menuExpandModeHint',
    options: [
      { value: 'keep', labelKey: 'settings.menuExpandKeep' },
      { value: 'collapse', labelKey: 'settings.menuExpandCollapse' },
    ],
  },
]
