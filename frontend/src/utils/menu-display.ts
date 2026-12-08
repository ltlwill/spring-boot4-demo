import type { SysMenu } from '@/api/menu'
import { hasMessage, i18n, t } from '@/i18n'
import type { MessageKey } from '@/i18n'

type MenuNameSource = Pick<SysMenu, 'menuName' | 'i18nKey'> & { menuNameEn?: string | null }

/** 英文界面优先用英文名称，其次走内置文案键，最后回退菜单名称原文 */
export function menuDisplayName(menu: MenuNameSource): string {
  if (i18n.global.locale.value === 'en-US' && menu.menuNameEn) return menu.menuNameEn
  if (menu.i18nKey && hasMessage(menu.i18nKey)) return t(menu.i18nKey as MessageKey)
  return menu.menuName
}
