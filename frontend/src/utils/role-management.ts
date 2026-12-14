import type { RoleDraft, RoleUpdate, SysRole } from '../api/role'
import type { MessageKey } from '../i18n'

export function newRoleDraft(): RoleDraft {
  return { roleName: '', roleNameEn: '', roleCode: '', status: 1, sortOrder: 0, remark: '' }
}

export function roleDraftFrom(role: SysRole): RoleDraft {
  return {
    roleName: role.roleName,
    roleNameEn: role.roleNameEn ?? '',
    roleCode: role.roleCode,
    status: role.status,
    sortOrder: role.sortOrder,
    remark: role.remark ?? '',
  }
}

export function validateRoleDraft(draft: RoleDraft): Partial<Record<keyof RoleDraft, MessageKey>> {
  const errors: Partial<Record<keyof RoleDraft, MessageKey>> = {}
  if (!draft.roleName.trim() || draft.roleName.trim().length > 64) errors.roleName = 'role.nameInvalid'
  if ((draft.roleNameEn ?? '').trim().length > 64) errors.roleNameEn = 'role.nameEnInvalid'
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
    roleNameEn: (draft.roleNameEn ?? '').trim(),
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

export function isAdminAssignmentLocked(roles: SysRole[], userId: number, actorRoles: string[]): boolean {
  return roles.some(role => role.roleCode === 'admin' && role.status === 1 && !canToggleRole(role, [], userId, actorRoles))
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

export type RoleGroupKey = 'selected' | 'enabled' | 'disabled'

export interface RoleGroup {
  key: RoleGroupKey
  roles: SysRole[]
}

export function filterRoles(roles: SysRole[], query: string): SysRole[] {
  const keyword = query.trim().toLowerCase()
  if (!keyword) return roles
  return roles.filter(role =>
    role.roleName.toLowerCase().includes(keyword)
    || (role.roleNameEn ?? '').toLowerCase().includes(keyword)
    || role.roleCode.toLowerCase().includes(keyword))
}

export function groupRolesForAssignment(roles: SysRole[], selected: number[]): RoleGroup[] {
  const picked = new Set(selected)
  const groups: RoleGroup[] = [
    { key: 'selected', roles: [] },
    { key: 'enabled', roles: [] },
    { key: 'disabled', roles: [] },
  ]
  for (const role of roles) {
    const group = picked.has(role.id) ? groups[0] : role.status === 1 ? groups[1] : groups[2]
    group.roles.push(role)
  }
  return groups.filter(group => group.roles.length > 0)
}

export function canGrantPermissions(selected: string[], actorRoles: string[], actorPermissions: string[]): boolean {
  return actorRoles.includes('admin') || selected.every(permission => actorPermissions.includes(permission))
}

const PASSWORD_PATTERN = /^(?=.*[A-Za-z])(?=.*\d).{6,64}$/

export type PasswordStrength = 'weak' | 'medium' | 'strong'

export function passwordStrength(password: string): PasswordStrength | undefined {
  if (!password) return undefined
  if (!PASSWORD_PATTERN.test(password)) return 'weak'
  const varied = /[a-z]/.test(password) && /[A-Z]/.test(password) || /[^A-Za-z0-9]/.test(password)
  return password.length >= 10 && varied ? 'strong' : 'medium'
}

export function passwordStrengthError(password: string): MessageKey | undefined {
  return PASSWORD_PATTERN.test(password) ? undefined : 'user.passwordWeak'
}

export function passwordError(password: string, confirm: string): MessageKey | undefined {
  const strength = passwordStrengthError(password)
  if (strength) return strength
  return password !== confirm ? 'user.passwordMismatch' : undefined
}
