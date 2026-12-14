import type { JobDraft, JobUpdate, SysJob } from '../api/job'
import type { MessageKey } from '../i18n'

export const JOB_NAME_MAX = 64
export const JOB_REMARK_MAX = 255
export const JOB_PARAMS_MAX = 4000
const CRON_MACRO = /^@(yearly|annually|monthly|weekly|daily|midnight|hourly)$/i

export interface JobForm {
  jobName: string
  handlerKey: string
  cronExpression: string
  jobParams: string
  status: 0 | 1
  remark: string
}

export function newJobDraft(): JobForm {
  return { jobName: '', handlerKey: '', cronExpression: '', jobParams: '', status: 1, remark: '' }
}

export function jobDraftFrom(job: SysJob): JobForm {
  return {
    jobName: job.jobName,
    handlerKey: job.handlerKey,
    cronExpression: job.cronExpression,
    jobParams: job.jobParams ?? '',
    status: job.status,
    remark: job.remark ?? '',
  }
}

/** 折叠多余空白，后端会再做一次同样的规范化 */
export function normalizeCronText(value: string): string {
  return value.trim().replace(/\s+/g, ' ')
}

/** 前端只做粗校验（5/6 段或宏），最终合法性由后端 CronExpression 判定 */
export function isValidCronText(value: string): boolean {
  const text = normalizeCronText(value)
  if (!text) return false
  if (CRON_MACRO.test(text)) return true
  const fields = text.split(' ').length
  return fields === 5 || fields === 6
}

export function isValidJobParams(value: string): boolean {
  if (!value.trim()) return true
  try {
    JSON.parse(value)
    return true
  } catch {
    return false
  }
}

export function validateJobDraft(draft: JobForm): Partial<Record<keyof JobForm, MessageKey>> {
  const errors: Partial<Record<keyof JobForm, MessageKey>> = {}
  const name = draft.jobName.trim()
  if (!name || name.length > JOB_NAME_MAX) errors.jobName = 'job.nameInvalid'
  if (!draft.handlerKey.trim()) errors.handlerKey = 'job.handlerInvalid'
  if (!isValidCronText(draft.cronExpression)) errors.cronExpression = 'job.cronInvalid'
  if (!isValidJobParams(draft.jobParams)) errors.jobParams = 'job.paramsInvalid'
  else if (draft.jobParams.length > JOB_PARAMS_MAX) errors.jobParams = 'job.paramsTooLong'
  if (draft.status !== 0 && draft.status !== 1) errors.status = 'job.statusInvalid'
  if (draft.remark.length > JOB_REMARK_MAX) errors.remark = 'job.remarkInvalid'
  return errors
}

export function jobPayload(draft: JobForm): JobDraft {
  return {
    jobName: draft.jobName.trim(),
    handlerKey: draft.handlerKey.trim(),
    cronExpression: normalizeCronText(draft.cronExpression),
    jobParams: draft.jobParams.trim(),
    status: draft.status,
    remark: draft.remark.trim(),
  }
}

export function jobUpdatePayload(draft: JobForm, id: number): JobUpdate {
  return { ...jobPayload(draft), id }
}
