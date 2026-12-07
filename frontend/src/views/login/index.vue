<script setup lang="ts">
import { nextTick, onMounted, ref } from 'vue'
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
import { useUserStore } from '@/stores/user'
import {
  exchangeWeComTicketApi,
  getWeComQrConfigApi,
  getWeComStatusApi,
} from '@/api/auth'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()
const appTitle = import.meta.env.VITE_APP_TITLE

type LoginMode = 'password' | 'qr'

const WW_LOGIN_SDK_URL = 'https://wwcdn.weixin.qq.com/node/wework/wwopen/js/wwLogin-1.2.7.js'
const QR_CONTAINER_ID = 'wecom-qr-container'
let wwLoginSdkPromise: Promise<void> | null = null

interface LoginForm {
  username: string
  password: string
}

const { handleSubmit, errors, defineField } = useForm<LoginForm>({
  initialValues: { username: 'admin', password: '123456' },
  validationSchema: {
    username: (value: string) => (value && value.trim() ? true : '请输入用户名'),
    password: (value: string) => (value && value.trim() ? true : '请输入密码'),
  },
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
const qrError = ref('')
const qrContainer = ref<HTMLDivElement>()

const onSubmit = handleSubmit(async (values) => {
  loading.value = true
  try {
    await userStore.login(values)
    await userStore.fetchInfo()
    toast.success('登录成功')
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
      reject(new Error('二维码组件加载超时'))
    }, 10000)
    script.src = WW_LOGIN_SDK_URL
    script.async = true
    script.onload = () => {
      window.clearTimeout(timer)
      if (window.WwLogin) {
        resolve()
      } else {
        script.remove()
        reject(new Error('二维码组件初始化失败'))
      }
    }
    script.onerror = () => {
      window.clearTimeout(timer)
      script.remove()
      reject(new Error('二维码组件加载失败'))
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
  if (error instanceof Error && /[\u4e00-\u9fa5]/.test(error.message)) {
    return error.message
  }
  return '二维码加载失败，请稍后重试'
}

async function renderQrCode(force = false): Promise<void> {
  if (!wecomEnabled.value || (qrReady.value && !force)) {
    return
  }
  qrLoading.value = true
  qrError.value = ''
  qrReady.value = false
  try {
    const [config] = await Promise.all([getWeComQrConfigApi(), loadWwLoginSdk()])
    await nextTick()
    const container = qrContainer.value
    const WwLoginCtor = window.WwLogin
    if (!container) {
      throw new Error('二维码容器未就绪')
    }
    if (!WwLoginCtor) {
      throw new Error('二维码组件初始化失败')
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
    qrError.value = resolveQrError(error)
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
      toast.success('企业微信登录成功')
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
          前后端分离的<br />企业级管理后台
        </h1>
        <p class="mt-5 text-base leading-7 text-white/60">
          Spring Boot 4.1.1 提供认证鉴权与多数据源能力，Vue 3 + TypeScript 负责界面呈现，
          开箱即用，专注业务开发。
        </p>
        <ul class="mt-10 space-y-4 text-sm text-white/70">
          <li class="flex items-center gap-3">
            <ShieldCheck class="size-5 text-primary" />
            Sa-Token 统一认证，支持注解与路由双重鉴权
          </li>
          <li class="flex items-center gap-3">
            <Database class="size-5 text-primary" />
            MyBatis-Plus 动态多数据源，配置即可扩展
          </li>
          <li class="flex items-center gap-3">
            <Sparkles class="size-5 text-primary" />
            Tailwind CSS + daisyUI 组件体系，主题随心定制
          </li>
          <li class="flex items-center gap-3">
            <QrCode class="size-5 text-primary" />
            企业微信扫码登录，登录页内直接扫码
          </li>
        </ul>
      </div>

      <p class="relative z-10 text-xs text-white/40">
        © {{ new Date().getFullYear() }} XXXX管理后台. Internal use only.
      </p>
    </section>

    <section class="relative flex w-full items-center justify-center bg-base-100 px-6 lg:w-2/5">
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

        <h2 class="text-2xl font-bold text-base-content">欢迎回来</h2>
        <p class="mt-2 text-sm text-base-content/60">请选择登录方式进入管理后台</p>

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
              :class="
                mode === 'qr'
                  ? 'bg-base-100 text-base-content shadow-sm'
                  : 'text-base-content/60 hover:text-base-content'
              "
              :aria-selected="mode === 'qr'"
              @click="switchMode('qr')"
            >
              <QrCode class="size-4" />
              扫码登录
            </button>
            <button
              type="button"
              role="tab"
              class="tab h-10 gap-2 rounded-lg font-medium transition-colors"
              :class="
                mode === 'password'
                  ? 'bg-base-100 text-base-content shadow-sm'
                  : 'text-base-content/60 hover:text-base-content'
              "
              :aria-selected="mode === 'password'"
              @click="switchMode('password')"
            >
              <KeyRound class="size-4" />
              账号密码
            </button>
          </div>
        </div>

        <div
          class="mt-6 grid grid-rows-1"
          :class="statusLoading || wecomEnabled ? 'min-h-[506px]' : ''"
        >
          <div
            v-show="mode === 'password'"
            class="col-start-1 row-start-1 flex flex-col justify-start"
          >
            <form class="space-y-5" novalidate @submit.prevent="onSubmit">
              <div>
                <label class="mb-2 block text-sm font-medium" for="username">用户名</label>
                <input
                  id="username"
                  v-model="username"
                  type="text"
                  class="input w-full"
                  placeholder="请输入用户名"
                  autocomplete="username"
                />
                <p v-if="errors.username" class="mt-1.5 text-xs text-error">
                  {{ errors.username }}
                </p>
              </div>

              <div>
                <label class="mb-2 block text-sm font-medium" for="password">密码</label>
                <input
                  id="password"
                  v-model="password"
                  type="password"
                  class="input w-full"
                  placeholder="请输入密码"
                  autocomplete="current-password"
                />
                <p v-if="errors.password" class="mt-1.5 text-xs text-error">
                  {{ errors.password }}
                </p>
              </div>

              <button class="btn btn-primary w-full" type="submit" :disabled="loading">
                <span v-if="loading" class="loading loading-spinner loading-sm"></span>
                {{ loading ? '登录中…' : '登录' }}
              </button>
            </form>

            <p class="mt-6 text-center text-xs text-base-content/50">演示账号：admin / 123456</p>
          </div>

          <div
            v-show="mode === 'qr'"
            class="col-start-1 row-start-1 flex flex-col justify-start"
          >
            <div class="rounded-2xl border border-base-300 bg-base-200/40 p-5">
              <div class="flex min-h-[300px] items-center justify-center">
                <div
                  v-if="qrLoading"
                  class="flex flex-col items-center gap-3 text-sm text-base-content/60"
                >
                  <span class="loading loading-spinner loading-md text-primary"></span>
                  正在加载二维码…
                </div>
                <div v-else-if="qrError" class="flex flex-col items-center gap-3 px-4 text-center">
                  <AlertCircle class="size-8 text-error" />
                  <p class="text-sm text-base-content/70">{{ qrError }}</p>
                  <button
                    type="button"
                    class="btn btn-sm btn-outline gap-2"
                    @click="renderQrCode(true)"
                  >
                    <RefreshCw class="size-4" />
                    重新加载
                  </button>
                </div>
                <div
                  v-show="!qrLoading && !qrError"
                  :id="QR_CONTAINER_ID"
                  ref="qrContainer"
                  class="w-full text-center"
                ></div>
              </div>

              <div class="mt-4 flex items-center justify-center gap-2 text-xs text-base-content/50">
                <Smartphone class="size-3.5" />
                打开企业微信「扫一扫」即可登录
              </div>
              <div class="mt-2 flex items-center justify-center">
                <button
                  type="button"
                  class="btn btn-ghost btn-xs gap-1.5"
                  :disabled="qrLoading"
                  @click="renderQrCode(true)"
                >
                  <RefreshCw class="size-3.5" :class="{ 'animate-spin': qrLoading }" />
                  刷新二维码
                </button>
              </div>
            </div>
          </div>
        </div>
      </div>

      <div
        v-if="exchanging"
        class="absolute inset-0 z-20 flex flex-col items-center justify-center gap-3 bg-base-100/90 backdrop-blur-sm"
      >
        <span class="loading loading-spinner loading-lg text-primary"></span>
        <p class="text-sm text-base-content/60">正在完成企业微信登录…</p>
      </div>
    </section>
  </div>
</template>
