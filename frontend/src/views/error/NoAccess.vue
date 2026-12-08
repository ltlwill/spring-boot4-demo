<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { toast } from 'vue-sonner'
import { LogOut, RefreshCw, ShieldOff } from 'lucide-vue-next'
import { NButton } from 'naive-ui'
import { t } from '@/i18n'
import { firstMenuPath } from '@/utils/menu-management'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const userStore = useUserStore()
const checking = ref(false)
const loggingOut = ref(false)

const account = computed(() => userStore.displayName || String(userStore.loginId ?? ''))

async function refreshAccess(): Promise<void> {
  if (checking.value) return
  checking.value = true
  try {
    await userStore.fetchInfo()
    const path = firstMenuPath(userStore.menus)
    if (path) {
      toast.success(t('error.noAccessGranted'))
      await router.replace(path)
    } else {
      toast.info(t('error.noAccessStillEmpty'))
    }
  } catch {
    // 请求错误已由拦截器统一提示
  } finally {
    checking.value = false
  }
}

async function logout(): Promise<void> {
  if (loggingOut.value) return
  loggingOut.value = true
  try {
    await userStore.logout()
    toast.success(t('layout.loggedOut'))
    await router.replace('/login')
  } finally {
    loggingOut.value = false
  }
}
</script>

<template>
  <div class="flex min-h-screen flex-col items-center justify-center gap-4 bg-base-200 px-6 text-center">
    <div class="flex size-16 items-center justify-center rounded-2xl bg-primary/10 text-primary">
      <ShieldOff class="size-8" />
    </div>
    <h1 class="text-xl font-semibold text-base-content">{{ t('error.noAccessTitle') }}</h1>
    <p class="max-w-md text-sm leading-6 text-base-content/60">{{ t('error.noAccess') }}</p>
    <p v-if="account" class="text-xs text-base-content/40">
      {{ t('error.noAccessAccount', { name: account }) }}
    </p>
    <div class="mt-2 flex items-center gap-3">
      <NButton type="primary" :loading="checking" @click="refreshAccess">
        <template #icon>
          <RefreshCw class="size-4" />
        </template>
        {{ t('error.noAccessRetry') }}
      </NButton>
      <NButton secondary :loading="loggingOut" @click="logout">
        <template #icon>
          <LogOut class="size-4" />
        </template>
        {{ t('layout.logout') }}
      </NButton>
    </div>
  </div>
</template>
