<script setup lang="ts">
import { NModal } from 'naive-ui'
import { confirmState, resolveConfirm } from '@/composables/confirm'

function handlePositive(): void {
  resolveConfirm(true)
}

function handleNegative(): void {
  resolveConfirm(false)
}

function handleShowChange(show: boolean): void {
  if (!show && confirmState.open) resolveConfirm(false)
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
    @positive-click="handlePositive"
    @negative-click="handleNegative"
    @update:show="handleShowChange"
  >
    {{ confirmState.message }}
  </NModal>
</template>
