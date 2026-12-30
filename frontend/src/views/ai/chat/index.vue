<script setup lang="ts">
import { computed, h, nextTick, onActivated, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { toast } from 'vue-sonner'
import {
  Bot,
  Copy,
  Download,
  History,
  Inbox,
  MessageSquarePlus,
  Pencil,
  Plus,
  RotateCcw,
  Search,
  Send,
  Sparkles,
  Square,
  Trash2,
  X,
} from 'lucide-vue-next'
import { NButton, NDrawer, NDrawerContent, NDropdown, NSelect, NSpin } from 'naive-ui'
import type { DropdownOption, SelectGroupOption, SelectOption } from 'naive-ui'
import copy from 'copy-to-clipboard'
import dayjs from 'dayjs'
import {
  availableProvidersApi,
  deleteAiConversationApi,
  deleteAiMessageApi,
  listAiConversationsApi,
  listAiMessagesApi,
  renameAiConversationApi,
  updateAiConversationModelApi,
} from '@/api/ai'
import type { AiAvailableProvider, AiChatMessage, AiConversation } from '@/api/ai'
import { useUserStore } from '@/stores/user'
import { confirm } from '@/composables/confirm'
import { postSse } from '@/utils/sse'
import {
  COMPOSER_AUTO_MAX_HEIGHT,
  COMPOSER_MIN_HEIGHT,
  clampComposerHeight,
  composerMaxHeight,
} from '@/utils/composer-height'
import { captureScroll, restoredScrollTop } from '@/utils/scroll-anchor'
import type { ScrollSnapshot } from '@/utils/scroll-anchor'
import { pickDefaultModelId, parseStoredModelId, resolveConversationModelId } from '@/utils/ai-model-selection'
import { findRetryUserMessageId, resolveMessageUsage, summarizeConversationUsage } from '@/utils/ai-chat'
import { buildConversationExport } from '@/utils/ai-export'
import type { AiExportFormat } from '@/utils/ai-export'
import { AUDIT_TIME_FORMAT, saveBlob } from '@/utils/audit-log'
import { formatSeconds } from '@/utils/latency'
import { STORAGE_KEYS } from '@/utils/storage'
import { t } from '@/i18n'
import MarkdownView from '@/components/MarkdownView.vue'
import ProviderLogo from '@/components/ProviderLogo.vue'
import AsyncState from '@/components/AsyncState.vue'

interface ChatItem {
  key: string
  id?: number
  role: 'user' | 'assistant'
  content: string
  status?: 'success' | 'error' | 'interrupted'
  streaming?: boolean
  modelCode?: string | null
  latencyMs?: number | null
  promptTokens?: number | null
  completionTokens?: number | null
  error?: string
}

const router = useRouter()
const userStore = useUserStore()

const providers = ref<AiAvailableProvider[]>([])
const availabilityLoading = ref(false)
const conversations = ref<AiConversation[]>([])
const conversationsLoading = ref(false)
const historyError = ref<string | null>(null)
const historyKeyword = ref('')
const appliedKeyword = ref('')
let historyTimer: ReturnType<typeof setTimeout> | null = null
let historyRequest = 0
const currentConversationId = ref<number | null>(null)
const currentConversationTitle = ref('')
let messageRequest = 0
const selectedModelId = ref<number | null>(null)
const messages = ref<ChatItem[]>([])
const messagesLoading = ref(false)
const messagesError = ref<string | null>(null)
const streaming = ref(false)
const input = ref('')
const messagesEl = ref<HTMLElement | null>(null)
const inputEl = ref<HTMLTextAreaElement | null>(null)
const historyVisible = ref(false)
const renamingId = ref<number | null>(null)
const renameDraft = ref('')

/* 输入框高度：null 表示跟随内容自动增长，非 null 表示用户手动拖拽过 */
const viewportHeight = ref(window.innerHeight)
const composerCeiling = computed(() => composerMaxHeight(viewportHeight.value))
const composerHeight = ref<number | null>(null)
const composerHeightNow = ref(COMPOSER_MIN_HEIGHT)
const resizing = ref(false)
let dragStartY = 0
let dragStartHeight = 0

let localSeq = 0
let stopRequested = false
const abortController = ref<AbortController | null>(null)
/* 生成中的删除需要等本轮流结束后再调删除接口，避免后端还在写消息 */
let streamCompletion: Promise<void> | null = null
let completeStream: (() => void) | null = null

/* 打字机：SSE 增量先入队，再按帧平滑消费 */
let frameId = 0
let pendingText = ''
let rawText = ''
let target: ChatItem | null = null

const hasModels = computed(() => providers.value.some((provider) => provider.models.length > 0))
const canSend = computed(() => !streaming.value && selectedModelId.value !== null && input.value.trim() !== '')
const currentTitle = computed(() => currentConversationTitle.value || t('aiChat.newChat'))
const canOpenProvider = computed(() => userStore.hasPermission('ai:provider:list'))
const conversationUsage = computed(() => summarizeConversationUsage(messages.value))
const headerUsageText = computed(() => {
  if (!messages.value.length) return ''
  if (!conversationUsage.value) return t('aiChat.usageUnavailable')
  return t('aiChat.sessionUsage', {
    prompt: conversationUsage.value.prompt,
    completion: conversationUsage.value.completion,
  })
})
const canExport = computed(
  () => !streaming.value && !messagesLoading.value && messages.value.length > 0,
)
const exportOptions = computed<DropdownOption[]>(() => [
  { label: t('aiChat.exportMarkdown'), key: 'markdown' },
  { label: t('aiChat.exportJson'), key: 'json' },
])

function tokenUsageText(message: ChatItem): string | null {
  const usage = resolveMessageUsage(message)
  return usage
    ? t('aiChat.tokenUsage', { prompt: usage.prompt, completion: usage.completion })
    : null
}

const modelGroups = computed<SelectGroupOption[]>(() =>
  providers.value
    .filter((provider) => provider.models.length > 0)
    .map((provider) => ({
      type: 'group',
      label: provider.providerName,
      key: `provider-${provider.id}`,
      logoUrl: provider.logoUrl ?? null,
      children: provider.models.map((model) => ({
        label: model.displayName || model.modelCode,
        value: model.id,
        logoUrl: provider.logoUrl ?? null,
        providerName: provider.providerName,
      })),
    })),
)

/* 分组标题与模型项共用一个渲染函数：供应商图标 + 文本，未配置或加载失败时回退首字母 */
function renderModelLabel(option: SelectOption | SelectGroupOption) {
  const isGroup = 'type' in option && option.type === 'group'
  const label = String(option.label ?? '')
  const name = isGroup ? label : String(option.providerName ?? label)
  return h('div', { class: 'flex min-w-0 items-center gap-2' }, [
    h(ProviderLogo, { name, logoUrl: option.logoUrl as string | null, size: 18 }),
    h('span', { class: 'truncate' }, label),
  ])
}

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

function readLastModelId(): number | null {
  try {
    return parseStoredModelId(localStorage.getItem(STORAGE_KEYS.aiSelectedModel))
  } catch {
    return null
  }
}

function persistLastModelId(modelId: number): void {
  try {
    localStorage.setItem(STORAGE_KEYS.aiSelectedModel, String(modelId))
  } catch {
    // 浏览器禁用存储时仅影响下次默认模型。
  }
}

function applyDefaultModel(): void {
  selectedModelId.value = pickDefaultModelId(allModelIds(), readLastModelId())
}

function restoreConversationModel(conversation: AiConversation | undefined): void {
  if (!conversation) return
  const result = resolveConversationModelId(conversation.modelId, allModelIds(), readLastModelId())
  selectedModelId.value = result.modelId
  if (!result.stale || result.modelId === null) return
  // 会话记录的模型已被删除或停用：回退到可用模型，并顺手修复会话记录
  const previous = conversation.modelId
  conversation.modelId = result.modelId
  void updateAiConversationModelApi(conversation.id, result.modelId).catch(() => {
    if (conversation.modelId === result.modelId) conversation.modelId = previous
  })
}

function onModelChange(value: number | null): void {
  selectedModelId.value = value
  if (value === null) return
  persistLastModelId(value)
  const conversationId = currentConversationId.value
  if (conversationId === null) return
  const conversation = conversations.value.find((item) => item.id === conversationId)
  if (!conversation || conversation.modelId === value) return
  const previous = conversation.modelId
  conversation.modelId = value
  void updateAiConversationModelApi(conversationId, value).catch(() => {
    if (conversation.modelId === value) conversation.modelId = previous
  })
}

async function loadAvailability(): Promise<void> {
  availabilityLoading.value = true
  try {
    providers.value = await availableProvidersApi()
    applyDefaultModel()
  } catch {
    // 请求拦截器已提示
  } finally {
    availabilityLoading.value = false
  }
}

function setConversationTitle(id: number, title: string): void {
  const found = conversations.value.find((item) => item.id === id)
  if (found) found.title = title
  if (currentConversationId.value === id) currentConversationTitle.value = title
}

function syncConversationTitle(): void {
  const id = currentConversationId.value
  if (id === null) return
  const found = conversations.value.find((item) => item.id === id)
  if (found) currentConversationTitle.value = found.title || ''
}

async function refreshConversations(keyword: string = appliedKeyword.value): Promise<void> {
  const trimmed = keyword.trim()
  const token = ++historyRequest
  conversationsLoading.value = true
  historyError.value = null
  try {
    const list = await listAiConversationsApi(trimmed)
    if (token !== historyRequest) return
    conversations.value = list
    appliedKeyword.value = trimmed
    syncConversationTitle()
  } catch {
    if (token !== historyRequest) return
    historyError.value = t('aiChat.historyLoadFailed')
    if (conversations.value.length > 0) toast.error(historyError.value)
  } finally {
    if (token === historyRequest) conversationsLoading.value = false
  }
}

function onHistoryInput(event: Event): void {
  if (event.target instanceof HTMLInputElement) historyKeyword.value = event.target.value
  if (historyTimer) clearTimeout(historyTimer)
  historyTimer = setTimeout(() => {
    historyTimer = null
    void refreshConversations(historyKeyword.value)
  }, 300)
}

function submitHistorySearch(): void {
  if (historyTimer) {
    clearTimeout(historyTimer)
    historyTimer = null
  }
  void refreshConversations(historyKeyword.value)
}

function clearHistorySearch(): void {
  historyKeyword.value = ''
  submitHistorySearch()
}

function retryHistory(): void {
  void refreshConversations(historyKeyword.value)
}

function onConversationKeydown(event: KeyboardEvent, id: number): void {
  if (event.target !== event.currentTarget) return
  if (event.key !== 'Enter' && event.key !== ' ') return
  event.preventDefault()
  void selectConversation(id)
}

/* 切页签时 keep-alive 摘挂 DOM 会丢失列表 scrollTop，滚动时记快照、回来时恢复 */
let scrollSnapshot: ScrollSnapshot = { top: 0, atBottom: true }

function onMessagesScroll(): void {
  const el = messagesEl.value
  // keep-alive 摘挂 DOM 时会触发 scroll 且尺寸归零，此时不能覆盖快照
  if (!el || !el.isConnected || el.clientHeight === 0) return
  scrollSnapshot = captureScroll(el)
}

function scrollToBottom(force = false): void {
  const el = messagesEl.value
  if (!el) return
  if (force || captureScroll(el).atBottom) el.scrollTop = el.scrollHeight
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
    id: message.id,
    role: message.role === 'user' ? 'user' : 'assistant',
    content: message.content,
    status: message.status,
    modelCode: message.modelCode,
    latencyMs: message.latencyMs,
    promptTokens: message.promptTokens,
    completionTokens: message.completionTokens,
  }
}

function resetComposer(): void {
  input.value = ''
  nextTick(() => {
    applyComposerHeight()
    inputEl.value?.focus()
  })
}

function newChat(): void {
  if (streaming.value) return
  messageRequest += 1
  currentConversationId.value = null
  currentConversationTitle.value = ''
  messages.value = []
  messagesError.value = null
  messagesLoading.value = false
  historyVisible.value = false
  applyDefaultModel()
  resetComposer()
}

async function loadConversation(id: number): Promise<void> {
  const token = ++messageRequest
  messagesLoading.value = true
  messagesError.value = null
  try {
    const list = await listAiMessagesApi(id)
    if (token !== messageRequest) return
    messages.value = list.map(toItem)
    await nextTick()
    scrollToBottom(true)
  } catch {
    if (token !== messageRequest) return
    messagesError.value = t('aiChat.loadMessagesFailed')
  } finally {
    if (token === messageRequest) messagesLoading.value = false
  }
}

function retryMessages(): void {
  const id = currentConversationId.value
  if (id !== null) void loadConversation(id)
}

async function selectConversation(id: number): Promise<void> {
  if (id === currentConversationId.value) {
    historyVisible.value = false
    return
  }
  if (streaming.value) {
    const ok = await confirm(t('aiChat.switchStopConfirm'))
    if (!ok) return
    const pending = streamCompletion
    stop()
    if (pending) await pending
  }
  historyVisible.value = false
  currentConversationId.value = id
  currentConversationTitle.value = ''
  const conversation = conversations.value.find((item) => item.id === id)
  currentConversationTitle.value = conversation?.title || ''
  restoreConversationModel(conversation)
  messages.value = []
  messagesError.value = null
  await loadConversation(id)
}

/* 删除单条消息后需要按原会话重载消息（selectConversation 同 id 会直接返回） */
async function reloadConversationMessages(conversationId: number): Promise<void> {
  const token = ++messageRequest
  const el = messagesEl.value
  const snapshot = el ? captureScroll(el) : null
  try {
    const list = await listAiMessagesApi(conversationId)
    if (token !== messageRequest || currentConversationId.value !== conversationId) return
    messages.value = list.map(toItem)
    await nextTick()
    const current = messagesEl.value
    if (current && snapshot) current.scrollTop = restoredScrollTop(current, snapshot)
  } catch {
    if (token === messageRequest && currentConversationId.value === conversationId) {
      toast.error(t('aiChat.loadMessagesFailed'))
    }
  }
}

async function copyMessage(message: ChatItem): Promise<void> {
  const copied = await copy(message.content)
  if (!copied) {
    toast.error(t('aiChat.copyFailed'))
    return
  }
  toast.success(t('aiChat.copyMessageSuccess'))
}

async function removeMessage(message: ChatItem): Promise<void> {
  const conversationId = currentConversationId.value
  if (message.id == null || conversationId === null || streaming.value) return
  const ok = await confirm(t('aiChat.deleteMessageConfirm'), {
    danger: true,
    detail: t('common.dangerHint'),
  })
  if (!ok) return
  try {
    await deleteAiMessageApi(message.id)
    toast.success(t('aiChat.deleteMessageSuccess'))
    if (currentConversationId.value === conversationId) {
      await reloadConversationMessages(conversationId)
    }
    await refreshConversations()
  } catch {
    // 请求拦截器已提示
  }
}

async function startRename(conversation: AiConversation): Promise<void> {
  renamingId.value = conversation.id
  renameDraft.value = conversation.title || ''
  await nextTick()
  const input = [...document.querySelectorAll<HTMLInputElement>('[data-rename-input]')]
    .find((el) => el.offsetParent !== null)
  input?.focus()
  input?.select()
}

function cancelRename(): void {
  renamingId.value = null
  renameDraft.value = ''
}

async function commitRename(conversation: AiConversation): Promise<void> {
  if (renamingId.value !== conversation.id) return
  const title = renameDraft.value.trim()
  if (!title) {
    toast.error(t('aiChat.renameEmpty'))
    return
  }
  if (title === (conversation.title ?? '')) {
    cancelRename()
    return
  }
  renamingId.value = null
  renameDraft.value = ''
  try {
    await renameAiConversationApi(conversation.id, title)
    setConversationTitle(conversation.id, title)
    toast.success(t('aiChat.renameSuccess'))
  } catch {
    // 请求拦截器已提示
  }
}

async function removeConversation(conversation: AiConversation): Promise<void> {
  const title = conversation.title || t('aiChat.untitled')
  const ok = await confirm(t('aiChat.deleteConfirm', { title }), {
    danger: true,
    detail: t('common.dangerHint'),
  })
  if (!ok) return
  if (streaming.value) {
    const pending = streamCompletion
    stop()
    if (pending) await pending
  }
  try {
    await deleteAiConversationApi(conversation.id)
    toast.success(t('aiChat.deleteSuccess'))
    if (currentConversationId.value === conversation.id) newChat()
    await refreshConversations()
  } catch {
    // 请求拦截器已提示
  }
}

function exportConversation(format: AiExportFormat): void {
  if (!canExport.value) return
  try {
    const now = dayjs()
    const result = buildConversationExport({
      title: currentConversationTitle.value,
      exportedAt: now.format(AUDIT_TIME_FORMAT),
      timestamp: now.format('YYYYMMDD-HHmm'),
      format,
      labels: {
        user: t('aiChat.roleUser'),
        assistant: t('aiChat.assistant'),
        system: t('aiChat.roleSystem'),
        untitled: t('aiChat.untitled'),
        exportedAt: t('aiChat.exportedAt'),
        model: t('aiChat.exportModel'),
        messages: t('aiChat.exportMessageCount'),
        empty: t('aiChat.exportEmpty'),
        failed: t('aiChat.exportStatusError'),
        interrupted: t('aiChat.exportStatusInterrupted'),
        latency: t('aiChat.exportLatency'),
        inputTokens: t('aiChat.exportInputTokens'),
        outputTokens: t('aiChat.exportOutputTokens'),
      },
      messages: messages.value.map((message) => ({
        id: message.id ?? null,
        role: message.role,
        content: message.content,
        status: message.status ?? null,
        modelCode: message.modelCode ?? null,
        promptTokens: message.promptTokens ?? null,
        completionTokens: message.completionTokens ?? null,
        latencyMs: message.latencyMs ?? null,
      })),
    })
    saveBlob(new Blob([result.content], { type: result.mime }), result.filename)
    toast.success(t('aiChat.exportSuccess'))
  } catch {
    toast.error(t('aiChat.exportFailed'))
  }
}

function onExportSelect(key: string | number): void {
  if (key === 'markdown' || key === 'json') exportConversation(key)
}

async function streamAssistant(
  assistant: ChatItem,
  body: { conversationId: number | null; modelId: number; content?: string; retryUserMessageId?: number },
  userItem?: ChatItem,
): Promise<void> {
  target = assistant
  rawText = ''
  pendingText = ''
  streaming.value = true
  stopRequested = false
  streamCompletion = new Promise((resolve) => {
    completeStream = resolve
  })
  let failure = ''
  const controller = new AbortController()
  abortController.value = controller
  await nextTick()
  scrollToBottom(true)

  try {
    await postSse('/ai/chat/stream', body, {
      signal: controller.signal,
      onEvent: (message) => {
        if (message.event === 'start') {
          const payload = JSON.parse(message.data) as {
            conversationId?: number
            userMessageId?: number
            title?: string
          }
          if (typeof payload.conversationId === 'number') {
            currentConversationId.value = payload.conversationId
          }
          if (typeof payload.userMessageId === 'number' && userItem) {
            userItem.id = payload.userMessageId
          }
          if (payload.title) {
            const id = currentConversationId.value
            if (id !== null) setConversationTitle(id, payload.title)
            else currentConversationTitle.value = payload.title
          }
        } else if (message.event === 'delta') {
          const payload = JSON.parse(message.data) as { content?: string }
          if (payload.content) {
            rawText += payload.content
            pendingText += payload.content
            scheduleFrame()
          }
        } else if (message.event === 'done') {
          const payload = JSON.parse(message.data) as {
            conversationId?: number
            messageId?: number
            latencyMs?: number
            promptTokens?: number
            completionTokens?: number
          }
          if (typeof payload.conversationId === 'number') {
            currentConversationId.value = payload.conversationId
          }
          if (typeof payload.messageId === 'number' && payload.messageId > 0) {
            assistant.id = payload.messageId
          }
          if (typeof payload.latencyMs === 'number') assistant.latencyMs = payload.latencyMs
          if (typeof payload.promptTokens === 'number' && Number.isFinite(payload.promptTokens)) {
            assistant.promptTokens = payload.promptTokens
          }
          if (
            typeof payload.completionTokens === 'number' &&
            Number.isFinite(payload.completionTokens)
          ) {
            assistant.completionTokens = payload.completionTokens
          }
        } else if (message.event === 'error') {
          const payload = JSON.parse(message.data) as { conversationId?: number; message?: string }
          if (typeof payload.conversationId === 'number') {
            currentConversationId.value = payload.conversationId
          }
          failure = payload.message || t('aiChat.sendFailed')
        }
      },
    })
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
    completeStream?.()
    completeStream = null
    streamCompletion = null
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
  messagesError.value = null
  messages.value.push(userItem, assistant)
  resetComposer()
  await streamAssistant(
    assistant,
    { conversationId: currentConversationId.value, modelId, content },
    userItem,
  )
}

function canRetryMessage(message: ChatItem, index: number): boolean {
  return (
    message.role === 'assistant' &&
    !streaming.value &&
    currentConversationId.value !== null &&
    selectedModelId.value !== null &&
    findRetryUserMessageId(messages.value, index) !== null
  )
}

async function retryMessage(message: ChatItem, index: number): Promise<void> {
  if (streaming.value) return
  const conversationId = currentConversationId.value
  const modelId = selectedModelId.value
  if (conversationId === null || modelId === null) return
  const retryUserMessageId = findRetryUserMessageId(messages.value, index)
  if (retryUserMessageId === null) return
  message.id = undefined
  message.content = ''
  message.status = 'success'
  message.error = undefined
  message.latencyMs = null
  message.promptTokens = null
  message.completionTokens = null
  message.modelCode = modelCodeOf(modelId)
  message.streaming = true
  await streamAssistant(message, { conversationId, modelId, retryUserMessageId })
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

function applyComposerHeight(): void {
  const el = inputEl.value
  if (!el) return
  el.style.height = 'auto'
  const content = Math.min(el.scrollHeight, COMPOSER_AUTO_MAX_HEIGHT)
  const manual = composerHeight.value
  const next = clampComposerHeight(manual === null ? content : Math.max(manual, content), viewportHeight.value)
  el.style.height = `${next}px`
  composerHeightNow.value = next
}

function persistComposerHeight(): void {
  if (composerHeight.value === null) return
  try {
    localStorage.setItem(STORAGE_KEYS.aiComposerHeight, String(Math.round(composerHeight.value)))
  } catch {
    // 浏览器禁用存储时仅本次会话生效。
  }
}

function readStoredHeight(): number | null {
  try {
    const stored = Number(localStorage.getItem(STORAGE_KEYS.aiComposerHeight))
    if (!Number.isFinite(stored) || stored <= 0) return null
    return clampComposerHeight(stored, viewportHeight.value)
  } catch {
    return null
  }
}

function resetComposerHeight(): void {
  composerHeight.value = null
  try {
    localStorage.removeItem(STORAGE_KEYS.aiComposerHeight)
  } catch {
    // 存储不可用不影响本次重置。
  }
  applyComposerHeight()
}

function onResizeStart(event: PointerEvent): void {
  const el = inputEl.value
  if (!el) return
  ;(event.currentTarget as HTMLElement).setPointerCapture(event.pointerId)
  resizing.value = true
  dragStartY = event.clientY
  dragStartHeight = el.getBoundingClientRect().height
}

function onResizeMove(event: PointerEvent): void {
  if (!resizing.value) return
  composerHeight.value = clampComposerHeight(
    dragStartHeight + (dragStartY - event.clientY),
    viewportHeight.value,
  )
  applyComposerHeight()
}

function onResizeEnd(event: PointerEvent): void {
  if (!resizing.value) return
  resizing.value = false
  const handle = event.currentTarget as HTMLElement
  if (handle.hasPointerCapture(event.pointerId)) handle.releasePointerCapture(event.pointerId)
  persistComposerHeight()
}

function onResizeKeydown(event: KeyboardEvent): void {
  if (event.key !== 'ArrowUp' && event.key !== 'ArrowDown') return
  event.preventDefault()
  const base = composerHeight.value ?? composerHeightNow.value
  const delta = event.key === 'ArrowUp' ? 16 : -16
  composerHeight.value = clampComposerHeight(base + delta, viewportHeight.value)
  applyComposerHeight()
  persistComposerHeight()
}

function onWindowResize(): void {
  viewportHeight.value = window.innerHeight
  if (composerHeight.value !== null) {
    composerHeight.value = clampComposerHeight(composerHeight.value, viewportHeight.value)
  }
  applyComposerHeight()
}

function goProvider(): void {
  void router.push('/ai/provider')
}

onMounted(async () => {
  viewportHeight.value = window.innerHeight
  composerHeight.value = readStoredHeight()
  applyComposerHeight()
  window.addEventListener('resize', onWindowResize)
  await Promise.all([loadAvailability(), refreshConversations()])
  if (currentConversationId.value === null && messages.value.length === 0) {
    // 刷新页面后默认打开最近一条会话，而不是空白新对话
    const latest = conversations.value[0]
    if (latest) {
      await selectConversation(latest.id)
    } else {
      inputEl.value?.focus()
    }
  }
})

onActivated(async () => {
  await nextTick()
  const el = messagesEl.value
  if (el) el.scrollTop = restoredScrollTop(el, scrollSnapshot)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', onWindowResize)
  if (historyTimer) clearTimeout(historyTimer)
  abortController.value?.abort()
  if (frameId) cancelAnimationFrame(frameId)
})
</script>

<template>
  <div class="flex h-full min-h-[480px] gap-4">
    <aside class="hidden w-64 shrink-0 flex-col overflow-hidden rounded-xl border border-base-300 bg-base-100 md:flex">
      <div class="space-y-2 border-b border-base-300 p-3">
        <NButton block type="primary" secondary :disabled="streaming" @click="newChat">
          <template #icon>
            <MessageSquarePlus class="size-4" />
          </template>
          {{ t('aiChat.newChat') }}
        </NButton>
        <div class="relative">
          <Search
            class="pointer-events-none absolute top-1/2 left-2.5 size-3.5 -translate-y-1/2 text-base-content/40"
            aria-hidden="true"
          />
          <input
            :value="historyKeyword"
            type="text"
            autocomplete="off"
            spellcheck="false"
            class="h-9 w-full rounded-lg border border-base-300 bg-base-200/50 pr-8 pl-8 text-sm text-base-content outline-none transition-colors placeholder:text-base-content/40 focus:border-primary/50 focus:bg-base-100"
            :placeholder="t('aiChat.searchPlaceholder')"
            :aria-label="t('aiChat.searchConversations')"
            @input="onHistoryInput"
            @keydown.enter.prevent="submitHistorySearch"
          />
          <NSpin
            v-if="conversationsLoading"
            :size="12"
            class="absolute top-1/2 right-2.5 -translate-y-1/2"
          />
          <button
            v-else-if="historyKeyword"
            type="button"
            class="absolute top-1/2 right-1.5 -translate-y-1/2 cursor-pointer rounded p-1 text-base-content/40 transition-colors hover:bg-base-content/10 hover:text-base-content"
            :aria-label="t('aiChat.clearSearch')"
            :title="t('aiChat.clearSearch')"
            @click="clearHistorySearch"
          >
            <X class="size-3.5" />
          </button>
        </div>
      </div>
      <div class="flex items-center justify-between px-4 py-2 text-xs font-medium text-base-content/50">
        <span>{{ t('aiChat.conversations') }}</span>
        <NSpin v-if="conversationsLoading && conversations.length > 0" :size="12" />
      </div>
      <div class="min-h-0 flex-1 overflow-y-auto px-2 pb-3">
        <AsyncState
          :loading="conversationsLoading && conversations.length === 0"
          :error="conversations.length === 0 ? historyError : null"
          :empty="conversations.length === 0"
          skeleton="list"
          :skeleton-rows="6"
          @retry="retryHistory"
        >
          <template #empty>
            <span class="flex size-10 items-center justify-center rounded-full bg-base-content/5 text-base-content/40">
              <Inbox class="size-5" aria-hidden="true" />
            </span>
            <p class="text-sm font-medium text-base-content/70">
              {{ appliedKeyword ? t('aiChat.historyNoMatch') : t('aiChat.historyEmpty') }}
            </p>
            <NButton v-if="appliedKeyword" size="tiny" secondary @click="clearHistorySearch">
              {{ t('aiChat.clearSearch') }}
            </NButton>
          </template>
          <div class="space-y-1">
            <div
              v-for="conversation in conversations"
              :key="conversation.id"
              class="group flex cursor-pointer items-center gap-2 rounded-lg px-3 py-2 text-sm transition-colors focus-visible:bg-base-200 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary/40"
              :class="
                conversation.id === currentConversationId
                  ? 'bg-primary/10 text-primary'
                  : 'text-base-content/80 hover:bg-base-200'
              "
              :role="renamingId === conversation.id ? undefined : 'button'"
              :tabindex="renamingId === conversation.id ? undefined : 0"
              :aria-current="conversation.id === currentConversationId ? 'true' : undefined"
              @click="selectConversation(conversation.id)"
              @keydown="onConversationKeydown($event, conversation.id)"
            >
              <input
                v-if="renamingId === conversation.id"
                v-model="renameDraft"
                data-rename-input
                maxlength="50"
                class="min-w-0 flex-1 rounded border border-primary/50 bg-base-100 px-2 py-0.5 text-sm text-base-content outline-none"
                :aria-label="t('aiChat.renameConversation')"
                @click.stop
                @keydown.enter.prevent="commitRename(conversation)"
                @keydown.esc.prevent="cancelRename()"
                @blur="commitRename(conversation)"
              />
              <span v-else class="min-w-0 flex-1 truncate">{{ conversation.title || t('aiChat.untitled') }}</span>
              <button
                v-if="renamingId !== conversation.id"
                type="button"
                class="cursor-pointer rounded p-1 text-base-content/40 opacity-100 transition-opacity hover:bg-base-content/10 hover:text-primary md:opacity-0 md:group-focus-within:opacity-100 md:group-hover:opacity-100"
                :aria-label="t('aiChat.renameConversation')"
                :title="t('aiChat.renameConversation')"
                @click.stop="startRename(conversation)"
                @keydown.stop
              >
                <Pencil class="size-3.5" />
              </button>
              <button
                v-if="renamingId !== conversation.id"
                type="button"
                class="cursor-pointer rounded p-1 text-base-content/40 opacity-100 transition-opacity hover:bg-base-content/10 hover:text-error md:opacity-0 md:group-focus-within:opacity-100 md:group-hover:opacity-100"
                :aria-label="t('aiChat.deleteConversation')"
                :title="t('aiChat.deleteConversation')"
                @click.stop="removeConversation(conversation)"
                @keydown.stop
              >
                <Trash2 class="size-3.5" />
              </button>
            </div>
          </div>
        </AsyncState>
      </div>
    </aside>

    <section class="flex min-w-0 flex-1 flex-col overflow-hidden rounded-xl border border-base-300 bg-base-100">
      <header class="flex min-h-[3.5rem] shrink-0 items-center gap-2 border-b border-base-300 px-4 py-2.5">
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
        <div class="min-w-0 flex-1">
          <div class="truncate text-sm font-medium text-base-content/80" :title="currentTitle">{{ currentTitle }}</div>
          <div class="h-4 truncate text-[11px] leading-4 text-base-content/45" :title="headerUsageText">
            {{ headerUsageText }}
          </div>
        </div>
        <NDropdown
          trigger="click"
          :options="exportOptions"
          :disabled="!canExport"
          @select="onExportSelect"
        >
          <NButton
            quaternary
            circle
            size="small"
            :disabled="!canExport"
            :aria-label="t('aiChat.exportConversation')"
            :title="t('aiChat.exportConversation')"
          >
            <template #icon>
              <Download class="size-4" />
            </template>
          </NButton>
        </NDropdown>
      </header>

      <div class="relative min-h-0 flex-1">
        <div ref="messagesEl" class="h-full overflow-y-auto px-4 py-5" @scroll.passive="onMessagesScroll">
          <div v-if="messagesError && !messagesLoading" class="flex h-full items-center justify-center px-4">
            <AsyncState class="w-full max-w-md" :error="messagesError" @retry="retryMessages" />
          </div>
          <div v-else-if="!messages.length && !messagesLoading" class="flex h-full flex-col items-center justify-center px-6 text-center">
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

          <div v-else-if="messages.length" class="mx-auto flex max-w-3xl flex-col gap-6">
            <template v-for="(message, index) in messages" :key="message.key">
              <div v-if="message.role === 'user'" class="group flex flex-col items-end gap-1">
                <div class="max-w-[85%] whitespace-pre-wrap break-words rounded-2xl rounded-br-sm bg-primary px-4 py-2.5 text-sm text-primary-content">{{ message.content }}</div>
                <div class="flex items-center gap-1 opacity-100 transition-opacity md:opacity-0 md:group-focus-within:opacity-100 md:group-hover:opacity-100">
                  <button
                    type="button"
                    class="cursor-pointer rounded p-1 text-base-content/40 transition-colors hover:bg-base-content/10 hover:text-primary"
                    :aria-label="t('aiChat.copyMessage')"
                    :title="t('aiChat.copyMessage')"
                    @click="copyMessage(message)"
                  >
                    <Copy class="size-3.5" />
                  </button>
                  <button
                    v-if="message.id != null && !streaming"
                    type="button"
                    class="cursor-pointer rounded p-1 text-base-content/40 transition-colors hover:bg-base-content/10 hover:text-error"
                    :aria-label="t('aiChat.deleteMessage')"
                    :title="t('aiChat.deleteMessage')"
                    @click="removeMessage(message)"
                  >
                    <Trash2 class="size-3.5" />
                  </button>
                </div>
              </div>
              <div v-else class="group flex gap-3">
                <div class="mt-0.5 flex size-8 shrink-0 items-center justify-center rounded-full bg-primary/10 text-primary">
                  <Bot class="size-4" />
                </div>
                <div class="min-w-0 flex-1">
                  <div class="mb-1 flex flex-wrap items-center gap-2 text-xs text-base-content/50">
                    <span>{{ t('aiChat.assistant') }}</span>
                    <span v-if="message.modelCode" class="rounded bg-base-200 px-1.5 py-0.5">{{ message.modelCode }}</span>
                    <span v-if="message.latencyMs != null">{{ t('aiChat.latency', { seconds: formatSeconds(message.latencyMs) }) }}</span>
                    <span v-if="tokenUsageText(message)">{{ tokenUsageText(message) }}</span>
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
                  <div
                    v-if="!message.streaming && (message.content || message.status === 'error' || message.status === 'interrupted')"
                    class="mt-1 flex items-center gap-1 opacity-100 transition-opacity md:opacity-0 md:group-focus-within:opacity-100 md:group-hover:opacity-100"
                  >
                    <button
                      v-if="message.content"
                      type="button"
                      class="cursor-pointer rounded p-1 text-base-content/40 transition-colors hover:bg-base-content/10 hover:text-primary"
                      :aria-label="t('aiChat.copyMessage')"
                      :title="t('aiChat.copyMessage')"
                      @click="copyMessage(message)"
                    >
                      <Copy class="size-3.5" />
                    </button>
                    <button
                      v-if="canRetryMessage(message, index)"
                      type="button"
                      class="cursor-pointer rounded p-1 text-base-content/40 transition-colors hover:bg-base-content/10 hover:text-primary"
                      :aria-label="t('aiChat.retryMessage')"
                      :title="t('aiChat.retryMessage')"
                      @click="retryMessage(message, index)"
                    >
                      <RotateCcw class="size-3.5" />
                    </button>
                  </div>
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
        <div class="mx-auto max-w-3xl">
          <div
            role="separator"
            tabindex="0"
            aria-orientation="horizontal"
            :aria-label="t('aiChat.resizeInput')"
            :aria-valuemin="COMPOSER_MIN_HEIGHT"
            :aria-valuemax="composerCeiling"
            :aria-valuenow="composerHeightNow"
            class="group mb-1 flex h-3 w-full cursor-ns-resize touch-none select-none items-center justify-center outline-none"
            @pointerdown="onResizeStart"
            @pointermove="onResizeMove"
            @pointerup="onResizeEnd"
            @pointercancel="onResizeEnd"
            @dblclick="resetComposerHeight"
            @keydown="onResizeKeydown"
          >
            <span
              class="h-1 w-10 rounded-full bg-base-content/20 transition-colors group-hover:bg-base-content/40 group-focus-visible:bg-primary"
            />
          </div>
          <div class="rounded-2xl border border-base-300 bg-base-100 transition-colors focus-within:border-primary/60">
            <textarea
              ref="inputEl"
              v-model="input"
              rows="1"
              maxlength="8000"
              class="block min-h-[42px] w-full resize-none overflow-y-auto rounded-t-2xl bg-transparent px-3 pt-2.5 pb-1 text-sm leading-6 text-base-content outline-none placeholder:text-base-content/40"
              :placeholder="hasModels ? t('aiChat.inputPlaceholder') : t('aiChat.noModelsTitle')"
              :disabled="!hasModels"
              :aria-label="t('aiChat.inputPlaceholder')"
              @keydown="onComposerKeydown"
              @input="applyComposerHeight"
            />
            <div class="flex items-center justify-between gap-2 px-2 pb-2">
              <div class="w-40 min-w-0 sm:w-48">
                <NSelect
                  :value="selectedModelId"
                  size="small"
                  :options="modelGroups"
                  :render-label="renderModelLabel"
                  :placeholder="t('aiChat.modelPlaceholder')"
                  :loading="availabilityLoading"
                  :disabled="streaming || !hasModels"
                  :clearable="false"
                  :consistent-menu-width="false"
                  :aria-label="t('aiChat.modelPlaceholder')"
                  @update:value="onModelChange"
                />
              </div>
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
          </div>
        </div>
      </footer>
    </section>

    <NDrawer v-model:show="historyVisible" placement="left" :width="280">
      <NDrawerContent :title="t('aiChat.conversations')" :native-scrollbar="false">
        <div class="space-y-2">
          <NButton block type="primary" secondary :disabled="streaming" @click="newChat">
            <template #icon>
              <MessageSquarePlus class="size-4" />
            </template>
            {{ t('aiChat.newChat') }}
          </NButton>
          <div class="relative">
            <Search
              class="pointer-events-none absolute top-1/2 left-2.5 size-3.5 -translate-y-1/2 text-base-content/40"
              aria-hidden="true"
            />
            <input
              :value="historyKeyword"
              type="text"
              autocomplete="off"
              spellcheck="false"
              class="h-9 w-full rounded-lg border border-base-300 bg-base-200/50 pr-8 pl-8 text-sm text-base-content outline-none transition-colors placeholder:text-base-content/40 focus:border-primary/50 focus:bg-base-100"
              :placeholder="t('aiChat.searchPlaceholder')"
              :aria-label="t('aiChat.searchConversations')"
              @input="onHistoryInput"
              @keydown.enter.prevent="submitHistorySearch"
            />
            <NSpin
              v-if="conversationsLoading"
              :size="12"
              class="absolute top-1/2 right-2.5 -translate-y-1/2"
            />
            <button
              v-else-if="historyKeyword"
              type="button"
              class="absolute top-1/2 right-1.5 -translate-y-1/2 cursor-pointer rounded p-1 text-base-content/40 transition-colors hover:bg-base-content/10 hover:text-base-content"
              :aria-label="t('aiChat.clearSearch')"
              :title="t('aiChat.clearSearch')"
              @click="clearHistorySearch"
            >
              <X class="size-3.5" />
            </button>
          </div>
        </div>
        <div class="mt-3">
          <AsyncState
            :loading="conversationsLoading && conversations.length === 0"
            :error="conversations.length === 0 ? historyError : null"
            :empty="conversations.length === 0"
            skeleton="list"
            :skeleton-rows="6"
            @retry="retryHistory"
          >
            <template #empty>
              <span class="flex size-10 items-center justify-center rounded-full bg-base-content/5 text-base-content/40">
                <Inbox class="size-5" aria-hidden="true" />
              </span>
              <p class="text-sm font-medium text-base-content/70">
                {{ appliedKeyword ? t('aiChat.historyNoMatch') : t('aiChat.historyEmpty') }}
              </p>
              <NButton v-if="appliedKeyword" size="tiny" secondary @click="clearHistorySearch">
                {{ t('aiChat.clearSearch') }}
              </NButton>
            </template>
            <div class="space-y-1">
              <div
                v-for="conversation in conversations"
                :key="conversation.id"
                class="group flex cursor-pointer items-center gap-2 rounded-lg px-3 py-2 text-sm focus-visible:bg-base-200 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary/40"
                :class="
                  conversation.id === currentConversationId
                    ? 'bg-primary/10 text-primary'
                    : 'text-base-content/80 hover:bg-base-200'
                "
                :role="renamingId === conversation.id ? undefined : 'button'"
                :tabindex="renamingId === conversation.id ? undefined : 0"
                :aria-current="conversation.id === currentConversationId ? 'true' : undefined"
                @click="selectConversation(conversation.id)"
                @keydown="onConversationKeydown($event, conversation.id)"
              >
                <input
                  v-if="renamingId === conversation.id"
                  v-model="renameDraft"
                  data-rename-input
                  maxlength="50"
                  class="min-w-0 flex-1 rounded border border-primary/50 bg-base-100 px-2 py-0.5 text-sm text-base-content outline-none"
                  :aria-label="t('aiChat.renameConversation')"
                  @click.stop
                  @keydown.enter.prevent="commitRename(conversation)"
                  @keydown.esc.prevent="cancelRename()"
                  @blur="commitRename(conversation)"
                />
                <span v-else class="min-w-0 flex-1 truncate">{{ conversation.title || t('aiChat.untitled') }}</span>
                <button
                  v-if="renamingId !== conversation.id"
                  type="button"
                  class="cursor-pointer rounded p-1 text-base-content/40 hover:bg-base-content/10 hover:text-primary"
                  :aria-label="t('aiChat.renameConversation')"
                  :title="t('aiChat.renameConversation')"
                  @click.stop="startRename(conversation)"
                  @keydown.stop
                >
                  <Pencil class="size-3.5" />
                </button>
                <button
                  v-if="renamingId !== conversation.id"
                  type="button"
                  class="cursor-pointer rounded p-1 text-base-content/40 hover:bg-base-content/10 hover:text-error"
                  :aria-label="t('aiChat.deleteConversation')"
                  :title="t('aiChat.deleteConversation')"
                  @click.stop="removeConversation(conversation)"
                  @keydown.stop
                >
                  <Trash2 class="size-3.5" />
                </button>
              </div>
            </div>
          </AsyncState>
        </div>
      </NDrawerContent>
    </NDrawer>
  </div>
</template>
