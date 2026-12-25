import assert from 'node:assert/strict'
import { test } from 'node:test'

const {
  AuthRecoveryCancelledError,
  SessionRedirectedError,
  authRecoveryState,
  canPromptRelogin,
  cancelAuthRecovery,
  completeAuthRecovery,
  getRecoveryVersion,
  isAppReady,
  isAuthFlowAbort,
  isAuthRecoveryCancelled,
  isReplayableRequest,
  markAppReady,
  requestAuthRecovery,
} = await import('../src/utils/auth-recovery.ts')

test('only GET queries are replayable by default', () => {
  assert.equal(isReplayableRequest('get'), true)
  assert.equal(isReplayableRequest('GET'), true)
  assert.equal(isReplayableRequest(undefined), true)
  for (const method of ['post', 'put', 'patch', 'delete', 'head', 'options']) {
    assert.equal(isReplayableRequest(method), false, `${method} must not be replayed`)
  }
  assert.equal(isReplayableRequest('post', true), true, 'explicit read-only POST such as /auth/info')
  assert.equal(isReplayableRequest('get', false), false)
})

test('re-login prompt is gated by app readiness, page, token and skip flags', () => {
  const base = { appReady: true, onLoginPage: false, hasToken: true }
  assert.equal(isAppReady(), false)
  assert.equal(canPromptRelogin(base), true)
  assert.equal(canPromptRelogin({ ...base, appReady: false }), false)
  assert.equal(canPromptRelogin({ ...base, onLoginPage: true }), false)
  assert.equal(canPromptRelogin({ ...base, hasToken: false }), false)
  assert.equal(canPromptRelogin({ ...base, skipAuthRecovery: true }), false)
  assert.equal(canPromptRelogin({ ...base, alreadyRecovered: true }), false)
  markAppReady()
  assert.equal(isAppReady(), true)
})

test('concurrent 401 requests share one prompt and resolve together', async () => {
  const first = requestAuthRecovery()
  assert.equal(authRecoveryState.open, true)
  const second = requestAuthRecovery()
  assert.equal(first, second)
  const third = requestAuthRecovery()
  assert.equal(first, third)
  completeAuthRecovery()
  assert.equal(authRecoveryState.open, false)
  await Promise.all([first, second, third])
})

test('cancelling recovery rejects waiting requests and closes the prompt', async () => {
  const pending = requestAuthRecovery()
  const outcome = pending.then(
    () => null,
    error => error,
  )
  cancelAuthRecovery()
  assert.equal(authRecoveryState.open, false)
  const error = await outcome
  assert.ok(error instanceof AuthRecoveryCancelledError)
})

test('a new prompt opens after the previous recovery settled', async () => {
  const first = requestAuthRecovery()
  assert.equal(authRecoveryState.open, true)
  cancelAuthRecovery()
  await first.catch(() => {})
  const next = requestAuthRecovery()
  assert.equal(authRecoveryState.open, true)
  completeAuthRecovery()
  await next
  assert.equal(authRecoveryState.open, false)
})

test('only a completed re-login advances the recovery version', async () => {
  const before = getRecoveryVersion()
  completeAuthRecovery()
  assert.equal(getRecoveryVersion(), before)
  const cancelled = requestAuthRecovery()
  cancelAuthRecovery()
  await cancelled.catch(() => {})
  assert.equal(getRecoveryVersion(), before)
  const completed = requestAuthRecovery()
  completeAuthRecovery()
  await completed
  assert.equal(getRecoveryVersion(), before + 1)
})

test('auth flow aborts are distinguishable from ordinary failures', () => {
  assert.equal(isAuthRecoveryCancelled(new AuthRecoveryCancelledError('expired')), true)
  assert.equal(isAuthRecoveryCancelled(new SessionRedirectedError('expired')), false)
  assert.equal(isAuthRecoveryCancelled(new Error('expired')), false)
  assert.equal(isAuthFlowAbort(new AuthRecoveryCancelledError('expired')), true)
  assert.equal(isAuthFlowAbort(new SessionRedirectedError('expired')), true)
  assert.equal(isAuthFlowAbort(new Error('expired')), false)
})
