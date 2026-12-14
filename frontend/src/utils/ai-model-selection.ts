export interface ConversationModelSelection {
  modelId: number | null
  available: boolean
  stale: boolean
}

export function parseStoredModelId(raw: string | null): number | null {
  if (raw === null) return null
  const stored = Number(raw)
  return Number.isFinite(stored) && stored > 0 ? stored : null
}

export function pickDefaultModelId(ids: number[], lastSelectedId: number | null): number | null {
  if (!ids.length) return null
  if (lastSelectedId !== null && ids.includes(lastSelectedId)) return lastSelectedId
  return ids[0]
}

export function resolveConversationModelId(
  conversationModelId: number | null | undefined,
  availableIds: number[],
  lastSelectedId: number | null,
): ConversationModelSelection {
  const recorded = conversationModelId ?? null
  if (recorded !== null && availableIds.includes(recorded)) {
    return { modelId: recorded, available: true, stale: false }
  }
  return {
    modelId: pickDefaultModelId(availableIds, lastSelectedId),
    available: false,
    stale: recorded !== null,
  }
}
