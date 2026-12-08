import { ref } from 'vue'
import { defineStore } from 'pinia'
import type { MessageKey } from '@/i18n'

export interface PageTab {
  path: string
  titleKey?: MessageKey
  /** 无国际化键的菜单标题 */
  title?: string
  /** 无国际化键的菜单英文标题 */
  titleEn?: string
  fixed: boolean
}

export const useTabsStore = defineStore('tabs', () => {
  const tabs = ref<PageTab[]>([])

  function open(tab: Omit<PageTab, 'fixed'> & { fixed?: boolean }): void {
    const index = tabs.value.findIndex((item) => item.path === tab.path)
    if (index === -1) {
      tabs.value.push({ ...tab, fixed: tab.fixed ?? false })
      return
    }
    tabs.value[index].titleKey = tab.titleKey
    tabs.value[index].title = tab.title
    tabs.value[index].titleEn = tab.titleEn
  }

  function close(path: string): void {
    tabs.value = tabs.value.filter((item) => item.path !== path || item.fixed)
  }

  function closeRight(path: string): void {
    const index = tabs.value.findIndex((item) => item.path === path)
    if (index === -1) {
      return
    }
    tabs.value = tabs.value.filter((item, i) => i <= index || item.fixed)
  }

  function closeLeft(path: string): void {
    const index = tabs.value.findIndex((item) => item.path === path)
    if (index === -1) {
      return
    }
    tabs.value = tabs.value.filter((item, i) => i >= index || item.fixed)
  }

  function closeOthers(path: string): void {
    if (!tabs.value.some((item) => item.path === path)) {
      return
    }
    tabs.value = tabs.value.filter((item) => item.path === path || item.fixed)
  }

  function closeAll(): void {
    tabs.value = tabs.value.filter((item) => item.fixed)
  }

  function reset(): void {
    tabs.value = []
  }

  return { tabs, open, close, closeRight, closeLeft, closeOthers, closeAll, reset }
})
