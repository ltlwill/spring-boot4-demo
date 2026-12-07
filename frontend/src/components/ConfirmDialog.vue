<script setup lang="ts">
import { ref, watch } from 'vue'
import { t } from '@/i18n'
import { confirmState, resolveConfirm } from '@/composables/confirm'

const dialogRef = ref<HTMLDialogElement>()

watch(
  () => confirmState.open,
  (open) => {
    if (open) {
      dialogRef.value?.showModal()
    } else {
      dialogRef.value?.close()
    }
  },
)
</script>

<template>
  <dialog ref="dialogRef" class="modal" @cancel.prevent="resolveConfirm(false)">
    <div class="modal-box">
      <h3 class="text-lg font-semibold">{{ confirmState.title }}</h3>
      <p class="py-4 text-base-content/70">{{ confirmState.message }}</p>
      <div class="modal-action">
        <button class="btn" @click="resolveConfirm(false)">{{ confirmState.cancelText }}</button>
        <button class="btn btn-primary" @click="resolveConfirm(true)">
          {{ confirmState.confirmText }}
        </button>
      </div>
    </div>
    <form method="dialog" class="modal-backdrop">
      <button @click="resolveConfirm(false)">{{ t('common.close') }}</button>
    </form>
  </dialog>
</template>
