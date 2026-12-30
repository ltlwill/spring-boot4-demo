import assert from 'node:assert/strict'
import { test } from 'node:test'

const { resolveGreetingKey } = await import('../src/views/dashboard/greeting.ts')
const {
  anomalySourceKey,
  formatDuration,
  formatSuccessRate,
  formatTrendLabel,
  formatTrendLabels,
} = await import('../src/views/dashboard/format.ts')

test('greeting maps morning, afternoon and evening hours', () => {
  for (const hour of [5, 8, 11]) {
    assert.equal(resolveGreetingKey(hour), 'dashboard.greetingMorning', `hour ${hour}`)
  }
  for (const hour of [12, 15, 17]) {
    assert.equal(resolveGreetingKey(hour), 'dashboard.greetingAfternoon', `hour ${hour}`)
  }
  for (const hour of [18, 21, 23, 0, 4]) {
    assert.equal(resolveGreetingKey(hour), 'dashboard.greetingEvening', `hour ${hour}`)
  }
})

test('success rate keeps at most one decimal and handles missing data', () => {
  assert.equal(formatSuccessRate(null), '—')
  assert.equal(formatSuccessRate(undefined), '—')
  assert.equal(formatSuccessRate(Number.NaN), '—')
  assert.equal(formatSuccessRate(0), '0%')
  assert.equal(formatSuccessRate(100), '100%')
  assert.equal(formatSuccessRate(83.333), '83.3%')
  assert.equal(formatSuccessRate(83.96), '84%')
})

test('duration switches from milliseconds to seconds', () => {
  assert.equal(formatDuration(null), '—')
  assert.equal(formatDuration(-1), '—')
  assert.equal(formatDuration(Number.POSITIVE_INFINITY), '—')
  assert.equal(formatDuration(0), '0 ms')
  assert.equal(formatDuration(86.4), '86 ms')
  assert.equal(formatDuration(999), '999 ms')
  assert.equal(formatDuration(1500), '1.50 s')
})

test('trend dates shorten to month-day and pass through unexpected formats', () => {
  assert.equal(formatTrendLabel('2026-12-30'), '12-30')
  assert.equal(formatTrendLabel('bad-date'), 'bad-date')
  assert.deepEqual(
    formatTrendLabels([{ date: '2026-12-29' }, { date: '2026-12-30' }]),
    ['12-29', '12-30'],
  )
})

test('anomaly sources map to dashboard labels', () => {
  assert.equal(anomalySourceKey('job'), 'dashboard.anomalyJob')
  assert.equal(anomalySourceKey('ai'), 'dashboard.anomalyAi')
  assert.equal(anomalySourceKey('login'), 'dashboard.anomalyLogin')
  assert.equal(anomalySourceKey('operation'), 'dashboard.anomalyOperation')
  assert.equal(anomalySourceKey('others'), 'dashboard.anomalyOther')
})
