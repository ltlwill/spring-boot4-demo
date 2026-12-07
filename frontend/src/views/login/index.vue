<script setup lang="ts">
import { computed, nextTick, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { toast } from 'vue-sonner'
import { useForm } from 'vee-validate'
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
import { t } from '@/i18n'
import type { MessageKey } from '@/i18n'
import LanguageSwitcher from '@/components/LanguageSwitcher.vue'
import { useUserStore } from '@/stores/user'
import {
  exchangeWeComTicketApi,
  getWeComQrConfigApi,
  getWeComStatusApi,
} from '@/api/auth'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()
const appTitle = computed(() => t('common.appTitle'))

type LoginMode = 'password' | 'qr'

const WW_LOGIN_SDK_URL = 'https://wwcdn.weixin.qq.com/node/wework/wwopen/js/wwLogin-1.2.7.js'
const QR_CONTAINER_ID = 'wecom-qr-container'
let wwLoginSdkPromise: Promise<void> | null = null

interface LoginForm {
  username: string
  password: string
}

const validationSchema = computed(() => {
  const usernameRequired = t('user.usernamePlaceholder')
  const passwordRequired = t('login.passwordPlaceholder')
  return {
    username: (value: string) => (value && value.trim() ? true : usernameRequired),
    password: (value: string) => (value && value.trim() ? true : passwordRequired),
  }
})

const { handleSubmit, errors, defineField } = useForm<LoginForm>({
  initialValues: { username: 'admin', password: '123456' },
  validationSchema,
})

const [username] = defineField('username')
const [password] = defineField('password')
const loading = ref(false)
const mode = ref<LoginMode>('qr')
const statusLoading = ref(true)
const wecomEnabled = ref(false)
const exchanging = ref(false)
const qrLoading = ref(false)
const qrReady = ref(false)
const qrFailure = ref<unknown>(null)
const qrError = computed(() => qrFailure.value ? resolveQrError(qrFailure.value) : '')
const qrContainer = ref<HTMLDivElement>()

const onSubmit = handleSubmit(async (values) => {
  loading.value = true
  try {
    await userStore.login(values)
    await userStore.fetchInfo()
    toast.success(t('login.success'))
    await router.replace(resolveRedirect())
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    loading.value = false
  }
})

function resolveRedirect(): string {
  return (route.query.redirect as string) || '/dashboard'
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
      lang: 'zh',
    })
    qrReady.value = true
  } catch (error) {
    console.error('企业微信二维码加载失败', error)
    qrFailure.value = error
  } finally {
    qrLoading.value = false
  }
}

async function switchMode(next: LoginMode): Promise<void> {
  if (mode.value === next) {
    return
  }
  mode.value = next
  if (next === 'qr') {
    await nextTick()
    await renderQrCode()
  }
}

onMounted(async () => {
  const ticket = route.query.wecomTicket as string | undefined
  const errorMessage = route.query.wecomError as string | undefined

  if (errorMessage) {
    toast.error(errorMessage)
    await clearWeComQuery()
  }

  await loadWeComStatus()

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
        await nextTick()
        await renderQrCode()
      }
    } finally {
      exchanging.value = false
    }
    return
  }

  if (wecomEnabled.value) {
    await nextTick()
    await renderQrCode()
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
        <div
          class="flex size-10 items-center justify-center rounded-xl bg-white/10 text-lg font-bold ring-1 ring-white/20"
        >
          XX
        </div>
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
            <div
              class="flex size-10 items-center justify-center rounded-xl bg-primary text-lg font-bold text-primary-content"
            >
              XX
            </div>
            <span class="text-lg font-semibold">{{ appTitle }}</span>
          </div>
        </div>

        <h2 class="text-2xl font-bold text-base-content">{{ t('login.welcome') }}</h2>
        <p class="mt-2 min-h-10 text-sm text-base-content/60">{{ t('login.chooseMethod') }}</p>

        <div v-if="statusLoading || wecomEnabled" class="mt-6 h-12">
          <div v-if="statusLoading" class="skeleton h-12 w-full rounded-xl"></div>
          <div
            v-else
            role="tablist"
            class="tabs tabs-boxed grid h-12 grid-cols-2 rounded-xl bg-base-200 p-1"
          >
            <button
              type="button"
              role="tab"
              class="tab h-10 gap-2 rounded-lg font-medium transition-colors"
              :class="mode === 'qr' ? 'bg-base-100 text-base-content shadow-sm' : 'text-base-content/60 hover:text-base-content'"
              :aria-selected="mode === 'qr'"
              @click="switchMode('qr')"
            >
              <QrCode class="size-4" />
              {{ t('login.qrTab') }}
            </button>
            <button
              type="button"
              role="tab"
              class="tab h-10 gap-2 rounded-lg font-medium transition-colors"
              :class="mode === 'password' ? 'bg-base-100 text-base-content shadow-sm' : 'text-base-content/60 hover:text-base-content'"
              :aria-selected="mode === 'password'"
              @click="switchMode('password')"
            >
              <KeyRound class="size-4" />
              {{ t('login.passwordTab') }}
            </button>
          </div>
        </div>

        <div class="mt-6 grid grid-rows-1" :class="statusLoading || wecomEnabled ? 'min-h-[506px]' : ''">
          <div v-show="mode === 'password'" class="col-start-1 row-start-1 flex flex-col justify-start">
            <form class="space-y-5" novalidate @submit.prevent="onSubmit">
              <div>
                <label class="mb-2 block text-sm font-medium" for="username">{{ t('user.username') }}</label>
                <input
                  id="username"
                  v-model="username"
                  type="text"
                  class="input w-full"
                  :placeholder="t('user.usernamePlaceholder')"
                  autocomplete="username"
                />
                <p v-if="errors.username" class="mt-1.5 text-xs text-error">{{ errors.username }}</p>
              </div>

              <div>
                <label class="mb-2 block text-sm font-medium" for="password">{{ t('login.password') }}</label>
                <input
                  id="password"
                  v-model="password"
                  type="password"
                  class="input w-full"
                  :placeholder="t('login.passwordPlaceholder')"
                  autocomplete="current-password"
                />
                <p v-if="errors.password" class="mt-1.5 text-xs text-error">{{ errors.password }}</p>
              </div>

              <button class="btn btn-primary w-full" type="submit" :disabled="loading">
                <span v-if="loading" class="loading loading-spinner loading-sm"></span>
                {{ loading ? t('login.submitting') : t('login.submit') }}
              </button>
            </form>

            <p class="mt-6 text-center text-xs text-base-content/50">{{ t('login.demoAccount') }}</p>
          </div>

          <div v-show="mode === 'qr'" class="col-start-1 row-start-1 flex flex-col justify-start">
            <div class="rounded-2xl border border-base-300 bg-base-200/40 p-5">
              <div class="flex min-h-[300px] items-center justify-center">
                <div v-if="qrLoading" class="flex flex-col items-center gap-3 text-sm text-base-content/60">
                  <span class="loading loading-spinner loading-md text-primary"></span>
                  {{ t('login.qrLoading') }}
                </div>
                <div v-else-if="qrError" class="flex flex-col items-center gap-3 px-4 text-center">
                  <AlertCircle class="size-8 text-error" />
                  <p class="text-sm text-base-content/70">{{ qrError }}</p>
                  <button type="button" class="btn btn-sm btn-outline gap-2" @click="renderQrCode(true)">
                    <RefreshCw class="size-4" />
                    {{ t('login.qrRetry') }}
                  </button>
                </div>
                <div v-show="!qrLoading && !qrError" :id="QR_CONTAINER_ID" ref="qrContainer" class="w-full text-center"></div>
              </div>

              <div class="mt-4 flex items-center justify-center gap-2 text-xs text-base-content/50">
                <Smartphone class="size-3.5 shrink-0" />
                {{ t('login.qrHint') }}
              </div>
              <div class="mt-2 flex items-center justify-center">
                <button
                  type="button"
                  class="btn btn-ghost btn-xs gap-1.5"
                  :disabled="qrLoading"
                  @click="renderQrCode(true)"
                >
                  <RefreshCw class="size-3.5" :class="{ 'animate-spin': qrLoading }" />
                  {{ t('login.qrRefresh') }}
                </button>
              </div>
            </div>
          </div>
        </div>
      </div>

      <div v-if="exchanging" class="absolute inset-0 z-20 flex flex-col items-center justify-center gap-3 bg-base-100/90 backdrop-blur-sm">
        <span class="loading loading-spinner loading-lg text-primary"></span>
        <p class="text-sm text-base-content/60">{{ t('login.wecomPending') }}</p>
      </div>
    </section>
  </div>
</template>
