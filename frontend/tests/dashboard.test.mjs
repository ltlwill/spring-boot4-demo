import assert from 'node:assert/strict'
import { test } from 'node:test'

const { resolveGreetingKey } = await import('../src/views/dashboard/greeting.ts')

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
