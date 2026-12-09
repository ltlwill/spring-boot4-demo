const HEX_PATTERN = /^#[0-9a-f]{6}$/i

export function isHexColor(value: string): boolean {
  return HEX_PATTERN.test(value)
}

function channels(hex: string): [number, number, number] {
  return [
    Number.parseInt(hex.slice(1, 3), 16),
    Number.parseInt(hex.slice(3, 5), 16),
    Number.parseInt(hex.slice(5, 7), 16),
  ]
}

function toHex(value: number): string {
  return Math.round(Math.min(255, Math.max(0, value))).toString(16).padStart(2, '0')
}

/** 按权重把 from 混向 to（0 = from，1 = to） */
export function mixHex(from: string, to: string, weight: number): string {
  const [r1, g1, b1] = channels(from)
  const [r2, g2, b2] = channels(to)
  return `#${toHex(r1 + (r2 - r1) * weight)}${toHex(g1 + (g2 - g1) * weight)}${toHex(b1 + (b2 - b1) * weight)}`
}

/** 按 YIQ 亮度为背景色挑选可读的前景色 */
export function readableContent(hex: string): string {
  const [r, g, b] = channels(hex)
  const yiq = (r * 299 + g * 587 + b * 114) / 1000
  return yiq >= 150 ? '#18181b' : '#ffffff'
}

export function withAlpha(hex: string, alpha: number): string {
  const [r, g, b] = channels(hex)
  return `rgba(${r}, ${g}, ${b}, ${alpha})`
}
