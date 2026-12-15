<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { toast } from 'vue-sonner'
import {
  AlertCircle,
  Database,
  KeyRound,
  QrCode,
  RefreshCw,
  ShieldCheck,
  Smartphone,
  Sparkles,
} from 'lucide-vue-next'
import { NButton, NCheckbox, NForm, NFormItem, NInput, NSkeleton, NSpin, NTabs, NTabPane } from 'naive-ui'
import type { FormInst, FormRules } from 'naive-ui'
import { i18n, t } from '@/i18n'
import type { MessageKey } from '@/i18n'
import LanguageSwitcher from '@/components/LanguageSwitcher.vue'
import { logoSrc } from '@/utils/logo'
import { getAutoLoginPreference, getLastUsername, setAutoLoginPreference, setLastUsername } from '@/utils/auth'
import { firstMenuPath, hasMenuRoute } from '@/utils/menu-management'
import { useAppStore } from '@/stores/app'
import { useUserStore } from '@/stores/user'
import {
  exchangeWeComTicketApi,
  getLoginConfigApi,
  getWeComQrConfigApi,
  getWeComStatusApi,
} from '@/api/auth'

const router = useRouter()
const route = useRoute()
const appStore = useAppStore()
const userStore = useUserStore()
const appTitle = computed(() => t('common.appTitle'))
/** 登录页左侧深色宣传区固定用深底版；移动端品牌区跟随当前主题 */
const darkPanelLogo = logoSrc(true)
const themedLogo = computed(() => logoSrc(appStore.isDark))

type LoginMode = 'password' | 'qr'

const WW_LOGIN_SDK_URL = 'https://wwcdn.weixin.qq.com/node/wework/wwopen/js/wwLogin-1.2.7.js'
const QR_CONTAINER_ID = 'wecom-qr-container'
let wwLoginSdkPromise: Promise<void> | null = null

interface LoginForm {
  username: string
  password: string
}

const lastUsername = getLastUsername()
const rememberMe = ref(getAutoLoginPreference())
const autoLoginDays = ref(30)
const form = reactive<LoginForm>({
  username: lastUsername || 'admin',
  password: lastUsername ? '' : '123456',
})

const formRef = ref<FormInst | null>(null)

const rules = computed<FormRules>(() => ({
  username: {
    trigger: ['input', 'blur'],
    validator: (_rule, value: string) =>
      Boolean(value && value.trim()) || new Error(t('user.usernamePlaceholder')),
  },
  password: {
    trigger: ['input', 'blur'],
    validator: (_rule, value: string) =>
      Boolean(value && value.trim()) || new Error(t('login.passwordPlaceholder')),
  },
}))

const loading = ref(false)
const mode = ref<LoginMode>('password')
const statusLoading = ref(true)
const wecomEnabled = ref(false)
const exchanging = ref(false)
const qrLoading = ref(false)
const qrReady = ref(false)
const qrFailure = ref<unknown>(null)
const qrError = computed(() => qrFailure.value ? resolveQrError(qrFailure.value) : '')
const qrContainer = ref<HTMLDivElement>()

const modeTab = computed({
  get: () => mode.value,
  set: (value: string | number) => switchMode(value as LoginMode),
})

const onSubmit = async (): Promise<void> => {
  try {
    await formRef.value?.validate()
  } catch {
    return
  }
  loading.value = true
  try {
    await userStore.login({ ...form, rememberMe: rememberMe.value })
    setLastUsername(form.username)
    setAutoLoginPreference(rememberMe.value)
    await userStore.fetchInfo()
    toast.success(t('login.success'))
    await router.replace(resolveRedirect())
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    loading.value = false
  }
}

function resolveRedirect(): string {
  const redirect = route.query.redirect
  if (typeof redirect === 'string' && redirect) return redirect
  // 首页菜单未授权时登录直接落到第一个可用菜单；一个菜单都没有则进友好提示页
  return hasMenuRoute(userStore.menus, 'dashboard')
    ? '/dashboard'
    : firstMenuPath(userStore.menus) ?? '/no-access'
}

async function clearWeComQuery(): Promise<void> {
  if (!route.query.wecomTicket && !route.query.wecomError) {
    return
  }
  const query = { ...route.query }
  delete query.wecomTicket
  delete query.wecomError
  await router.replace({ path: route.path, query })
}

async function loadLoginConfig(): Promise<void> {
  try {
    const config = await getLoginConfigApi()
    if (config.autoLoginDays > 0) {
      autoLoginDays.value = config.autoLoginDays
    }
  } catch {
    // 配置加载失败时沿用默认天数
  }
}

async function loadWeComStatus(): Promise<void> {
  statusLoading.value = true
  try {
    const status = await getWeComStatusApi()
    wecomEnabled.value = status.enabled
  } catch {
    wecomEnabled.value = false
  } finally {
    statusLoading.value = false
  }
}

function loadWwLoginSdk(): Promise<void> {
  if (window.WwLogin) {
    return Promise.resolve()
  }
  if (wwLoginSdkPromise) {
    return wwLoginSdkPromise
  }
  wwLoginSdkPromise = new Promise<void>((resolve, reject) => {
    const script = document.createElement('script')
    const timer = window.setTimeout(() => {
      script.remove()
      reject(new Error('login.qrTimeout'))
    }, 10000)
    script.src = WW_LOGIN_SDK_URL
    script.async = true
    script.onload = () => {
      window.clearTimeout(timer)
      if (window.WwLogin) {
        resolve()
      } else {
        script.remove()
        reject(new Error('login.qrInitFailed'))
      }
    }
    script.onerror = () => {
      window.clearTimeout(timer)
      script.remove()
      reject(new Error('login.qrSdkFailed'))
    }
    document.head.appendChild(script)
  }).catch((error: unknown) => {
    wwLoginSdkPromise = null
    throw error
  })
  return wwLoginSdkPromise
}

function resolveQrError(error: unknown): string {
  const serverMessage = (error as { response?: { data?: { message?: string } } })?.response?.data
    ?.message
  if (serverMessage) {
    return serverMessage
  }
  if (error instanceof Error) {
    const keys: MessageKey[] = ['login.qrTimeout', 'login.qrInitFailed', 'login.qrSdkFailed', 'login.qrContainerMissing']
    const key = keys.find((item) => item === error.message)
    if (key) {
      return t(key)
    }
    if (/[\u4e00-\u9fa5]/.test(error.message)) {
      return error.message
    }
  }
  return t('login.qrFailed')
}

async function renderQrCode(force = false): Promise<void> {
  if (!wecomEnabled.value || (qrReady.value && !force)) {
    return
  }
  qrLoading.value = true
  qrFailure.value = null
  qrReady.value = false
  try {
    const [config] = await Promise.all([getWeComQrConfigApi(), loadWwLoginSdk()])
    await nextTick()
    const container = qrContainer.value
    const WwLoginCtor = window.WwLogin
    if (!container) {
      throw new Error('login.qrContainerMissing')
    }
    if (!WwLoginCtor) {
      throw new Error('login.qrInitFailed')
    }
    container.innerHTML = ''
    new WwLoginCtor({
      id: QR_CONTAINER_ID,
      appid: config.appid,
      agentid: config.agentid,
      redirect_uri: encodeURIComponent(config.redirectUri),
      state: config.state,
      href: '',
      lang: i18n.global.locale.value === 'en-US' ? 'en' : 'zh',
    })
    qrReady.value = true
  } catch (error) {
    console.error('企业微信二维码加载失败', error)
    qrFailure.value = error
  } finally {
    qrLoading.value = false
  }
}

function switchMode(next: LoginMode): void {
  if (mode.value !== next) {
    mode.value = next
  }
}

watch(mode, async (next) => {
  if (next === 'qr') {
    await nextTick()
    await renderQrCode()
  }
})

watch(i18n.global.locale, async () => {
  if (mode.value === 'qr') {
    await nextTick()
    await renderQrCode(true)
  }
})

onMounted(async () => {
  const ticket = route.query.wecomTicket as string | undefined
  const errorMessage = route.query.wecomError as string | undefined

  if (errorMessage) {
    toast.error(errorMessage)
    await clearWeComQuery()
  }

  await Promise.all([loadWeComStatus(), loadLoginConfig()])

  if (!wecomEnabled.value) {
    mode.value = 'password'
  }

  if (ticket) {
    exchanging.value = true
    try {
      const res = await exchangeWeComTicketApi(ticket)
      userStore.applyLogin(res)
      await userStore.fetchInfo()
      toast.success(t('login.wecomSuccess'))
      await router.replace(resolveRedirect())
    } catch {
      await clearWeComQuery()
      if (wecomEnabled.value) {
        mode.value = 'qr'
        await nextTick()
        await renderQrCode()
      }
    } finally {
      exchanging.value = false
    }
  }
})
</script>

<template>
  <div class="flex min-h-screen">
    <section
      class="relative hidden w-3/5 flex-col justify-between overflow-hidden bg-slate-950 p-12 text-white lg:flex"
    >
      <div
        class="absolute inset-0 bg-gradient-to-br from-slate-950 via-indigo-950 to-slate-900"
      ></div>
      <div class="absolute -top-40 -right-32 size-[28rem] rounded-full bg-primary/20 blur-3xl"></div>
      <div class="absolute -bottom-48 -left-24 size-[26rem] rounded-full bg-sky-500/10 blur-3xl"></div>

      <div class="relative z-10 flex items-center gap-3">
        <img :src="darkPanelLogo" :alt="appTitle" class="size-10 shrink-0 rounded-xl object-cover" />
        <span class="text-lg font-semibold tracking-wide">{{ appTitle }}</span>
      </div>

      <div class="relative z-10 max-w-xl">
        <h1 class="text-4xl leading-tight font-bold">
          {{ t('login.headlineFirst') }}<br />{{ t('login.headlineSecond') }}
        </h1>
        <p class="mt-5 text-base leading-7 text-white/60">{{ t('login.description') }}</p>
        <ul class="mt-10 space-y-4 text-sm text-white/70">
          <li class="flex items-center gap-3">
            <ShieldCheck class="size-5 shrink-0 text-primary" />
            {{ t('login.authFeature') }}
          </li>
          <li class="flex items-center gap-3">
            <Database class="size-5 shrink-0 text-primary" />
            {{ t('login.dataFeature') }}
          </li>
          <li class="flex items-center gap-3">
            <Sparkles class="size-5 shrink-0 text-primary" />
            {{ t('login.themeFeature') }}
          </li>
          <li class="flex items-center gap-3">
            <QrCode class="size-5 shrink-0 text-primary" />
            {{ t('login.wecomFeature') }}
          </li>
        </ul>
      </div>

      <p class="relative z-10 text-xs text-white/40">
        © {{ new Date().getFullYear() }} {{ appTitle }}. {{ t('login.internalOnly') }}
      </p>
    </section>

    <section class="relative flex w-full items-center justify-center bg-base-100 px-6 py-16 lg:w-2/5">
      <div class="absolute top-4 right-4 z-10"><LanguageSwitcher /></div>
      <div class="w-full max-w-sm">
        <div class="mb-10 lg:hidden">
          <div class="flex items-center gap-3">
            <img :src="themedLogo" :alt="appTitle" class="size-10 shrink-0 rounded-xl object-cover" />
            <span class="text-lg font-semibold">{{ appTitle }}</span>
          </div>
        </div>

        <h2 class="text-2xl font-bold text-base-content">{{ t('login.welcome') }}</h2>
        <p class="mt-2 min-h-10 text-sm text-base-content/60">{{ t('login.chooseMethod') }}</p>

        <div v-if="statusLoading" class="mt-6 h-12">
          <NSkeleton height="48px" />
        </div>

        <NTabs
          v-else
          v-model:value="modeTab"
          type="segment"
          size="large"
          animated
          class="login-tabs mt-6"
          :class="{ 'login-tabs-solo': !wecomEnabled }"
          :pane-style="wecomEnabled ? { padding: '0', minHeight: '506px' } : { padding: '0' }"
        >
          <NTabPane name="password" display-directive="show">
            <template #tab>
              <span class="flex items-center gap-2">
                <KeyRound class="size-4" />
                {{ t('login.passwordTab') }}
              </span>
            </template>
            <div class="flex flex-col justify-start">
              <NForm
                ref="formRef"
                class="login-form"
                :model="form"
                :rules="rules"
                label-placement="top"
                @submit.prevent="onSubmit"
              >
                <NFormItem :label="t('user.username')" path="username">
                  <NInput
                    v-model:value="form.username"
                    clearable
                    :placeholder="t('user.usernamePlaceholder')"
                    autocomplete="username"
                  />
                </NFormItem>
                <NFormItem :label="t('login.password')" path="password">
                  <NInput
                    v-model:value="form.password"
                    type="password"
                    clearable
                    show-password-on="click"
                    :placeholder="t('login.passwordPlaceholder')"
                    autocomplete="current-password"
                  />
                </NFormItem>
                <div class="mt-1 mb-5 flex items-center">
                  <NCheckbox v-model:checked="rememberMe" :disabled="loading">
                    {{ t('login.autoLogin', { days: autoLoginDays }) }}
                  </NCheckbox>
                </div>
                <NButton type="primary" block size="large" :loading="loading" attr-type="submit">
                  {{ loading ? t('login.submitting') : t('login.submit') }}
                </NButton>
              </NForm>

              <p class="mt-6 text-center text-xs text-base-content/50">{{ t('login.demoAccount') }}</p>
            </div>
          </NTabPane>

          <NTabPane name="qr" display-directive="show">
            <template #tab>
              <span class="flex items-center gap-2">
                <QrCode class="size-4" />
                {{ t('login.qrTab') }}
              </span>
            </template>
            <div class="rounded-box border border-base-300 bg-base-200/40 p-5">
              <div class="flex min-h-[300px] items-center justify-center">
                <div v-if="qrLoading" class="flex flex-col items-center gap-3 text-sm text-base-content/60">
                  <NSpin size="medium" />
                  {{ t('login.qrLoading') }}
                </div>
                <div v-else-if="qrError" class="flex flex-col items-center gap-3 px-4 text-center">
                  <AlertCircle class="size-8 text-error" />
                  <p class="text-sm text-base-content/70">{{ qrError }}</p>
                  <NButton size="small" secondary @click="renderQrCode(true)">
                    <template #icon>
                      <RefreshCw class="size-4" />
                    </template>
                    {{ t('login.qrRetry') }}
                  </NButton>
                </div>
                <div
                  v-show="!qrLoading && !qrError"
                  :id="QR_CONTAINER_ID"
                  ref="qrContainer"
                  class="w-full text-center"
                ></div>
              </div>

              <div class="mt-4 flex items-center justify-center gap-2 text-xs text-base-content/50">
                <Smartphone class="size-3.5 shrink-0" />
                {{ t('login.qrHint') }}
              </div>
              <div class="mt-2 flex items-center justify-center">
                <NButton text size="tiny" :disabled="qrLoading" @click="renderQrCode(true)">
                  <template #icon>
                    <RefreshCw class="size-3.5" :class="{ 'animate-spin': qrLoading }" />
                  </template>
                  {{ t('login.qrRefresh') }}
                </NButton>
              </div>
            </div>
          </NTabPane>
        </NTabs>
      </div>

      <div v-if="exchanging" class="absolute inset-0 z-20 flex flex-col items-center justify-center gap-3 bg-base-100/90 backdrop-blur-sm">
        <NSpin size="large" />
        <p class="text-sm text-base-content/60">{{ t('login.wecomPending') }}</p>
      </div>
    </section>
  </div>
</template>

<style scoped>
.login-tabs :deep(.n-tabs-nav) {
  cursor: pointer;
}

.login-tabs-solo :deep(.n-tabs-nav) {
  display: none;
}

.login-form :deep(.n-form-item:not(:first-child)) {
  margin-top: 16px;
}

.login-form :deep(.n-form-item:last-of-type) {
  margin-bottom: 20px;
}
</style>
