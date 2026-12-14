import assert from 'node:assert/strict'
import { test } from 'node:test'
import {
  isValidCronText,
  isValidJobParams,
  jobDraftFrom,
  jobPayload,
  jobUpdatePayload,
  newJobDraft,
  normalizeCronText,
  validateJobDraft,
} from '../src/utils/job.ts'

const sysJob = {
  id: 7,
  jobName: '演示任务',
  handlerKey: 'demoTick',
  cronExpression: '0 */5 * * * *',
  jobParams: '{"source":"seed"}',
  status: 1,
  remark: '示例',
  lastRunStatus: null,
  nextRunTime: null,
}

test('new drafts default to enabled and empty fields', () => {
  assert.deepEqual(newJobDraft(), {
    jobName: '',
    handlerKey: '',
    cronExpression: '',
    jobParams: '',
    status: 1,
    remark: '',
  })
})

test('existing jobs map null params and remarks to empty strings', () => {
  const form = jobDraftFrom({ ...sysJob, jobParams: null, remark: null })
  assert.equal(form.jobParams, '')
  assert.equal(form.remark, '')
  assert.equal(form.handlerKey, 'demoTick')
})

test('cron validation accepts six and five fields plus macros', () => {
  assert.equal(normalizeCronText('  */5   * * * * * '), '*/5 * * * * *')
  for (const value of [
    '*/5 * * * * *',
    '0 0 12 * * ?',
    '*/5 * * * *',
    '@daily',
    '@HOURLY',
    '@yearly',
  ]) {
    assert.equal(isValidCronText(value), true, value)
  }
  for (const value of ['', '   ', '0 0 * *', '0 0 0 * * * *', 'not a cron', '@sometimes']) {
    assert.equal(isValidCronText(value), false, value)
  }
})

test('job params must be blank or valid JSON', () => {
  assert.equal(isValidJobParams(''), true)
  assert.equal(isValidJobParams('{"a":1}'), true)
  assert.equal(isValidJobParams('[1,2]'), true)
  assert.equal(isValidJobParams('{"a":'), false)
})

test('draft validation points at each invalid field', () => {
  const draft = newJobDraft()
  const errors = validateJobDraft(draft)
  assert.equal(errors.jobName, 'job.nameInvalid')
  assert.equal(errors.handlerKey, 'job.handlerInvalid')
  assert.equal(errors.cronExpression, 'job.cronInvalid')

  const valid = { ...newJobDraft(), jobName: '演示', handlerKey: 'demoTick', cronExpression: '@daily' }
  assert.deepEqual(validateJobDraft(valid), {})

  assert.equal(validateJobDraft({ ...valid, jobParams: 'bad' }).jobParams, 'job.paramsInvalid')
  assert.equal(validateJobDraft({ ...valid, remark: 'x'.repeat(256) }).remark, 'job.remarkInvalid')
  assert.equal(validateJobDraft({ ...valid, jobName: 'x'.repeat(65) }).jobName, 'job.nameInvalid')
})

test('payloads trim fields and keep the cron normalized', () => {
  const draft = {
    jobName: '  演示  ',
    handlerKey: ' demoTick ',
    cronExpression: '  0   */5 * * * * ',
    jobParams: ' {"a":1} ',
    status: 0,
    remark: ' 备注 ',
  }
  assert.deepEqual(jobPayload(draft), {
    jobName: '演示',
    handlerKey: 'demoTick',
    cronExpression: '0 */5 * * * *',
    jobParams: '{"a":1}',
    status: 0,
    remark: '备注',
  })
  assert.deepEqual(jobUpdatePayload(draft, 9), { ...jobPayload(draft), id: 9 })
})
