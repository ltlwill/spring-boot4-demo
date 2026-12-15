const TOKEN_NAME_KEY = 'app_token_name'
const TOKEN_VALUE_KEY = 'app_token_value'
const LAST_USERNAME_KEY = 'app-last-username'
const AUTO_LOGIN_KEY = 'app-auto-login'
const LEGACY_PASSWORD_KEY = 'app-remembered-password'
const DEFAULT_TOKEN_NAME = 'satoken'

function sessionStorageOrNull(): Storage | null {
  return typeof sessionStorage === 'undefined' ? null : sessionStorage
}

function tokenStorage(): Storage | null {
  if (localStorage.getItem(TOKEN_VALUE_KEY)) return localStorage
  const session = sessionStorageOrNull()
  return session?.getItem(TOKEN_VALUE_KEY) ? session : null
}

export function getTokenName(): string {
  return tokenStorage()?.getItem(TOKEN_NAME_KEY) || DEFAULT_TOKEN_NAME
}

export function getTokenValue(): string {
  return tokenStorage()?.getItem(TOKEN_VALUE_KEY) || ''
}

export function setToken(tokenName: string, tokenValue: string, persistent = true): void {
  const target = persistent ? localStorage : sessionStorageOrNull() ?? localStorage
  const other = persistent ? sessionStorageOrNull() : localStorage
  other?.removeItem(TOKEN_NAME_KEY)
  other?.removeItem(TOKEN_VALUE_KEY)
  target.setItem(TOKEN_NAME_KEY, tokenName)
  target.setItem(TOKEN_VALUE_KEY, tokenValue)
}

export function clearToken(): void {
  for (const storage of [localStorage, sessionStorageOrNull()]) {
    storage?.removeItem(TOKEN_NAME_KEY)
    storage?.removeItem(TOKEN_VALUE_KEY)
  }
}

export function hasToken(): boolean {
  return getTokenValue() !== ''
}

export function clearLegacyCredential(): void {
  localStorage.removeItem(LEGACY_PASSWORD_KEY)
}

export function getLastUsername(): string {
  return localStorage.getItem(LAST_USERNAME_KEY) || ''
}

export function setLastUsername(username: string): void {
  const value = username.trim()
  if (value) localStorage.setItem(LAST_USERNAME_KEY, value)
}

export function getAutoLoginPreference(): boolean {
  return localStorage.getItem(AUTO_LOGIN_KEY) === '1'
}

export function setAutoLoginPreference(checked: boolean): void {
  if (checked) {
    localStorage.setItem(AUTO_LOGIN_KEY, '1')
  } else {
    localStorage.removeItem(AUTO_LOGIN_KEY)
  }
}
