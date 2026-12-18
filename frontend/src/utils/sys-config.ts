export const SYS_CONFIG_GROUP_AUDIT = 'audit'
export const SYS_CONFIG_GROUP_UPLOAD = 'upload'
export const SYS_CONFIG_GROUP_LOGIN = 'login'

export const SYS_CONFIG_KEY_OPER_LOG_ENABLED = 'audit.oper-log.enabled'
export const SYS_CONFIG_KEY_LOGIN_LOG_ENABLED = 'audit.login-log.enabled'
export const SYS_CONFIG_KEY_UPLOAD_MAX_SIZE = 'file.upload.max-size'
export const SYS_CONFIG_KEY_UPLOAD_ALLOWED_EXTS = 'file.upload.allowed-exts'
export const SYS_CONFIG_KEY_AUTO_LOGIN_DAYS = 'auth.auto-login-days'
export const SYS_CONFIG_KEY_LOGIN_MAX_FAIL_COUNT = 'auth.login.max-fail-count'
export const SYS_CONFIG_KEY_LOGIN_LOCK_MINUTES = 'auth.login.lock-minutes'
export const SYS_CONFIG_KEY_PASSWORD_MIN_LENGTH = 'auth.password.min-length'

export const SYS_CONFIG_PERMISSION_LIST = 'config:list'
export const SYS_CONFIG_PERMISSION_EDIT = 'config:edit'

export type SysConfigGroup = 'audit' | 'upload' | 'login'

export interface SysConfigGroupMeta {
  id: SysConfigGroup
  titleKey: 'configPage.auditGroupTitle' | 'configPage.uploadGroupTitle' | 'configPage.loginGroupTitle'
  descriptionKey: 'configPage.auditGroupDesc' | 'configPage.uploadGroupDesc' | 'configPage.loginGroupDesc'
}

export const SYS_CONFIG_GROUPS: SysConfigGroupMeta[] = [
  {
    id: SYS_CONFIG_GROUP_AUDIT,
    titleKey: 'configPage.auditGroupTitle',
    descriptionKey: 'configPage.auditGroupDesc',
  },
  {
    id: SYS_CONFIG_GROUP_UPLOAD,
    titleKey: 'configPage.uploadGroupTitle',
    descriptionKey: 'configPage.uploadGroupDesc',
  },
  {
    id: SYS_CONFIG_GROUP_LOGIN,
    titleKey: 'configPage.loginGroupTitle',
    descriptionKey: 'configPage.loginGroupDesc',
  },
]

export type SysConfigSwitchKey =
  | typeof SYS_CONFIG_KEY_OPER_LOG_ENABLED
  | typeof SYS_CONFIG_KEY_LOGIN_LOG_ENABLED

export interface SysConfigSwitchItem {
  key: SysConfigSwitchKey
  group: SysConfigGroup
  titleKey: 'configPage.operLogTitle' | 'configPage.loginLogTitle'
  descriptionKey: 'configPage.operLogDesc' | 'configPage.loginLogDesc'
}

export const SYS_CONFIG_SWITCH_ITEMS: SysConfigSwitchItem[] = [
  {
    key: SYS_CONFIG_KEY_OPER_LOG_ENABLED,
    group: SYS_CONFIG_GROUP_AUDIT,
    titleKey: 'configPage.operLogTitle',
    descriptionKey: 'configPage.operLogDesc',
  },
  {
    key: SYS_CONFIG_KEY_LOGIN_LOG_ENABLED,
    group: SYS_CONFIG_GROUP_AUDIT,
    titleKey: 'configPage.loginLogTitle',
    descriptionKey: 'configPage.loginLogDesc',
  },
]

export type SysConfigInputKey =
  | typeof SYS_CONFIG_KEY_UPLOAD_MAX_SIZE
  | typeof SYS_CONFIG_KEY_UPLOAD_ALLOWED_EXTS
  | typeof SYS_CONFIG_KEY_AUTO_LOGIN_DAYS
  | typeof SYS_CONFIG_KEY_LOGIN_MAX_FAIL_COUNT
  | typeof SYS_CONFIG_KEY_LOGIN_LOCK_MINUTES
  | typeof SYS_CONFIG_KEY_PASSWORD_MIN_LENGTH

export type SysConfigInputKind = 'number' | 'string'

export interface SysConfigInputItem {
  key: SysConfigInputKey
  group: SysConfigGroup
  kind: SysConfigInputKind
  min?: number
  max?: number
  titleKey:
    | 'configPage.uploadMaxSizeTitle'
    | 'configPage.uploadAllowedExtsTitle'
    | 'configPage.autoLoginDaysTitle'
    | 'configPage.loginMaxFailCountTitle'
    | 'configPage.loginLockMinutesTitle'
    | 'configPage.passwordMinLengthTitle'
  descriptionKey:
    | 'configPage.uploadMaxSizeDesc'
    | 'configPage.uploadAllowedExtsDesc'
    | 'configPage.autoLoginDaysDesc'
    | 'configPage.loginMaxFailCountDesc'
    | 'configPage.loginLockMinutesDesc'
    | 'configPage.passwordMinLengthDesc'
  placeholderKey?: 'configPage.allowedExtsPlaceholder'
}

export const SYS_CONFIG_INPUT_ITEMS: SysConfigInputItem[] = [
  {
    key: SYS_CONFIG_KEY_UPLOAD_MAX_SIZE,
    group: SYS_CONFIG_GROUP_UPLOAD,
    kind: 'number',
    min: 1,
    max: 100,
    titleKey: 'configPage.uploadMaxSizeTitle',
    descriptionKey: 'configPage.uploadMaxSizeDesc',
  },
  {
    key: SYS_CONFIG_KEY_UPLOAD_ALLOWED_EXTS,
    group: SYS_CONFIG_GROUP_UPLOAD,
    kind: 'string',
    titleKey: 'configPage.uploadAllowedExtsTitle',
    descriptionKey: 'configPage.uploadAllowedExtsDesc',
    placeholderKey: 'configPage.allowedExtsPlaceholder',
  },
  {
    key: SYS_CONFIG_KEY_AUTO_LOGIN_DAYS,
    group: SYS_CONFIG_GROUP_LOGIN,
    kind: 'number',
    min: 1,
    max: 365,
    titleKey: 'configPage.autoLoginDaysTitle',
    descriptionKey: 'configPage.autoLoginDaysDesc',
  },
  {
    key: SYS_CONFIG_KEY_LOGIN_MAX_FAIL_COUNT,
    group: SYS_CONFIG_GROUP_LOGIN,
    kind: 'number',
    min: 0,
    max: 100,
    titleKey: 'configPage.loginMaxFailCountTitle',
    descriptionKey: 'configPage.loginMaxFailCountDesc',
  },
  {
    key: SYS_CONFIG_KEY_LOGIN_LOCK_MINUTES,
    group: SYS_CONFIG_GROUP_LOGIN,
    kind: 'number',
    min: 1,
    max: 1440,
    titleKey: 'configPage.loginLockMinutesTitle',
    descriptionKey: 'configPage.loginLockMinutesDesc',
  },
  {
    key: SYS_CONFIG_KEY_PASSWORD_MIN_LENGTH,
    group: SYS_CONFIG_GROUP_LOGIN,
    kind: 'number',
    min: 6,
    max: 64,
    titleKey: 'configPage.passwordMinLengthTitle',
    descriptionKey: 'configPage.passwordMinLengthDesc',
  },
]

export const SYS_CONFIG_MAX_STRING_LENGTH = 500
const EXT_PATTERN = /^[a-z0-9]{1,16}$/
const INTEGER_PATTERN = /^-?\d{1,9}$/

export function isConfigEnabled(value?: string | null): boolean {
  return value?.trim().toLowerCase() === 'true'
}

export type SysConfigNormalizeResult =
  | { ok: true; value: string }
  | { ok: false; reason: 'empty' | 'number' | 'range' | 'extFormat' | 'tooLong' }

export function normalizeSysConfigInput(key: SysConfigInputKey, raw: string): SysConfigNormalizeResult {
  const trimmed = raw.trim()
  if (!trimmed) return { ok: false, reason: 'empty' }
  if (key === SYS_CONFIG_KEY_UPLOAD_ALLOWED_EXTS) {
    const exts: string[] = []
    for (const part of trimmed.split(',')) {
      const ext = part.trim().toLowerCase()
      if (!ext) continue
      if (!EXT_PATTERN.test(ext)) return { ok: false, reason: 'extFormat' }
      if (!exts.includes(ext)) exts.push(ext)
    }
    if (!exts.length) return { ok: false, reason: 'empty' }
    const joined = exts.join(',')
    if (joined.length > SYS_CONFIG_MAX_STRING_LENGTH) return { ok: false, reason: 'tooLong' }
    return { ok: true, value: joined }
  }
  const item = SYS_CONFIG_INPUT_ITEMS.find(candidate => candidate.key === key)
  if (!item || item.kind === 'string') return { ok: true, value: trimmed }
  if (!INTEGER_PATTERN.test(trimmed)) return { ok: false, reason: 'number' }
  const parsed = Number(trimmed)
  if ((item.min !== undefined && parsed < item.min) || (item.max !== undefined && parsed > item.max)) {
    return { ok: false, reason: 'range' }
  }
  return { ok: true, value: String(parsed) }
}
