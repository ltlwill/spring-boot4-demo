import { reactive } from 'vue'
import { t } from '@/i18n'

interface ConfirmOptions {
  title?: string
  confirmText?: string
  cancelText?: string
}

interface ConfirmState {
  open: boolean
  title: string
  message: string
  confirmText: string
  cancelText: string
  resolve: ((value: boolean) => void) | null
}

export const confirmState = reactive<ConfirmState>({
  open: false,
  title: '',
  message: '',
  confirmText: '',
  cancelText: '',
  resolve: null,
})

/** 打开确认弹窗，返回用户是否点击了确认 */
export function confirm(message: string, options: ConfirmOptions = {}): Promise<boolean> {
  confirmState.title = options.title ?? t('common.notice')
  confirmState.message = message
  confirmState.confirmText = options.confirmText ?? t('common.confirm')
  confirmState.cancelText = options.cancelText ?? t('common.cancel')
  confirmState.open = true
  return new Promise<boolean>((resolve) => {
    confirmState.resolve = resolve
  })
}

export function resolveConfirm(value: boolean): void {
  confirmState.open = false
  confirmState.resolve?.(value)
  confirmState.resolve = null
}
