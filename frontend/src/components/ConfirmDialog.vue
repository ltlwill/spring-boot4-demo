<script setup lang="ts">
import { computed } from 'vue'
import { AlertTriangle } from 'lucide-vue-next'
import { NModal } from 'naive-ui'
import { confirmState, resolveConfirm } from '@/composables/confirm'

const positiveButtonProps = computed(() => ({
  type: confirmState.danger ? 'error' as const : 'primary' as const,
  loading: confirmState.loading,
  disabled: confirmState.loading,
}))

const negativeButtonProps = computed(() => ({
  disabled: confirmState.loading,
}))

async function handlePositive(): Promise<void> {
  if (confirmState.loading) return
  const action = confirmState.onConfirm
  if (!action) {
    resolveConfirm(true)
    return
  }
  confirmState.loading = true
  try {
    const result = await action()
    if (result === false) return
    resolveConfirm(true)
  } catch {
    // 异步动作失败时关闭弹窗，错误提示由请求拦截器或调用方处理
    resolveConfirm(false)
  } finally {
    confirmState.loading = false
  }
}

function handleNegative(): void {
  if (confirmState.loading) return
  resolveConfirm(false)
}

function handleShowChange(show: boolean): void {
  if (!show && confirmState.open && !confirmState.loading) resolveConfirm(false)
}
</script>

<template>
  <NModal
    preset="dialog"
    :show="confirmState.open"
    :title="confirmState.title"
    :show-icon="false"
    :positive-text="confirmState.confirmText"
    :negative-text="confirmState.cancelText"
    :positive-button-props="positiveButtonProps"
    :negative-button-props="negativeButtonProps"
    :mask-closable="!confirmState.loading"
    :close-on-esc="!confirmState.loading"
    :closable="!confirmState.loading"
    @positive-click="handlePositive"
    @negative-click="handleNegative"
    @update:show="handleShowChange"
  >
    <div class="space-y-2">
      <div v-if="confirmState.danger" class="flex items-start gap-2">
        <AlertTriangle class="mt-0.5 size-4 shrink-0 text-error" aria-hidden="true" />
        <p class="text-sm leading-6">{{ confirmState.message }}</p>
      </div>
      <p v-else class="text-sm leading-6">{{ confirmState.message }}</p>
      <p v-if="confirmState.detail" class="text-xs leading-5 text-base-content/60">
        {{ confirmState.detail }}
      </p>
    </div>
  </NModal>
</template>
