import assert from 'node:assert/strict'
import { test } from 'node:test'
import {
  SYS_CONFIG_GROUP_AUDIT,
  SYS_CONFIG_GROUP_LOGIN,
  SYS_CONFIG_GROUP_UPLOAD,
  SYS_CONFIG_GROUPS,
  SYS_CONFIG_KEY_AUTO_LOGIN_DAYS,
  SYS_CONFIG_KEY_LOGIN_LOCK_MINUTES,
  SYS_CONFIG_KEY_LOGIN_LOG_ENABLED,
  SYS_CONFIG_KEY_LOGIN_MAX_FAIL_COUNT,
  SYS_CONFIG_KEY_OPER_LOG_ENABLED,
  SYS_CONFIG_KEY_PASSWORD_MIN_LENGTH,
  SYS_CONFIG_KEY_UPLOAD_ALLOWED_EXTS,
  SYS_CONFIG_KEY_UPLOAD_MAX_SIZE,
  SYS_CONFIG_INPUT_ITEMS,
  SYS_CONFIG_SWITCH_ITEMS,
  isConfigEnabled,
  normalizeSysConfigInput,
} from '../src/utils/sys-config.ts'

test('system settings groups are ordered as audit, upload and sign-in policy', () => {
  assert.deepEqual(
    SYS_CONFIG_GROUPS.map(group => group.id),
    [SYS_CONFIG_GROUP_AUDIT, SYS_CONFIG_GROUP_UPLOAD, SYS_CONFIG_GROUP_LOGIN],
  )
})

test('system settings exposes the two audit runtime switches in order', () => {
  assert.deepEqual(
    SYS_CONFIG_SWITCH_ITEMS.map(item => item.key),
    [SYS_CONFIG_KEY_OPER_LOG_ENABLED, SYS_CONFIG_KEY_LOGIN_LOG_ENABLED],
  )
  assert.ok(SYS_CONFIG_SWITCH_ITEMS.every(item => item.group === SYS_CONFIG_GROUP_AUDIT))
})

test('system settings exposes upload and sign-in parameters in order', () => {
  assert.deepEqual(
    SYS_CONFIG_INPUT_ITEMS.map(item => item.key),
    [
      SYS_CONFIG_KEY_UPLOAD_MAX_SIZE,
      SYS_CONFIG_KEY_UPLOAD_ALLOWED_EXTS,
      SYS_CONFIG_KEY_AUTO_LOGIN_DAYS,
      SYS_CONFIG_KEY_LOGIN_MAX_FAIL_COUNT,
      SYS_CONFIG_KEY_LOGIN_LOCK_MINUTES,
      SYS_CONFIG_KEY_PASSWORD_MIN_LENGTH,
    ],
  )
  assert.deepEqual(
    SYS_CONFIG_INPUT_ITEMS.map(item => item.group),
    [
      SYS_CONFIG_GROUP_UPLOAD,
      SYS_CONFIG_GROUP_UPLOAD,
      SYS_CONFIG_GROUP_LOGIN,
      SYS_CONFIG_GROUP_LOGIN,
      SYS_CONFIG_GROUP_LOGIN,
      SYS_CONFIG_GROUP_LOGIN,
    ],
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

test('numeric config values validate integer and range then normalize', () => {
  assert.deepEqual(normalizeSysConfigInput(SYS_CONFIG_KEY_UPLOAD_MAX_SIZE, ' 050 '), { ok: true, value: '50' })
  assert.deepEqual(normalizeSysConfigInput(SYS_CONFIG_KEY_UPLOAD_MAX_SIZE, ''), { ok: false, reason: 'empty' })
  assert.deepEqual(normalizeSysConfigInput(SYS_CONFIG_KEY_UPLOAD_MAX_SIZE, 'abc'), { ok: false, reason: 'number' })
  assert.deepEqual(normalizeSysConfigInput(SYS_CONFIG_KEY_UPLOAD_MAX_SIZE, '1.5'), { ok: false, reason: 'number' })
  assert.deepEqual(normalizeSysConfigInput(SYS_CONFIG_KEY_UPLOAD_MAX_SIZE, '0'), { ok: false, reason: 'range' })
  assert.deepEqual(normalizeSysConfigInput(SYS_CONFIG_KEY_UPLOAD_MAX_SIZE, '101'), { ok: false, reason: 'range' })
  assert.deepEqual(normalizeSysConfigInput(SYS_CONFIG_KEY_LOGIN_MAX_FAIL_COUNT, '0'), { ok: true, value: '0' })
  assert.deepEqual(normalizeSysConfigInput(SYS_CONFIG_KEY_LOGIN_MAX_FAIL_COUNT, '101'), { ok: false, reason: 'range' })
  assert.deepEqual(normalizeSysConfigInput(SYS_CONFIG_KEY_AUTO_LOGIN_DAYS, '365'), { ok: true, value: '365' })
  assert.deepEqual(normalizeSysConfigInput(SYS_CONFIG_KEY_LOGIN_LOCK_MINUTES, '1440'), { ok: true, value: '1440' })
  assert.deepEqual(normalizeSysConfigInput(SYS_CONFIG_KEY_PASSWORD_MIN_LENGTH, '5'), { ok: false, reason: 'range' })
  assert.deepEqual(normalizeSysConfigInput(SYS_CONFIG_KEY_PASSWORD_MIN_LENGTH, '6'), { ok: true, value: '6' })
})

test('allowed extensions are trimmed, lowercased, deduplicated and validated', () => {
  assert.deepEqual(
    normalizeSysConfigInput(SYS_CONFIG_KEY_UPLOAD_ALLOWED_EXTS, ' JPG, png,jpg ,PDF '),
    { ok: true, value: 'jpg,png,pdf' },
  )
  assert.deepEqual(
    normalizeSysConfigInput(SYS_CONFIG_KEY_UPLOAD_ALLOWED_EXTS, ' , , '),
    { ok: false, reason: 'empty' },
  )
  assert.deepEqual(
    normalizeSysConfigInput(SYS_CONFIG_KEY_UPLOAD_ALLOWED_EXTS, '.jpg,png'),
    { ok: false, reason: 'extFormat' },
  )
  assert.deepEqual(
    normalizeSysConfigInput(SYS_CONFIG_KEY_UPLOAD_ALLOWED_EXTS, 'a'.repeat(17)),
    { ok: false, reason: 'extFormat' },
  )
  const longList = Array.from({ length: 100 }, (_, index) => `ext${String(index).padStart(3, '0')}`).join(',')
  assert.equal(longList.length > 500, true)
  assert.deepEqual(
    normalizeSysConfigInput(SYS_CONFIG_KEY_UPLOAD_ALLOWED_EXTS, longList),
    { ok: false, reason: 'tooLong' },
  )
})
