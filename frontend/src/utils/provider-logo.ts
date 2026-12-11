export function isValidLogoUrl(value: string): boolean {
  const trimmed = value.trim()
  return trimmed.startsWith('http://') || trimmed.startsWith('https://') || trimmed.startsWith('/')
}

export function normalizeLogoUrl(value?: string | null): string | null {
  const trimmed = value?.trim() ?? ''
  return isValidLogoUrl(trimmed) ? trimmed : null
}

export function logoInitial(name?: string | null): string {
  const [first] = Array.from(name?.trim() ?? '')
  return first ? first.toUpperCase() : '?'
}
