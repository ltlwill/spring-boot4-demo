export function formatSuccessRate(value: number | null | undefined): string {
  if (value === null || value === undefined || !Number.isFinite(value)) return '—'
  const rounded = Math.round(value * 10) / 10
  return `${Number.isInteger(rounded) ? rounded : rounded.toFixed(1)}%`
}

export function formatDuration(value: number | null | undefined): string {
  if (value === null || value === undefined || !Number.isFinite(value) || value < 0) return '—'
  if (value < 1000) return `${Math.round(value)} ms`
  return `${(value / 1000).toFixed(2)} s`
}

export function formatTrendLabel(date: string): string {
  const parts = date.split('-')
  if (parts.length !== 3) return date
  return `${parts[1]}-${parts[2]}`
}

export function formatTrendLabels(trend: readonly { date: string }[]): string[] {
  return trend.map((item) => formatTrendLabel(item.date))
}

export function anomalySourceKey(source: string): 'dashboard.anomalyJob' | 'dashboard.anomalyAi' | 'dashboard.anomalyLogin' | 'dashboard.anomalyOperation' | 'dashboard.anomalyOther' {
  switch (source) {
    case 'job':
      return 'dashboard.anomalyJob'
    case 'ai':
      return 'dashboard.anomalyAi'
    case 'login':
      return 'dashboard.anomalyLogin'
    case 'operation':
      return 'dashboard.anomalyOperation'
    default:
      return 'dashboard.anomalyOther'
  }
}
