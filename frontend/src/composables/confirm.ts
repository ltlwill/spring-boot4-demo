import { reactive } from 'vue'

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
  title: '提示',
  message: '',
  confirmText: '确定',
  cancelText: '取消',
  resolve: null,
})

/** 打开确认弹窗，返回用户是否点击了确认 */
export function confirm(message: string, options: ConfirmOptions = {}): Promise<boolean> {
  confirmState.title = options.title ?? '提示'
  confirmState.message = message
  confirmState.confirmText = options.confirmText ?? '确定'
  confirmState.cancelText = options.cancelText ?? '取消'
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
