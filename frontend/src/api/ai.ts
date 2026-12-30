import { http } from '@/utils/request'
import type { PageQuery, PageResult } from './user'

export type AiEnabled = 0 | 1

export interface AiAvailableModel {
  id: number
  modelCode: string
  displayName: string
}

export interface AiAvailableProvider {
  id: number
  providerName: string
  logoUrl?: string | null
  models: AiAvailableModel[]
}

export interface AiProvider {
  id: number
  providerCode: string
  providerName: string
  logoUrl?: string | null
  baseUrl: string
  apiKeyMasked?: string | null
  hasApiKey: boolean
  enabled: AiEnabled
  sortOrder: number
  remark?: string | null
  modelCount: number
  createTime?: string
  updateTime?: string
}

export interface AiProviderDraft {
  providerCode: string
  providerName: string
  logoUrl?: string
  baseUrl: string
  apiKey?: string
  clearApiKey?: boolean
  enabled: AiEnabled
  sortOrder: number
  remark?: string
}

export type AiProviderUpdate = AiProviderDraft & { id: number }

export interface AiModel {
  id: number
  providerId: number
  modelCode: string
  displayName: string
  enabled: AiEnabled
  sortOrder: number
  createTime?: string
  updateTime?: string
}

export interface AiModelDraft {
  modelCode: string
  displayName: string
  enabled: AiEnabled
  sortOrder: number
}

export type AiModelUpdate = AiModelDraft & { id: number }

export interface AiProviderTestResult {
  ok: boolean
  latencyMs: number
  message: string
}

export interface AiConversation {
  id: number
  title: string
  modelId?: number | null
  lastMessageTime?: string | null
  createTime?: string
}

export interface AiChatMessage {
  id: number
  conversationId: number
  role: 'user' | 'assistant' | 'system'
  content: string
  modelCode?: string | null
  promptTokens?: number | null
  completionTokens?: number | null
  latencyMs?: number | null
  status: 'success' | 'error' | 'interrupted'
  createTime?: string
}

export interface AiProviderPageQuery extends PageQuery {
  providerName?: string
  providerCode?: string
  enabled?: AiEnabled
}

export const availableProvidersApi = (): Promise<AiAvailableProvider[]> =>
  http.get('/ai/providers/available')

export const pageAiProvidersApi = (params: AiProviderPageQuery): Promise<PageResult<AiProvider>> =>
  http.get('/ai/providers/page', { ...params })

export const createAiProviderApi = (data: AiProviderDraft): Promise<boolean> =>
  http.post('/ai/providers', data)

export const updateAiProviderApi = (data: AiProviderUpdate): Promise<boolean> =>
  http.put('/ai/providers', data)

export const deleteAiProviderApi = (id: number): Promise<boolean> =>
  http.delete(`/ai/providers/${id}`)

export const listAiModelsApi = (providerId: number): Promise<AiModel[]> =>
  http.get(`/ai/providers/${providerId}/models`)

export const createAiModelApi = (providerId: number, data: AiModelDraft): Promise<boolean> =>
  http.post(`/ai/providers/${providerId}/models`, data)

export const updateAiModelApi = (providerId: number, data: AiModelUpdate): Promise<boolean> =>
  http.put(`/ai/providers/${providerId}/models`, data)

export const deleteAiModelApi = (providerId: number, modelId: number): Promise<boolean> =>
  http.delete(`/ai/providers/${providerId}/models/${modelId}`)

export const testAiProviderApi = (id: number): Promise<AiProviderTestResult> =>
  http.post(`/ai/providers/${id}/test`)

export const listAiConversationsApi = (keyword?: string): Promise<AiConversation[]> =>
  http.get('/ai/conversations', keyword?.trim() ? { keyword: keyword.trim() } : undefined, { silentError: true })

export const listAiMessagesApi = (conversationId: number): Promise<AiChatMessage[]> =>
  http.get(`/ai/conversations/${conversationId}/messages`, undefined, { silentError: true })

export const renameAiConversationApi = (conversationId: number, title: string): Promise<boolean> =>
  http.put(`/ai/conversations/${conversationId}/title`, { title })

export const updateAiConversationModelApi = (conversationId: number, modelId: number): Promise<boolean> =>
  http.put(`/ai/conversations/${conversationId}/model`, { modelId })

export const deleteAiConversationApi = (conversationId: number): Promise<boolean> =>
  http.delete(`/ai/conversations/${conversationId}`)

export const deleteAiMessageApi = (messageId: number): Promise<boolean> =>
  http.delete(`/ai/messages/${messageId}`)
