/** 毫秒转秒文本：保留一位小数并去掉无意义的 .0，例如 2500 → '2.5'、60000 → '60' */
export function formatSeconds(ms: number): string {
  if (!Number.isFinite(ms) || ms <= 0) return '0'
  return String(Math.round(ms / 100) / 10)
}
