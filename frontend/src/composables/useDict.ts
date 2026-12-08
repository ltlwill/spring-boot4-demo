import { computed, ref, toValue, watch } from 'vue'
import type { MaybeRefOrGetter } from 'vue'
import { useDictStore } from '@/stores/dict'
import { i18n } from '@/i18n'
import { resolveDictLabel, resolveTagType } from '@/utils/dict'
import type { DictTagType } from '@/api/dict'

export interface DictDisplayOption {
  label: string
  value: string
  tagType: DictTagType
}

export function useDict(code: MaybeRefOrGetter<string>) {
  const store = useDictStore()
  const loading = ref(false)
  const activeCode = computed(() => toValue(code))

  const options = computed<DictDisplayOption[]>(() => {
    const locale = i18n.global.locale.value
    return store.optionsOf(activeCode.value).map(option => ({
      label: resolveDictLabel(option, locale),
      value: option.value,
      tagType: resolveTagType(option.tagType),
    }))
  })

  async function load(): Promise<void> {
    const current = activeCode.value
    if (!current) return
    loading.value = true
    try {
      await store.ensure([current])
    } catch {
      // 请求拦截器已提示错误，这里保留空选项并允许下次重试
    } finally {
      loading.value = false
    }
  }

  function labelOf(value: string | number | null | undefined): string {
    if (value === null || value === undefined) return ''
    return options.value.find(option => option.value === String(value))?.label ?? String(value)
  }

  function tagTypeOf(value: string | number | null | undefined): DictTagType {
    if (value === null || value === undefined) return 'default'
    return options.value.find(option => option.value === String(value))?.tagType ?? 'default'
  }

  async function refresh(): Promise<void> {
    const current = activeCode.value
    if (!current) return
    store.invalidate([current])
    await load()
  }

  watch(activeCode, () => { void load() }, { immediate: true })

  return { options, loading, labelOf, tagTypeOf, refresh }
}
