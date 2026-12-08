import type { RoleDraft, RoleUpdate, SysRole } from '../api/role'
import type { MessageKey } from '../i18n'

export function newRoleDraft(): RoleDraft {
  return { roleName: '', roleCode: '', status: 1, sortOrder: 0, remark: '' }
}

export function validateRoleDraft(draft: RoleDraft): Partial<Record<keyof RoleDraft, MessageKey>> {
  const errors: Partial<Record<keyof RoleDraft, MessageKey>> = {}
  if (!draft.roleName.trim() || draft.roleName.trim().length > 64) errors.roleName = 'role.nameInvalid'
  if (!/^[a-z][a-z0-9:_-]{0,63}$/.test(draft.roleCode)) errors.roleCode = 'role.codeInvalid'
  if (draft.status !== 0 && draft.status !== 1) errors.status = 'role.statusInvalid'
  if (!Number.isInteger(draft.sortOrder) || draft.sortOrder < 0 || draft.sortOrder > 9999) errors.sortOrder = 'role.sortInvalid'
  if ((draft.remark?.length ?? 0) > 255) errors.remark = 'role.remarkInvalid'
  return errors
}

export function rolePayload(draft: RoleDraft, original: SysRole): RoleUpdate
export function rolePayload(draft: RoleDraft): RoleDraft
export function rolePayload(draft: RoleDraft, original?: SysRole): RoleDraft | RoleUpdate {
  const builtin = original?.roleCode === 'admin'
  return {
    ...(original ? { id: original.id, version: original.version } : {}),
    roleName: draft.roleName.trim(),
    roleCode: builtin ? 'admin' : draft.roleCode,
    status: builtin ? 1 : draft.status,
    sortOrder: draft.sortOrder,
    remark: draft.remark?.trim() ?? '',
  }
}

export function canManageRole(role: SysRole): boolean {
  return role.roleCode !== 'admin'
}

export function canDeleteUser(user: { id?: number }): boolean {
  return user.id !== undefined && user.id !== 1
}

export function userStatusPayload(user: { id?: number; status?: number }): number | undefined {
  return user.id === 1 ? 1 : user.status
}

export function canToggleRole(role: SysRole, selected: number[], userId: number, actorRoles: string[]): boolean {
  if (role.roleCode === 'admin' && (userId === 1 || !actorRoles.includes('admin'))) return false
  return role.status === 1 || selected.includes(role.id)
}

export function roleSelectionError(selected: number[], original: number[], options: SysRole[], userId: number, actorRoles: string[]): MessageKey | undefined {
  const admin = options.find(role => role.roleCode === 'admin')
  if (userId === 1 && (!admin || !selected.includes(admin.id))) return 'assignment.adminRequired'
  if (admin && !actorRoles.includes('admin') && selected.includes(admin.id) !== original.includes(admin.id)) return 'assignment.adminOnly'
  if (selected.some(id => {
    const role = options.find(item => item.id === id)
    return !role || (role.status === 0 && !original.includes(id))
  })) return 'assignment.unavailable'
}

export function canGrantPermissions(selected: string[], actorRoles: string[], actorPermissions: string[]): boolean {
  return actorRoles.includes('admin') || selected.every(permission => actorPermissions.includes(permission))
}

export function passwordError(password: string, confirm: string): MessageKey | undefined {
  if (password.length < 6 || password.length > 64) return 'user.passwordRequired'
  if (password !== confirm) return 'user.passwordMismatch'
  return undefined
}
