<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { toast } from 'vue-sonner'
import {
  Bot,
  History,
  MessageSquarePlus,
  Plus,
  Send,
  Sparkles,
  Square,
  Trash2,
} from 'lucide-vue-next'
import { NButton, NDrawer, NDrawerContent, NSelect, NSpin } from 'naive-ui'
import type { SelectGroupOption } from 'naive-ui'
import {
  availableProvidersApi,
  deleteAiConversationApi,
  listAiConversationsApi,
  listAiMessagesApi,
} from '@/api/ai'
import type { AiAvailableProvider, AiChatMessage, AiConversation } from '@/api/ai'
import { useUserStore } from '@/stores/user'
import { confirm } from '@/composables/confirm'
import { postSse } from '@/utils/sse'
import { t } from '@/i18n'
import MarkdownView from '@/components/MarkdownView.vue'

interface ChatItem {
  key: string
  role: 'user' | 'assistant'
  content: string
  status?: 'success' | 'error' | 'interrupted'
  streaming?: boolean
  modelCode?: string | null
  latencyMs?: number | null
  error?: string
}

const MODEL_STORAGE_KEY = 'ai-selected-model'

const router = useRouter()
const userStore = useUserStore()

const providers = ref<AiAvailableProvider[]>([])
const availabilityLoading = ref(false)
const conversations = ref<AiConversation[]>([])
const conversationsLoading = ref(false)
const currentConversationId = ref<number | null>(null)
const selectedModelId = ref<number | null>(null)
const messages = ref<ChatItem[]>([])
const messagesLoading = ref(false)
const streaming = ref(false)
const input = ref('')
const messagesEl = ref<HTMLElement | null>(null)
const inputEl = ref<HTMLTextAreaElement | null>(null)
const historyVisible = ref(false)

let localSeq = 0
let messageRequest = 0
let stopRequested = false
const abortController = ref<AbortController | null>(null)

/* 打字机：SSE 增量先入队，再按帧平滑消费 */
let frameId = 0
let pendingText = ''
let rawText = ''
let target: ChatItem | null = null

const hasModels = computed(() => providers.value.some((provider) => provider.models.length > 0))
const canSend = computed(() => !streaming.value && selectedModelId.value !== null && input.value.trim() !== '')
const currentTitle = computed(() => {
  const found = conversations.value.find((item) => item.id === currentConversationId.value)
  return found?.title || t('aiChat.newChat')
})
const canOpenProvider = computed(() => userStore.hasPermission('ai:provider:list'))

const modelGroups = computed<SelectGroupOption[]>(() =>
  providers.value
    .filter((provider) => provider.models.length > 0)
    .map((provider) => ({
      type: 'group',
      label: provider.providerName,
      key: `provider-${provider.id}`,
      children: provider.models.map((model) => ({
        label: model.displayName || model.modelCode,
        value: model.id,
      })),
    })),
)

function allModelIds(): number[] {
  return providers.value.flatMap((provider) => provider.models.map((model) => model.id))
}

function modelCodeOf(modelId: number | null): string | null {
  if (modelId === null) return null
  for (const provider of providers.value) {
    const found = provider.models.find((model) => model.id === modelId)
    if (found) return found.modelCode
  }
  return null
}

function applySelectedModel(): void {
  const ids = allModelIds()
  if (!ids.length) {
    selectedModelId.value = null
    return
  }
  let saved: number | null = null
  try {
    const stored = Number(localStorage.getItem(MODEL_STORAGE_KEY))
    saved = Number.isFinite(stored) && stored > 0 ? stored : null
  } catch {
    saved = null
  }
  selectedModelId.value = saved !== null && ids.includes(saved) ? saved : ids[0]
}

watch(selectedModelId, (value) => {
  if (value === null) return
  try {
    localStorage.setItem(MODEL_STORAGE_KEY, String(value))
  } catch {
    // 浏览器禁用存储时仅影响下次默认模型。
  }
})

async function loadAvailability(): Promise<void> {
  availabilityLoading.value = true
  try {
    providers.value = await availableProvidersApi()
    applySelectedModel()
  } catch {
    // 请求拦截器已提示
  } finally {
    availabilityLoading.value = false
  }
}

async function refreshConversations(): Promise<void> {
  conversationsLoading.value = true
  try {
    conversations.value = await listAiConversationsApi()
  } catch {
    // 请求拦截器已提示
  } finally {
    conversationsLoading.value = false
  }
}

function scrollToBottom(force = false): void {
  const el = messagesEl.value
  if (!el) return
  const nearBottom = el.scrollHeight - el.scrollTop - el.clientHeight < 120
  if (force || nearBottom) el.scrollTop = el.scrollHeight
}

function scheduleFrame(): void {
  if (!frameId) frameId = requestAnimationFrame(tick)
}

function tick(): void {
  frameId = 0
  if (!target || !pendingText) return
  const step = Math.max(1, Math.ceil(pendingText.length / 6))
  target.content += pendingText.slice(0, step)
  pendingText = pendingText.slice(step)
  scrollToBottom()
  if (pendingText) scheduleFrame()
}

function flushTypewriter(): void {
  if (frameId) {
    cancelAnimationFrame(frameId)
    frameId = 0
  }
  if (target) target.content = rawText
  pendingText = ''
}

function toItem(message: AiChatMessage): ChatItem {
  return {
    key: `msg-${message.id}`,
    role: message.role === 'user' ? 'user' : 'assistant',
    content: message.content,
    status: message.status,
    modelCode: message.modelCode,
    latencyMs: message.latencyMs,
  }
}

function resetComposer(): void {
  input.value = ''
  nextTick(() => {
    autosize()
    inputEl.value?.focus()
  })
}

function newChat(): void {
  if (streaming.value) return
  messageRequest += 1
  currentConversationId.value = null
  messages.value = []
  historyVisible.value = false
  resetComposer()
}

async function selectConversation(id: number): Promise<void> {
  if (streaming.value || id === currentConversationId.value) {
    historyVisible.value = false
    return
  }
  currentConversationId.value = id
  historyVisible.value = false
  const token = ++messageRequest
  messagesLoading.value = true
  try {
    const list = await listAiMessagesApi(id)
    if (token !== messageRequest) return
    messages.value = list.map(toItem)
    await nextTick()
    scrollToBottom(true)
  } catch {
    if (token === messageRequest) toast.error(t('aiChat.loadMessagesFailed'))
  } finally {
    if (token === messageRequest) messagesLoading.value = false
  }
}

async function removeConversation(conversation: AiConversation): Promise<void> {
  if (streaming.value) return
  const title = conversation.title || t('aiChat.untitled')
  const ok = await confirm(t('aiChat.deleteConfirm', { title }))
  if (!ok) return
  try {
    await deleteAiConversationApi(conversation.id)
    toast.success(t('aiChat.deleteSuccess'))
    if (currentConversationId.value === conversation.id) newChat()
    await refreshConversations()
  } catch {
    // 请求拦截器已提示
  }
}

async function send(): Promise<void> {
  const content = input.value.trim()
  if (!content || streaming.value || selectedModelId.value === null) return
  const modelId = selectedModelId.value
  const modelCode = modelCodeOf(modelId)

  const userItem = reactive<ChatItem>({
    key: `local-${++localSeq}`,
    role: 'user',
    content,
  })
  const assistant = reactive<ChatItem>({
    key: `local-${++localSeq}`,
    role: 'assistant',
    content: '',
    streaming: true,
    status: 'success',
    modelCode,
  })
  messages.value.push(userItem, assistant)
  resetComposer()
  await nextTick()
  scrollToBottom(true)

  target = assistant
  rawText = ''
  pendingText = ''
  streaming.value = true
  stopRequested = false
  let failure = ''
  const controller = new AbortController()
  abortController.value = controller

  try {
    await postSse(
      '/ai/chat/stream',
      { conversationId: currentConversationId.value, modelId, content },
      {
        signal: controller.signal,
        onEvent: (message) => {
          if (message.event === 'start') {
            const payload = JSON.parse(message.data) as { conversationId?: number }
            if (payload.conversationId) currentConversationId.value = payload.conversationId
          } else if (message.event === 'delta') {
            const payload = JSON.parse(message.data) as { content?: string }
            if (payload.content) {
              rawText += payload.content
              pendingText += payload.content
              scheduleFrame()
            }
          } else if (message.event === 'done') {
            const payload = JSON.parse(message.data) as { latencyMs?: number }
            if (typeof payload.latencyMs === 'number') assistant.latencyMs = payload.latencyMs
          } else if (message.event === 'error') {
            const payload = JSON.parse(message.data) as { message?: string }
            failure = payload.message || t('error.requestFailed')
          }
        },
      },
    )
    flushTypewriter()
    if (failure) {
      assistant.status = 'error'
      assistant.error = failure
    }
  } catch (error) {
    flushTypewriter()
    if (stopRequested) {
      assistant.status = 'interrupted'
    } else {
      assistant.status = 'error'
      assistant.error = error instanceof Error ? error.message : String(error)
      toast.error(assistant.error)
    }
  } finally {
    assistant.streaming = false
    streaming.value = false
    abortController.value = null
    target = null
    await refreshConversations()
    await nextTick()
    scrollToBottom()
    inputEl.value?.focus()
  }
}

function stop(): void {
  if (!streaming.value) return
  stopRequested = true
  abortController.value?.abort()
}

function onComposerKeydown(event: KeyboardEvent): void {
  if (event.key !== 'Enter' || event.shiftKey || event.isComposing) return
  event.preventDefault()
  void send()
}

function autosize(): void {
  const el = inputEl.value
  if (!el) return
  el.style.height = 'auto'
  el.style.height = `${Math.min(el.scrollHeight, 168)}px`
}

function goProvider(): void {
  void router.push('/ai/provider')
}

onMounted(async () => {
  await Promise.all([loadAvailability(), refreshConversations()])
  if (currentConversationId.value === null && messages.value.length === 0) {
    inputEl.value?.focus()
  }
})

onBeforeUnmount(() => {
  abortController.value?.abort()
  if (frameId) cancelAnimationFrame(frameId)
})
</script>

<template>
  <div class="flex h-full min-h-[480px] gap-4">
    <aside class="hidden w-64 shrink-0 flex-col overflow-hidden rounded-xl border border-base-300 bg-base-100 md:flex">
      <div class="border-b border-base-300 p-3">
        <NButton block type="primary" secondary :disabled="streaming" @click="newChat">
          <template #icon>
            <MessageSquarePlus class="size-4" />
          </template>
          {{ t('aiChat.newChat') }}
        </NButton>
      </div>
      <div class="flex items-center justify-between px-4 py-2 text-xs font-medium text-base-content/50">
        <span>{{ t('aiChat.conversations') }}</span>
        <NSpin v-if="conversationsLoading" :size="12" />
      </div>
      <div class="min-h-0 flex-1 space-y-1 overflow-y-auto px-2 pb-3">
        <div
          v-for="conversation in conversations"
          :key="conversation.id"
          class="group flex cursor-pointer items-center gap-2 rounded-lg px-3 py-2 text-sm transition-colors"
          :class="
            conversation.id === currentConversationId
              ? 'bg-primary/10 text-primary'
              : 'text-base-content/80 hover:bg-base-200'
          "
          :aria-current="conversation.id === currentConversationId ? 'true' : undefined"
          @click="selectConversation(conversation.id)"
        >
          <span class="min-w-0 flex-1 truncate">{{ conversation.title || t('aiChat.untitled') }}</span>
          <button
            type="button"
            class="cursor-pointer rounded p-1 text-base-content/40 opacity-0 transition-opacity hover:bg-base-content/10 hover:text-error group-hover:opacity-100 focus-visible:opacity-100"
            :aria-label="t('aiChat.deleteConversation')"
            :disabled="streaming"
            @click.stop="removeConversation(conversation)"
          >
            <Trash2 class="size-3.5" />
          </button>
        </div>
        <p v-if="!conversationsLoading && !conversations.length" class="px-3 py-6 text-center text-xs text-base-content/40">
          {{ t('aiChat.emptyConversation') }}
        </p>
      </div>
    </aside>

    <section class="flex min-w-0 flex-1 flex-col overflow-hidden rounded-xl border border-base-300 bg-base-100">
      <header class="flex shrink-0 items-center gap-2 border-b border-base-300 px-4 py-3">
        <NButton quaternary circle size="small" class="md:hidden" :aria-label="t('aiChat.conversations')" @click="historyVisible = true">
          <template #icon>
            <History class="size-4" />
          </template>
        </NButton>
        <NButton quaternary circle size="small" class="md:hidden" :aria-label="t('aiChat.newChat')" :disabled="streaming" @click="newChat">
          <template #icon>
            <Plus class="size-4" />
          </template>
        </NButton>
        <div class="min-w-0 flex-1 truncate text-sm font-medium text-base-content/80">{{ currentTitle }}</div>
        <div class="w-48 shrink-0 sm:w-60">
          <NSelect
            v-model:value="selectedModelId"
            size="small"
            :options="modelGroups"
            :placeholder="t('aiChat.modelPlaceholder')"
            :loading="availabilityLoading"
            :disabled="streaming || !hasModels"
            :clearable="false"
          />
        </div>
      </header>

      <div class="relative min-h-0 flex-1">
        <div ref="messagesEl" class="h-full overflow-y-auto px-4 py-5">
          <div v-if="!messages.length && !messagesLoading" class="flex h-full flex-col items-center justify-center px-6 text-center">
            <div class="mb-3 flex size-12 items-center justify-center rounded-2xl bg-primary/10 text-primary">
              <Sparkles class="size-6" />
            </div>
            <template v-if="hasModels">
              <h2 class="text-base font-semibold text-base-content">{{ t('aiChat.emptyTitle') }}</h2>
              <p class="mt-1 max-w-sm text-sm text-base-content/50">{{ t('aiChat.emptyHint') }}</p>
            </template>
            <template v-else>
              <h2 class="text-base font-semibold text-base-content">{{ t('aiChat.noModelsTitle') }}</h2>
              <p class="mt-1 max-w-sm text-sm text-base-content/50">{{ t('aiChat.noModelsHint') }}</p>
              <NButton v-if="canOpenProvider" class="mt-4" size="small" @click="goProvider">
                {{ t('aiChat.goProvider') }}
              </NButton>
            </template>
          </div>

          <div v-else class="mx-auto flex max-w-3xl flex-col gap-6">
            <template v-for="message in messages" :key="message.key">
              <div v-if="message.role === 'user'" class="flex justify-end">
                <div class="max-w-[85%] whitespace-pre-wrap break-words rounded-2xl rounded-br-sm bg-primary px-4 py-2.5 text-sm text-primary-content">{{ message.content }}</div>
              </div>
              <div v-else class="flex gap-3">
                <div class="mt-0.5 flex size-8 shrink-0 items-center justify-center rounded-full bg-primary/10 text-primary">
                  <Bot class="size-4" />
                </div>
                <div class="min-w-0 flex-1">
                  <div class="mb-1 flex flex-wrap items-center gap-2 text-xs text-base-content/50">
                    <span>{{ t('aiChat.assistant') }}</span>
                    <span v-if="message.modelCode" class="rounded bg-base-200 px-1.5 py-0.5">{{ message.modelCode }}</span>
                    <span v-if="message.latencyMs != null">{{ t('aiChat.latency', { ms: message.latencyMs }) }}</span>
                  </div>
                  <MarkdownView v-if="message.content" :content="message.content" :streaming="message.streaming" />
                  <div v-else-if="message.streaming" class="flex items-center gap-1 py-2 text-base-content/40" :aria-label="t('aiChat.generating')">
                    <span class="size-1.5 animate-bounce rounded-full bg-current" />
                    <span class="size-1.5 animate-bounce rounded-full bg-current [animation-delay:120ms]" />
                    <span class="size-1.5 animate-bounce rounded-full bg-current [animation-delay:240ms]" />
                  </div>
                  <p v-if="message.error" class="mt-1 text-xs text-error">{{ t('aiChat.failed', { message: message.error }) }}</p>
                  <p v-else-if="message.status === 'interrupted'" class="mt-1 text-xs text-warning">{{ t('aiChat.stopped') }}</p>
                  <p v-else-if="message.status === 'error'" class="mt-1 text-xs text-error">{{ t('aiChat.errorStatus') }}</p>
                </div>
              </div>
            </template>
          </div>
        </div>

        <div v-if="messagesLoading" class="absolute inset-0 flex items-center justify-center bg-base-100/70">
          <NSpin size="small" />
        </div>
      </div>

      <footer class="shrink-0 border-t border-base-300 p-3">
        <div class="mx-auto flex max-w-3xl items-end gap-2">
          <textarea
            ref="inputEl"
            v-model="input"
            rows="1"
            maxlength="8000"
            class="max-h-[168px] min-h-[42px] w-full resize-none rounded-xl border border-base-300 bg-base-100 px-3 py-2.5 text-sm leading-6 text-base-content outline-none transition-colors placeholder:text-base-content/40 focus:border-primary/60"
            :placeholder="hasModels ? t('aiChat.inputPlaceholder') : t('aiChat.noModelsTitle')"
            :disabled="!hasModels"
            :aria-label="t('aiChat.inputPlaceholder')"
            @keydown="onComposerKeydown"
            @input="autosize"
          />
          <NButton
            v-if="streaming"
            circle
            size="medium"
            type="warning"
            secondary
            :aria-label="t('aiChat.stop')"
            @click="stop"
          >
            <template #icon>
              <Square class="size-4" />
            </template>
          </NButton>
          <NButton
            v-else
            circle
            size="medium"
            type="primary"
            :disabled="!canSend"
            :aria-label="t('aiChat.send')"
            @click="send"
          >
            <template #icon>
              <Send class="size-4" />
            </template>
          </NButton>
        </div>
      </footer>
    </section>

    <NDrawer v-model:show="historyVisible" placement="left" :width="280">
      <NDrawerContent :title="t('aiChat.conversations')" :native-scrollbar="false">
        <NButton block type="primary" secondary :disabled="streaming" @click="newChat">
          <template #icon>
            <MessageSquarePlus class="size-4" />
          </template>
          {{ t('aiChat.newChat') }}
        </NButton>
        <div class="mt-3 space-y-1">
          <div
            v-for="conversation in conversations"
            :key="conversation.id"
            class="flex cursor-pointer items-center gap-2 rounded-lg px-3 py-2 text-sm"
            :class="
              conversation.id === currentConversationId
                ? 'bg-primary/10 text-primary'
                : 'text-base-content/80 hover:bg-base-200'
            "
            @click="selectConversation(conversation.id)"
          >
            <span class="min-w-0 flex-1 truncate">{{ conversation.title || t('aiChat.untitled') }}</span>
            <button
              type="button"
              class="cursor-pointer rounded p-1 text-base-content/40 hover:bg-base-content/10 hover:text-error"
              :aria-label="t('aiChat.deleteConversation')"
              :disabled="streaming"
              @click.stop="removeConversation(conversation)"
            >
              <Trash2 class="size-3.5" />
            </button>
          </div>
          <p v-if="!conversations.length" class="px-3 py-6 text-center text-xs text-base-content/40">
            {{ t('aiChat.emptyConversation') }}
          </p>
        </div>
      </NDrawerContent>
    </NDrawer>
  </div>
</template>
