import { http } from '@/utils/request'
import type { PageQuery, PageResult } from './user'

export type JobStatus = 0 | 1
export type JobRunStatus = 0 | 1 | 2

export interface SysJob {
  id: number
  jobName: string
  handlerKey: string
  cronExpression: string
  jobParams?: string | null
  status: JobStatus
  remark?: string | null
  lastRunTime?: string | null
  lastRunStatus?: JobRunStatus | null
  lastRunMessage?: string | null
  nextRunTime?: string | null
  createTime?: string
  updateTime?: string
}

export interface JobDraft {
  jobName: string
  handlerKey: string
  cronExpression: string
  jobParams?: string
  status: JobStatus
  remark?: string
}

export type JobUpdate = JobDraft & { id: number }

export interface JobHandlerOption {
  value: string
  labelZh: string
  labelEn: string
}

export interface SysJobLog {
  id: number
  jobId: number
  jobName: string
  handlerKey: string
  status: JobRunStatus
  message?: string | null
  startTime?: string | null
  endTime?: string | null
  durationMs?: number | null
}

export interface JobPageQuery extends PageQuery {
  jobName?: string
  status?: JobStatus
}

export interface JobLogPageQuery extends PageQuery {
  id: number
}

export const pageJobsApi = (params: JobPageQuery): Promise<PageResult<SysJob>> =>
  http.get('/jobs/page', { ...params })

export const loadJobHandlersApi = (): Promise<JobHandlerOption[]> =>
  http.get('/jobs/handlers')

export const createJobApi = (data: JobDraft): Promise<boolean> =>
  http.post('/jobs', data)

export const updateJobApi = (data: JobUpdate): Promise<boolean> =>
  http.put('/jobs', data)

export const deleteJobApi = (id: number): Promise<boolean> =>
  http.delete(`/jobs/${id}`)

export const updateJobStatusApi = (id: number, status: JobStatus): Promise<boolean> =>
  http.put(`/jobs/${id}/status`, { status })

export const runJobApi = (id: number): Promise<boolean> =>
  http.post(`/jobs/${id}/run`)

export const pageJobLogsApi = (params: JobLogPageQuery): Promise<PageResult<SysJobLog>> =>
  http.get(`/jobs/${params.id}/logs`, { current: params.current, size: params.size })
