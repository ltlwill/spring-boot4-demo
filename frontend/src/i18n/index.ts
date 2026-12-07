import { createI18n } from 'vue-i18n'
import zhCN from './locales/zh-CN.ts'
import enUS from './locales/en-US.ts'
import { resolveLocale } from './preferences.ts'
import type { Locale } from './preferences.ts'

export type { Locale } from './preferences.ts'
type Messages = typeof zhCN
export type MessageKey = {
  [Namespace in keyof Messages]: `${Namespace}.${keyof Messages[Namespace] & string}`
}[keyof Messages]

const STORAGE_KEY = 'app-locale'
let savedLocale: string | null = null
try {
  savedLocale = localStorage.getItem(STORAGE_KEY)
} catch {
  // 浏览器禁用存储时仍允许在当前页面切换语言。
}

export const i18n = createI18n<[Messages], Locale, false>({
  legacy: false,
  locale: resolveLocale(savedLocale, navigator.language),
  fallbackLocale: 'zh-CN',
  messages: { 'zh-CN': zhCN, 'en-US': enUS },
})

export function t(key: MessageKey, params?: Record<string, string | number>): string {
  return params ? i18n.global.t(key, params) : i18n.global.t(key)
}

export function setLocale(locale: Locale): void {
  i18n.global.locale.value = locale
  try {
    localStorage.setItem(STORAGE_KEY, locale)
  } catch {
    // 存储不可用不影响本次切换。
  }
}

export function pageTitle(titleKey?: MessageKey): string {
  const appTitle = t('common.appTitle')
  return titleKey ? `${t(titleKey)} - ${appTitle}` : appTitle
}
