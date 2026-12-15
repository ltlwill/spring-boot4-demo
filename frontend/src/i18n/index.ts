import { createI18n } from 'vue-i18n'
import zhCN from './locales/zh-CN.ts'
import enUS from './locales/en-US.ts'
import { resolveLocale } from './preferences.ts'
import type { Locale } from './preferences.ts'
import { STORAGE_KEYS } from '../utils/storage.ts'

export type { Locale } from './preferences.ts'
type Messages = typeof zhCN
export type MessageKey = {
  [Namespace in keyof Messages]: `${Namespace}.${keyof Messages[Namespace] & string}`
}[keyof Messages]

let savedLocale: string | null = null
try {
  savedLocale = localStorage.getItem(STORAGE_KEYS.locale)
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

export function hasMessage(key: string): boolean {
  return i18n.global.te(key, 'zh-CN')
}

export function setLocale(locale: Locale): void {
  i18n.global.locale.value = locale
  try {
    localStorage.setItem(STORAGE_KEYS.locale, locale)
  } catch {
    // 存储不可用不影响本次切换。
  }
}

/** 恢复语言为系统默认（按浏览器语言重新解析） */
export function resetLocale(): void {
  setLocale(resolveLocale(null, navigator.language))
}

/** 运行期应用名按语言取配置；英文未单独配置时回退到英文词条，避免标签页标题露中文 */
function appTitle(): string {
  const configured = i18n.global.locale.value === 'en-US'
    ? import.meta.env?.VITE_APP_TITLE_EN
    : import.meta.env?.VITE_APP_TITLE
  return configured || t('common.appTitle')
}

export function pageTitle(titleKey?: MessageKey, title?: string, titleEn?: string): string {
  const base = appTitle()
  const page = resolveTitle(titleKey, title, titleEn)
  return page ? `${page} - ${base}` : base
}

/** 英文界面优先使用英文标题；无英文标题时走国际化键或标题原文 */
export function resolveTitle(titleKey?: MessageKey, title?: string, titleEn?: string): string {
  if (i18n.global.locale.value === 'en-US' && titleEn) return titleEn
  if (titleKey) return t(titleKey)
  return title ?? ''
}
