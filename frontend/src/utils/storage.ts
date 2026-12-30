const STORAGE_PREFIX = 'adm:'

export const STORAGE_KEYS = {
  locale: `${STORAGE_PREFIX}locale`,
  theme: `${STORAGE_PREFIX}theme`,
  accentColor: `${STORAGE_PREFIX}accent-color`,
  sidebarStyle: `${STORAGE_PREFIX}sidebar-style`,
  headerStyle: `${STORAGE_PREFIX}header-style`,
  inputBorder: `${STORAGE_PREFIX}input-border`,
  tabMode: `${STORAGE_PREFIX}tab-mode`,
  menuExpandMode: `${STORAGE_PREFIX}menu-expand-mode`,
  tokenName: `${STORAGE_PREFIX}token-name`,
  tokenValue: `${STORAGE_PREFIX}token-value`,
  lastUsername: `${STORAGE_PREFIX}last-username`,
  autoLogin: `${STORAGE_PREFIX}auto-login`,
  aiSelectedModel: `${STORAGE_PREFIX}ai-selected-model`,
  aiComposerHeight: `${STORAGE_PREFIX}ai-composer-height`,
  lastRoutePath: `${STORAGE_PREFIX}last-route-path`,
} as const
