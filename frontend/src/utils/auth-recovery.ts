import { reactive } from 'vue'

export interface AuthRecoveryState {
  open: boolean
}

export const authRecoveryState = reactive<AuthRecoveryState>({ open: false })

export class AuthRecoveryCancelledError extends Error {
  constructor(message = 'AUTH_RECOVERY_CANCELLED') {
    super(message)
    this.name = 'AuthRecoveryCancelledError'
  }
}

export class SessionRedirectedError extends Error {
  constructor(message = 'SESSION_REDIRECTED') {
    super(message)
    this.name = 'SessionRedirectedError'
  }
}

export function isAuthRecoveryCancelled(error: unknown): boolean {
  return error instanceof Error && error.name === 'AuthRecoveryCancelledError'
}

/** 用户取消重登录或会话已转回登录页：上层流程应静默中止，不能按无权限处理 */
export function isAuthFlowAbort(error: unknown): boolean {
  return error instanceof Error
    && (error.name === 'AuthRecoveryCancelledError' || error.name === 'SessionRedirectedError')
}

interface RecoveryDeferred {
  promise: Promise<void>
  resolve: () => void
  reject: (reason: unknown) => void
}

let deferred: RecoveryDeferred | null = null
let appReady = false
let recoveryVersion = 0

export function getRecoveryVersion(): number {
  return recoveryVersion
}

export function markAppReady(): void {
  appReady = true
}

export function isAppReady(): boolean {
  return appReady
}

/** 只有查询类请求允许在重新登录后自动重放；写操作即使方法被写成 GET 也可显式关闭 */
export function isReplayableRequest(method?: string, explicit?: boolean): boolean {
  if (explicit !== undefined) return explicit
  return (method ?? 'get').toLowerCase() === 'get'
}

export interface RecoveryEligibility {
  appReady: boolean
  onLoginPage: boolean
  hasToken: boolean
  skipAuthRecovery?: boolean
  alreadyRecovered?: boolean
}

export function canPromptRelogin(input: RecoveryEligibility): boolean {
  if (input.skipAuthRecovery || input.alreadyRecovered) return false
  return input.appReady && !input.onLoginPage && input.hasToken
}

/** 同一时刻所有 401 共享同一个重新登录弹窗和等待 Promise */
export function requestAuthRecovery(): Promise<void> {
  if (deferred) return deferred.promise
  let resolve!: () => void
  let reject!: (reason: unknown) => void
  const promise = new Promise<void>((res, rej) => {
    resolve = res
    reject = rej
  })
  deferred = { promise, resolve, reject }
  authRecoveryState.open = true
  return promise
}

export function completeAuthRecovery(): void {
  const current = deferred
  deferred = null
  authRecoveryState.open = false
  if (current) {
    recoveryVersion += 1
    current.resolve()
  }
}

export function cancelAuthRecovery(): void {
  const current = deferred
  deferred = null
  authRecoveryState.open = false
  current?.reject(new AuthRecoveryCancelledError())
}
