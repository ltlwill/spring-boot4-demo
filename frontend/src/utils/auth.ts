import { STORAGE_KEYS } from './storage.ts'

function sessionStorageOrNull(): Storage | null {
  return typeof sessionStorage === 'undefined' ? null : sessionStorage
}

function tokenStorage(): Storage | null {
  if (localStorage.getItem(STORAGE_KEYS.tokenValue)) return localStorage
  const session = sessionStorageOrNull()
  return session?.getItem(STORAGE_KEYS.tokenValue) ? session : null
}

export function getTokenName(): string {
  return tokenStorage()?.getItem(STORAGE_KEYS.tokenName) || 'satoken'
}

export function getTokenValue(): string {
  return tokenStorage()?.getItem(STORAGE_KEYS.tokenValue) || ''
}

export function setToken(tokenName: string, tokenValue: string, persistent = true): void {
  const target = persistent ? localStorage : sessionStorageOrNull() ?? localStorage
  const other = persistent ? sessionStorageOrNull() : localStorage
  other?.removeItem(STORAGE_KEYS.tokenName)
  other?.removeItem(STORAGE_KEYS.tokenValue)
  target.setItem(STORAGE_KEYS.tokenName, tokenName)
  target.setItem(STORAGE_KEYS.tokenValue, tokenValue)
}

export function clearToken(): void {
  for (const storage of [localStorage, sessionStorageOrNull()]) {
    storage?.removeItem(STORAGE_KEYS.tokenName)
    storage?.removeItem(STORAGE_KEYS.tokenValue)
  }
}

export function hasToken(): boolean {
  return getTokenValue() !== ''
}

export function isTokenPersistent(): boolean {
  return tokenStorage() === localStorage
}

export function getLastUsername(): string {
  return localStorage.getItem(STORAGE_KEYS.lastUsername) || ''
}

export function setLastUsername(username: string): void {
  const value = username.trim()
  if (value) localStorage.setItem(STORAGE_KEYS.lastUsername, value)
}

export function getAutoLoginPreference(): boolean {
  return localStorage.getItem(STORAGE_KEYS.autoLogin) === '1'
}

export function setAutoLoginPreference(checked: boolean): void {
  if (checked) {
    localStorage.setItem(STORAGE_KEYS.autoLogin, '1')
  } else {
    localStorage.removeItem(STORAGE_KEYS.autoLogin)
  }
}
