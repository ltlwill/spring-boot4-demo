export interface ChatUsage {
  prompt: number
  completion: number
}

export interface UsageMessage {
  role: string
  promptTokens?: number | null
  completionTokens?: number | null
}

export interface RetryMessage {
  id?: number | null
  role: string
  status?: string | null
  streaming?: boolean
}

function isCount(value: unknown): value is number {
  return typeof value === 'number' && Number.isFinite(value) && value >= 0
}

export function resolveMessageUsage(message: UsageMessage): ChatUsage | null {
  if (!isCount(message.promptTokens) || !isCount(message.completionTokens)) return null
  return { prompt: message.promptTokens, completion: message.completionTokens }
}

export function summarizeConversationUsage(messages: readonly UsageMessage[]): ChatUsage | null {
  let prompt = 0
  let completion = 0
  let found = false
  for (const message of messages) {
    if (message.role !== 'assistant') continue
    const usage = resolveMessageUsage(message)
    if (!usage) continue
    found = true
    prompt += usage.prompt
    completion += usage.completion
  }
  return found ? { prompt, completion } : null
}

/**
 * 定位可重试的失败/中断回复对应的用户消息 ID。
 * 仅当该回复是最新的一条失败/中断回复、且其后没有更新的用户消息时允许重试，与后端校验保持一致。
 */
export function findRetryUserMessageId(
  messages: readonly RetryMessage[],
  index: number,
): number | null {
  const target = messages[index]
  if (!target || target.role !== 'assistant') return null
  if (target.streaming) return null
  if (target.status !== 'error' && target.status !== 'interrupted') return null
  for (let i = index + 1; i < messages.length; i++) {
    const next = messages[i]
    if (next.role === 'user' || next.role === 'assistant') return null
  }
  for (let i = index - 1; i >= 0; i--) {
    const previous = messages[i]
    if (previous.role !== 'user') continue
    return typeof previous.id === 'number' && previous.id > 0 ? previous.id : null
  }
  return null
}
