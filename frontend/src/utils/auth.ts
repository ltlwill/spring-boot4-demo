const TOKEN_NAME_KEY = 'app_token_name'
const TOKEN_VALUE_KEY = 'app_token_value'
const DEFAULT_TOKEN_NAME = 'satoken'

export function getTokenName(): string {
  return localStorage.getItem(TOKEN_NAME_KEY) || DEFAULT_TOKEN_NAME
}

export function getTokenValue(): string {
  return localStorage.getItem(TOKEN_VALUE_KEY) || ''
}

export function setToken(tokenName: string, tokenValue: string): void {
  localStorage.setItem(TOKEN_NAME_KEY, tokenName)
  localStorage.setItem(TOKEN_VALUE_KEY, tokenValue)
}

export function clearToken(): void {
  localStorage.removeItem(TOKEN_NAME_KEY)
  localStorage.removeItem(TOKEN_VALUE_KEY)
}

export function hasToken(): boolean {
  return getTokenValue() !== ''
}
