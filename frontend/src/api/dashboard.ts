import { http } from '@/utils/request'

export interface DashboardDailyValue {
  date: string
  value: number
}

export interface DashboardTaskDaily {
  date: string
  success: number
  failed: number
  skipped: number
}

export interface DashboardTaskStat {
  total: number
  success: number
  failed: number
  skipped: number
  successRate: number | null
  avgDurationMs: number | null
  trend: DashboardTaskDaily[]
}

export interface DashboardAiDaily {
  date: string
  calls: number
  failed: number
  promptTokens: number
  completionTokens: number
}

export interface DashboardAiStat {
  calls: number
  success: number
  failed: number
  interrupted: number
  promptTokens: number
  completionTokens: number
  avgLatencyMs: number | null
  trend: DashboardAiDaily[]
}

export interface DashboardAiTopUser {
  userId: number
  username: string
  nickname: string
  calls: number
  promptTokens: number
  completionTokens: number
  totalTokens: number
}

export interface DashboardAnomaly {
  source: 'job' | 'ai' | 'login' | 'operation' | string
  level: 'error' | 'warning' | string
  summary: string
  time: string | null
}

export interface DashboardOverview {
  userTotal: number
  userNew7d: number
  userTrend: DashboardDailyValue[]
  onlineUsers: number
  task: DashboardTaskStat
  ai: DashboardAiStat
  aiTopUsers: DashboardAiTopUser[]
  recentAnomalies: DashboardAnomaly[]
  anomalyCount: number
  generatedAt: string
}

export const getDashboardOverviewApi = (): Promise<DashboardOverview> =>
  http.get('/dashboard/overview', undefined, { silentError: true })
