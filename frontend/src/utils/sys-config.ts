export const SYS_CONFIG_GROUP_AUDIT = 'audit'
export const SYS_CONFIG_KEY_OPER_LOG_ENABLED = 'audit.oper-log.enabled'
export const SYS_CONFIG_KEY_LOGIN_LOG_ENABLED = 'audit.login-log.enabled'
export const SYS_CONFIG_PERMISSION_LIST = 'config:list'
export const SYS_CONFIG_PERMISSION_EDIT = 'config:edit'

export type SysConfigSwitchKey =
  | typeof SYS_CONFIG_KEY_OPER_LOG_ENABLED
  | typeof SYS_CONFIG_KEY_LOGIN_LOG_ENABLED

export interface SysConfigSwitchItem {
  key: SysConfigSwitchKey
  titleKey: 'configPage.operLogTitle' | 'configPage.loginLogTitle'
  descriptionKey: 'configPage.operLogDesc' | 'configPage.loginLogDesc'
}

export const SYS_CONFIG_SWITCH_ITEMS: SysConfigSwitchItem[] = [
  {
    key: SYS_CONFIG_KEY_OPER_LOG_ENABLED,
    titleKey: 'configPage.operLogTitle',
    descriptionKey: 'configPage.operLogDesc',
  },
  {
    key: SYS_CONFIG_KEY_LOGIN_LOG_ENABLED,
    titleKey: 'configPage.loginLogTitle',
    descriptionKey: 'configPage.loginLogDesc',
  },
]

export function isConfigEnabled(value?: string | null): boolean {
  return value?.trim().toLowerCase() === 'true'
}
