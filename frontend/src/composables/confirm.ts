import { reactive } from 'vue'
import { t } from '@/i18n'

interface ConfirmOptions {
  title?: string
  confirmText?: string
  cancelText?: string
  detail?: string
  danger?: boolean
  /** 需要异步执行确认动作时传入，执行期间按钮显示加载态并阻止重复点击 */
  onConfirm?: () => Promise<boolean | void> | boolean | void
}

interface ConfirmState {
  open: boolean
  title: string
  message: string
  detail: string
  danger: boolean
  confirmText: string
  cancelText: string
  loading: boolean
  onConfirm: ConfirmOptions['onConfirm'] | null
  resolve: ((value: boolean) => void) | null
}

export const confirmState = reactive<ConfirmState>({
  open: false,
  title: '',
  message: '',
  detail: '',
  danger: false,
  confirmText: '',
  cancelText: '',
  loading: false,
  onConfirm: null,
  resolve: null,
})

/** 打开确认弹窗，返回用户是否点击了确认 */
export function confirm(message: string, options: ConfirmOptions = {}): Promise<boolean> {
  // 已有弹窗未关闭时先按取消处理，避免旧 Promise 悬挂
  if (confirmState.resolve) confirmState.resolve(false)
  confirmState.title = options.title ?? t('common.notice')
  confirmState.message = message
  confirmState.detail = options.detail ?? ''
  confirmState.danger = options.danger === true
  confirmState.confirmText = options.confirmText ?? t('common.confirm')
  confirmState.cancelText = options.cancelText ?? t('common.cancel')
  confirmState.loading = false
  confirmState.onConfirm = options.onConfirm ?? null
  confirmState.open = true
  return new Promise<boolean>((resolve) => {
    confirmState.resolve = resolve
  })
}

export function resolveConfirm(value: boolean): void {
  const resolve = confirmState.resolve
  confirmState.open = false
  confirmState.loading = false
  confirmState.onConfirm = null
  confirmState.resolve = null
  resolve?.(value)
}
