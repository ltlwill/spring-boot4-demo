import { ref } from 'vue'
import { defineStore } from 'pinia'
import type { DictOption } from '@/api/dict'
import { MAX_DICT_CODES_PER_REQUEST, normalizeDictCodes } from '@/utils/dict'

/** 与后端进程内缓存保持一致，避免前端无限期沿用旧字典 */
const CACHE_TTL = 10 * 60 * 1000

export const useDictStore = defineStore('dict', () => {
  const cache = ref(new Map<string, DictOption[]>())
  const fetchedAt = new Map<string, number>()
  const pending = new Map<string, Promise<void>>()
  const versions = new Map<string, number>()
  let session = 0

  function versionOf(code: string): number {
    return versions.get(code) ?? 0
  }

  function isFresh(code: string): boolean {
    const time = fetchedAt.get(code)
    return cache.value.has(code) && time !== undefined && Date.now() - time < CACHE_TTL
  }

  async function requestBatch(codes: string[]): Promise<void> {
    const sessionSnapshot = session
    const snapshots = new Map(codes.map(code => [code, versionOf(code)]))
    const { loadDictOptionsApi } = await import('@/api/dict')
    if (sessionSnapshot !== session) return
    if (codes.some(code => versionOf(code) !== snapshots.get(code))) return
    const result = await loadDictOptionsApi(codes)
    if (sessionSnapshot !== session) return
    const now = Date.now()
    for (const code of codes) {
      if (versionOf(code) !== snapshots.get(code)) continue
      const options = result?.[code]
      if (!Array.isArray(options)) continue
      cache.value.set(code, options)
      fetchedAt.set(code, now)
    }
  }

  async function ensure(codes: string[]): Promise<void> {
    const missing = normalizeDictCodes(codes).filter(code => !isFresh(code))
    if (!missing.length) return
    const waits: Promise<void>[] = []
    const requested: string[] = []
    for (const code of missing) {
      const existing = pending.get(code)
      if (existing) waits.push(existing)
      else requested.push(code)
    }
    for (let index = 0; index < requested.length; index += MAX_DICT_CODES_PER_REQUEST) {
      const batch = requested.slice(index, index + MAX_DICT_CODES_PER_REQUEST)
      const promise = requestBatch(batch).finally(() => {
        for (const code of batch) {
          if (pending.get(code) === promise) pending.delete(code)
        }
      })
      for (const code of batch) pending.set(code, promise)
      waits.push(promise)
    }
    await Promise.all(waits)
  }

  function optionsOf(code: string): DictOption[] {
    return cache.value.get(code) ?? []
  }

  function reset(): void {
    session += 1
    cache.value.clear()
    fetchedAt.clear()
    pending.clear()
    versions.clear()
  }

  function invalidate(codes?: string[]): void {
    if (!codes) {
      reset()
      return
    }
    for (const code of normalizeDictCodes(codes)) {
      versions.set(code, versionOf(code) + 1)
      cache.value.delete(code)
      fetchedAt.delete(code)
      pending.delete(code)
    }
  }

  return { ensure, optionsOf, invalidate, reset }
})
