import assert from 'node:assert/strict'
import { test } from 'node:test'
import {
  buildLoginLogQuery,
  buildOperLogQuery,
  readExportError,
  saveBlob,
  timeRangeQuery,
} from '../src/utils/audit-log.ts'

const start = new Date(2026, 0, 2, 10, 30, 15).getTime()
const end = new Date(2026, 0, 3, 23, 59, 59).getTime()

test('time range converts picker timestamps to backend date-time strings', () => {
  assert.deepEqual(timeRangeQuery([start, end]), {
    startTime: '2026-01-02 10:30:15',
    endTime: '2026-01-03 23:59:59',
  })
  assert.deepEqual(timeRangeQuery(null), {})
  assert.deepEqual(timeRangeQuery([Number.NaN, end]), {})
})

test('operation log query trims text and omits empty filters', () => {
  assert.deepEqual(buildOperLogQuery(
    { username: '  admin ', module: '   ', operType: '1', status: '0' },
    null,
  ), {
    username: 'admin',
    operType: 1,
    status: 0,
  })
  assert.deepEqual(buildOperLogQuery(
    { username: '', module: '用户管理', operType: '', status: '' },
    [start, end],
  ), {
    module: '用户管理',
    startTime: '2026-01-02 10:30:15',
    endTime: '2026-01-03 23:59:59',
  })
})

test('login log query converts enums and drops invalid values', () => {
  assert.deepEqual(buildLoginLogQuery(
    { username: ' rea ', eventType: '2', authType: 'x', status: '1' },
    null,
  ), {
    username: 'rea',
    eventType: 2,
    status: 1,
  })
  assert.deepEqual(buildLoginLogQuery(
    { username: '', eventType: '', authType: '3', status: '' },
    null,
  ), { authType: 3 })
})

test('export error blobs are decoded while CSV blobs pass through', async () => {
  const json = new Blob([JSON.stringify({ code: 403, message: '没有操作权限' })], {
    type: 'application/json;charset=utf-8',
  })
  assert.equal(await readExportError(json), '没有操作权限')

  const broken = new Blob(['not json'], { type: 'application/json' })
  assert.equal(await readExportError(broken), '')

  const csv = new Blob(['\uFEFFa,b'], { type: 'text/csv' })
  assert.equal(await readExportError(csv), null)
})

test('saveBlob creates and revokes a temporary object url', () => {
  const calls = []
  const originalCreate = URL.createObjectURL
  const originalRevoke = URL.revokeObjectURL
  const originalDocument = globalThis.document
  URL.createObjectURL = () => 'blob:mock'
  URL.revokeObjectURL = (url) => calls.push(['revoke', url])
  globalThis.document = {
    body: {
      appendChild: (node) => calls.push(['append', node.download, node.href]),
    },
    createElement: () => ({
      href: '',
      download: '',
      click() { calls.push(['click']) },
      remove() { calls.push(['remove']) },
    }),
  }
  try {
    saveBlob(new Blob(['x']), 'oper-logs.csv')
  } finally {
    URL.createObjectURL = originalCreate
    URL.revokeObjectURL = originalRevoke
    globalThis.document = originalDocument
  }
  assert.deepEqual(calls, [
    ['append', 'oper-logs.csv', 'blob:mock'],
    ['click'],
    ['remove'],
    ['revoke', 'blob:mock'],
  ])
})
