import type { SysRole } from '@/api/role'
import { i18n } from '@/i18n'

type RoleNameSource = Pick<SysRole, 'roleName'> & { roleNameEn?: string | null }

/** 英文界面优先显示英文名称，未配置时回退中文名称 */
export function roleDisplayName(role: RoleNameSource): string {
  return i18n.global.locale.value === 'en-US' ? role.roleNameEn?.trim() || role.roleName : role.roleName
}
