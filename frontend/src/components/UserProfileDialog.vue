<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { NButton, NForm, NFormItem, NInput, NModal, NTabPane, NTabs } from 'naive-ui'
import type { FormInst, FormRules } from 'naive-ui'
import { toast } from 'vue-sonner'
import { KeyRound } from 'lucide-vue-next'
import { useUserStore } from '@/stores/user'
import { useDict } from '@/composables/useDict'
import { t } from '@/i18n'
import { changePasswordApi } from '@/api/auth'
import { passwordStrengthError } from '@/utils/role-management'
import PasswordStrengthMeter from '@/components/PasswordStrengthMeter.vue'

const props = defineProps<{ show: boolean }>()
const emit = defineEmits<{ (event: 'update:show', value: boolean): void }>()

const userStore = useUserStore()
const { options: genderOptions, labelOf } = useDict('common_gender')

const tab = ref<'basic' | 'password'>('basic')
const formRef = ref<FormInst | null>(null)
const passwordForm = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })
const submitting = ref(false)

const genderLabel = computed(() => {
  if (userStore.gender === null || userStore.gender === undefined) return ''
  if (genderOptions.value.length) return labelOf(userStore.gender)
  return userStore.gender === 1
    ? t('user.genderMale')
    : userStore.gender === 2 ? t('user.genderFemale') : t('user.genderUnknown')
})

const rules = computed<FormRules>(() => ({
  oldPassword: {
    trigger: ['input', 'blur'],
    validator: (_rule, value: string) => {
      if (!userStore.hasPassword) return true
      return Boolean(value && value.trim()) || new Error(t('profile.oldPasswordPlaceholder'))
    },
  },
  newPassword: {
    trigger: ['input', 'blur'],
    validator: (_rule, value: string) => {
      if (!value || !value.trim()) return new Error(t('profile.newPasswordPlaceholder'))
      const key = passwordStrengthError(value)
      if (key) return new Error(t(key))
      if (userStore.hasPassword && value === passwordForm.oldPassword) {
        return new Error(t('profile.passwordSame'))
      }
      return true
    },
  },
  confirmPassword: {
    trigger: ['input', 'blur'],
    validator: (_rule, value: string) => {
      if (!value || !value.trim()) return new Error(t('profile.confirmPasswordPlaceholder'))
      return value === passwordForm.newPassword || new Error(t('user.passwordMismatch'))
    },
  },
}))

function resetPasswordForm(): void {
  passwordForm.oldPassword = ''
  passwordForm.newPassword = ''
  passwordForm.confirmPassword = ''
  formRef.value?.restoreValidation()
}

watch(() => props.show, (visible) => {
  if (visible) {
    tab.value = 'basic'
    resetPasswordForm()
  }
})

async function onChangePassword(): Promise<void> {
  try {
    await formRef.value?.validate()
  } catch {
    return
  }
  submitting.value = true
  try {
    await changePasswordApi({
      oldPassword: userStore.hasPassword ? passwordForm.oldPassword : '',
      newPassword: passwordForm.newPassword,
    })
    userStore.hasPassword = true
    resetPasswordForm()
    toast.success(t('profile.changeSuccess'))
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <NModal
    :show="show"
    preset="card"
    :title="t('profile.title')"
    style="width: 520px; max-width: 92vw"
    @update:show="(value: boolean) => emit('update:show', value)"
  >
    <NTabs v-model:value="tab" type="line" animated>
      <NTabPane name="basic" :tab="t('profile.basicTab')">
        <table class="table table-sm">
          <tbody>
            <tr>
              <th class="w-28 font-normal text-base-content/60">{{ t('profile.username') }}</th>
              <td>{{ userStore.username || t('common.none') }}</td>
            </tr>
            <tr>
              <th class="font-normal text-base-content/60">{{ t('profile.nickname') }}</th>
              <td>{{ userStore.nickname || t('common.none') }}</td>
            </tr>
            <tr>
              <th class="font-normal text-base-content/60">{{ t('profile.gender') }}</th>
              <td>{{ genderLabel || t('common.none') }}</td>
            </tr>
            <tr>
              <th class="font-normal text-base-content/60">{{ t('profile.phone') }}</th>
              <td>{{ userStore.phone || t('common.none') }}</td>
            </tr>
            <tr>
              <th class="font-normal text-base-content/60">{{ t('profile.email') }}</th>
              <td class="break-all">{{ userStore.email || t('common.none') }}</td>
            </tr>
          </tbody>
        </table>
      </NTabPane>

      <NTabPane name="password" :tab="t('profile.passwordTab')">
        <p v-if="!userStore.hasPassword" class="mb-4 text-xs opacity-60">
          {{ t('profile.noLocalPassword') }}
        </p>
        <NForm
          ref="formRef"
          :model="passwordForm"
          :rules="rules"
          label-placement="top"
          @submit.prevent="onChangePassword"
        >
          <NFormItem v-if="userStore.hasPassword" path="oldPassword" :label="t('profile.oldPassword')">
            <NInput
              v-model:value="passwordForm.oldPassword"
              type="password"
              show-password-on="click"
              clearable
              :placeholder="t('profile.oldPasswordPlaceholder')"
              :disabled="submitting"
            />
          </NFormItem>
          <NFormItem path="newPassword" :label="t('profile.newPassword')">
            <div class="w-full">
              <NInput
                v-model:value="passwordForm.newPassword"
                type="password"
                show-password-on="click"
                clearable
                :placeholder="t('profile.newPasswordPlaceholder')"
                :disabled="submitting"
              />
              <PasswordStrengthMeter :password="passwordForm.newPassword" />
            </div>
          </NFormItem>
          <NFormItem path="confirmPassword" :label="t('profile.confirmPassword')">
            <NInput
              v-model:value="passwordForm.confirmPassword"
              type="password"
              show-password-on="click"
              clearable
              :placeholder="t('profile.confirmPasswordPlaceholder')"
              :disabled="submitting"
            />
          </NFormItem>
          <div class="mt-2 flex flex-wrap justify-end gap-2">
            <NButton type="primary" attr-type="submit" :loading="submitting">
              <template #icon><KeyRound :size="16" /></template>
              {{ t('profile.changeSubmit') }}
            </NButton>
          </div>
        </NForm>
      </NTabPane>
    </NTabs>
  </NModal>
</template>
