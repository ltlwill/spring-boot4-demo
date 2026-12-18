import assert from 'node:assert/strict'
import { test } from 'node:test'
import {
  SYS_CONFIG_KEY_LOGIN_LOG_ENABLED,
  SYS_CONFIG_KEY_OPER_LOG_ENABLED,
  SYS_CONFIG_SWITCH_ITEMS,
  isConfigEnabled,
} from '../src/utils/sys-config.ts'

test('system settings exposes only the two audit runtime switches in order', () => {
  assert.deepEqual(
    SYS_CONFIG_SWITCH_ITEMS.map(item => item.key),
    [SYS_CONFIG_KEY_OPER_LOG_ENABLED, SYS_CONFIG_KEY_LOGIN_LOG_ENABLED],
  )
})

test('boolean config values parse strictly and fall back to disabled for invalid input', () => {
  assert.equal(isConfigEnabled('true'), true)
  assert.equal(isConfigEnabled(' TRUE '), true)
  assert.equal(isConfigEnabled('false'), false)
  assert.equal(isConfigEnabled('1'), false)
  assert.equal(isConfigEnabled(''), false)
  assert.equal(isConfigEnabled(null), false)
  assert.equal(isConfigEnabled(undefined), false)
})
