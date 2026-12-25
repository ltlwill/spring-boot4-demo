<script setup lang="ts">
import { computed, nextTick, reactive, ref, watch } from 'vue'
import { AlertCircle, KeyRound, X } from 'lucide-vue-next'
import { toast } from 'vue-sonner'
import { NButton, NForm, NFormItem, NInput, NModal } from 'naive-ui'
import type { FormInst, FormRules, InputInst } from 'naive-ui'
import { t } from '@/i18n'
import { clearToken, getLastUsername, isTokenPersistent, setLastUsername } from '@/utils/auth'
import {
  authRecoveryState,
  cancelAuthRecovery,
  completeAuthRecovery,
} from '@/utils/auth-recovery'
import { useUserStore } from '@/stores/user'

const userStore = useUserStore()

const form = reactive({ username: '', password: '' })
const formRef = ref<FormInst | null>(null)
const passwordRef = ref<InputInst | null>(null)
const submitting = ref(false)
const errorMessage = ref('')

const rules = computed<FormRules>(() => ({
  username: {
    trigger: ['input', 'blur'],
    validator: (_rule, value: string) =>
      Boolean(value && value.trim()) || new Error(t('relogin.usernameRequired')),
  },
  password: {
    trigger: ['input', 'blur'],
    validator: (_rule, value: string) =>
      Boolean(value && value.trim()) || new Error(t('relogin.passwordRequired')),
  },
}))

function focusPassword(): void {
  passwordRef.value?.focus()
}

watch(() => authRecoveryState.open, async (open) => {
  if (!open) {
    form.password = ''
    errorMessage.value = ''
    return
  }
  form.username = userStore.username || getLastUsername()
  form.password = ''
  errorMessage.value = ''
  submitting.value = false
  await nextTick()
  focusPassword()
})

async function submit(): Promise<void> {
  if (submitting.value) return
  try {
    await formRef.value?.validate()
  } catch {
    return
  }
  submitting.value = true
  errorMessage.value = ''
  const persistent = isTokenPersistent()
  const username = form.username.trim()
  try {
    await userStore.relogin({
      username,
      password: form.password,
      rememberMe: persistent,
    })
    setLastUsername(username)
    completeAuthRecovery()
    void userStore.fetchInfo().catch(() => {})
    toast.success(t('relogin.success'))
  } catch (error) {
    errorMessage.value = error instanceof Error && error.message
      ? error.message
      : t('error.requestFailed')
  } finally {
    submitting.value = false
  }
}

function stay(): void {
  if (submitting.value) return
  cancelAuthRecovery()
}

function backToLogin(): void {
  if (submitting.value) return
  cancelAuthRecovery()
  clearToken()
  window.location.assign('/login')
}
</script>

<template>
  <NModal
    :show="authRecoveryState.open"
    preset="card"
    :title="t('relogin.title')"
    :closable="false"
    :mask-closable="false"
    :close-on-esc="false"
    style="width: 420px; max-width: 92vw"
    @after-enter="focusPassword"
  >
    <p class="mt-0 mb-4 flex items-start gap-2 text-sm leading-relaxed text-base-content/70">
      <AlertCircle class="mt-0.5 size-4 shrink-0 text-warning" />
      <span>{{ t('relogin.description') }}</span>
    </p>

    <NForm
      ref="formRef"
      :model="form"
      :rules="rules"
      label-placement="top"
      @submit.prevent="submit"
    >
      <NFormItem :label="t('relogin.username')" path="username">
        <NInput
          v-model:value="form.username"
          clearable
          :disabled="submitting"
          :placeholder="t('relogin.usernamePlaceholder')"
          autocomplete="username"
          @keydown.enter.prevent="submit"
        />
      </NFormItem>
      <NFormItem :label="t('relogin.password')" path="password">
        <NInput
          ref="passwordRef"
          v-model:value="form.password"
          type="password"
          clearable
          show-password-on="click"
          :disabled="submitting"
          :placeholder="t('relogin.passwordPlaceholder')"
          autocomplete="current-password"
          @keydown.enter.prevent="submit"
        />
      </NFormItem>
    </NForm>

    <p v-if="errorMessage" class="mt-0 mb-1 flex items-start gap-1.5 text-sm text-error">
      <AlertCircle class="mt-0.5 size-4 shrink-0" />
      <span>{{ errorMessage }}</span>
    </p>

    <template #footer>
      <div class="flex flex-wrap items-center justify-between gap-2">
        <NButton text type="primary" :disabled="submitting" @click="backToLogin">
          {{ t('relogin.backToLogin') }}
        </NButton>
        <div class="flex flex-wrap gap-2">
          <NButton :disabled="submitting" @click="stay">
            <template #icon>
              <X class="size-4" />
            </template>
            {{ t('relogin.cancel') }}
          </NButton>
          <NButton type="primary" :loading="submitting" @click="submit">
            <template #icon>
              <KeyRound class="size-4" />
            </template>
            {{ submitting ? t('relogin.submitting') : t('relogin.submit') }}
          </NButton>
        </div>
      </div>
    </template>
  </NModal>
</template>
