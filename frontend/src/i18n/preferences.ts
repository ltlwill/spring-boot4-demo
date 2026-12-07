export type Locale = 'zh-CN' | 'en-US'

export function resolveLocale(saved: string | null, browserLanguage: string): Locale {
  if (saved === 'zh-CN' || saved === 'en-US') {
    return saved
  }
  return browserLanguage.toLowerCase().split('-')[0] === 'en' ? 'en-US' : 'zh-CN'
}
