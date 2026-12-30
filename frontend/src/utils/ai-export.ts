import { resolveMessageUsage } from './ai-chat.ts'
import { formatSeconds } from './latency.ts'

export type AiExportFormat = 'markdown' | 'json'

export interface AiExportMessage {
  id?: number | null
  role: string
  content: string
  status?: string | null
  modelCode?: string | null
  promptTokens?: number | null
  completionTokens?: number | null
  latencyMs?: number | null
}

export interface ConversationExportLabels {
  user: string
  assistant: string
  system: string
  untitled: string
  exportedAt: string
  model: string
  messages: string
  empty: string
  failed: string
  interrupted: string
  latency: string
  inputTokens: string
  outputTokens: string
}

export interface BuildConversationExportInput {
  title?: string | null
  messages: readonly AiExportMessage[]
  exportedAt: string
  timestamp: string
  format: AiExportFormat
  labels?: Partial<ConversationExportLabels>
}

export interface ConversationExportResult {
  filename: string
  content: string
  mime: string
}

const DEFAULT_LABELS: ConversationExportLabels = {
  user: 'User',
  assistant: 'Assistant',
  system: 'System',
  untitled: 'Untitled conversation',
  exportedAt: 'Exported at',
  model: 'Model',
  messages: 'Messages',
  empty: '(empty)',
  failed: 'Failed',
  interrupted: 'Stopped',
  latency: 'Latency',
  inputTokens: 'Input',
  outputTokens: 'Output',
}

export function sanitizeFileName(value: string): string {
  const cleaned = value
    .replace(/[\\/:*?"<>|]/g, '-')
    .replace(/[\u0000-\u001f\u007f]/g, ' ')
    .replace(/\s+/g, ' ')
    .replace(/-+/g, '-')
    .replace(/^[\s.-]+|[\s.-]+$/g, '')
  return cleaned.slice(0, 80) || 'conversation'
}

function validLatency(value: unknown): value is number {
  return typeof value === 'number' && Number.isFinite(value) && value >= 0
}

function validCount(value: unknown): value is number {
  return typeof value === 'number' && Number.isFinite(value) && value >= 0
}

function roleLabel(role: string, labels: ConversationExportLabels): string {
  if (role === 'user') return labels.user
  if (role === 'system') return labels.system
  return labels.assistant
}

function metaParts(message: AiExportMessage, labels: ConversationExportLabels): string[] {
  const parts: string[] = []
  if (message.modelCode) parts.push(`${labels.model}: ${message.modelCode}`)
  if (validLatency(message.latencyMs)) {
    parts.push(`${labels.latency}: ${formatSeconds(message.latencyMs)}s`)
  }
  const usage = resolveMessageUsage(message)
  if (usage) {
    parts.push(`${labels.inputTokens} ${usage.prompt} / ${labels.outputTokens} ${usage.completion} tokens`)
  }
  if (message.status === 'error') parts.push(labels.failed)
  else if (message.status === 'interrupted') parts.push(labels.interrupted)
  return parts
}

export function buildConversationExport(input: BuildConversationExportInput): ConversationExportResult {
  const labels: ConversationExportLabels = { ...DEFAULT_LABELS, ...input.labels }
  const title = input.title?.trim() || labels.untitled
  const stamp = input.timestamp.trim()
  const suffix = stamp ? `-${sanitizeFileName(stamp)}` : ''
  const baseName = sanitizeFileName(title)

  if (input.format === 'json') {
    const payload = {
      title: input.title?.trim() || '',
      exportedAt: input.exportedAt,
      messageCount: input.messages.length,
      messages: input.messages.map((message) => ({
        id: message.id ?? null,
        role: message.role,
        content: message.content,
        status: message.status ?? null,
        modelCode: message.modelCode ?? null,
        latencyMs: validLatency(message.latencyMs) ? message.latencyMs : null,
        promptTokens: validCount(message.promptTokens) ? message.promptTokens : null,
        completionTokens: validCount(message.completionTokens) ? message.completionTokens : null,
      })),
    }
    return {
      filename: `${baseName}${suffix}.json`,
      content: JSON.stringify(payload, null, 2),
      mime: 'application/json;charset=utf-8',
    }
  }

  const header = [
    `# ${title}`,
    `> ${labels.exportedAt}: ${input.exportedAt}\n> ${labels.messages}: ${input.messages.length}`,
  ].join('\n\n')

  const messageBlocks = input.messages.map((message) => {
    const chunks = [`## ${roleLabel(message.role, labels)}`]
    const meta = metaParts(message, labels)
    if (meta.length) chunks.push(meta.join(' · '))
    chunks.push(message.content || `_${labels.empty}_`)
    return chunks.join('\n\n')
  })

  const content = `${[header, ...messageBlocks].join('\n\n')}\n`
  return {
    filename: `${baseName}${suffix}.md`,
    content,
    mime: 'text/markdown;charset=utf-8',
  }
}
