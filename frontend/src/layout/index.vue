<script setup lang="ts">
import { computed, h, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import type { Component } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { toast } from 'vue-sonner'
import {
  ChevronDown,
  ChevronsLeft,
  ChevronsRight,
  CircleX,
  ListX,
  LogOut,
  Maximize,
  Minimize,
  Moon,
  PanelLeftClose,
  PanelLeftOpen,
  RotateCw,
  Settings,
  Sun,
  User,
  X,
} from 'lucide-vue-next'
import { NDropdown, NDrawer, NDrawerContent } from 'naive-ui'
import type { DropdownOption } from 'naive-ui'
import screenfull from 'screenfull'
import { logoSrc } from '@/utils/logo'
import { menuIconMap } from '@/utils/menu-icons'
import { menuDisplayName } from '@/utils/menu-display'
import { menuTrail, hasMenuRoute } from '@/utils/menu-management'
import { cacheNameOfPath } from '@/utils/page-cache'
import { pagePaths } from '@/router/page-modules'
import type { SysMenu } from '@/api/menu'
import { useAppStore } from '@/stores/app'
import { useTabsStore } from '@/stores/tabs'
import type { PageTab } from '@/stores/tabs'
import { useUserStore } from '@/stores/user'
import { confirm } from '@/composables/confirm'
import { resolveTitle, t } from '@/i18n'
import LanguageSwitcher from '@/components/LanguageSwitcher.vue'
import SettingsDrawer from '@/components/SettingsDrawer.vue'
import SidebarMenu from '@/components/SidebarMenu.vue'
import UserProfileDialog from '@/components/UserProfileDialog.vue'
import type { SidebarNode } from '@/utils/sidebar-menu'
import type { SidebarVariant } from '@/theme/sidebar'

const route = useRoute()
const router = useRouter()
const appStore = useAppStore()
const userStore = useUserStore()

const iconMap: Record<string, Component> = menuIconMap

function menuTitle(menu: SysMenu): string {
  return menuDisplayName(menu)
}

function buildSidebarNodes(list: SysMenu[]): SidebarNode[] {
  return list
    .filter((menu) => menu.visible === 1 && menu.status === 1)
    .sort((a, b) => a.sortOrder - b.sortOrder)
    .map((menu): SidebarNode | null => {
      const icon = menu.icon ? iconMap[menu.icon] : undefined
      if (menu.menuType === 2) {
        if (!menu.routePath) {
          return null
        }
        return { id: menu.id, path: `/${menu.routePath}`, title: menuTitle(menu), icon }
      }
      if (menu.menuType === 4) {
        if (!menu.routePath) {
          return null
        }
        return { id: menu.id, path: `/ext/${menu.id}`, title: menuTitle(menu), icon }
      }
      const children = buildSidebarNodes(menu.children ?? [])
      if (menu.menuType !== 1 || children.length === 0) {
        return null
      }
      return { id: menu.id, title: menuTitle(menu), icon, children }
    })
    .filter((node): node is SidebarNode => node !== null)
}

const menus = computed(() => buildSidebarNodes(userStore.menus))

const currentTitle = computed(() => {
  return resolveTitle(route.meta.titleKey, route.meta.title, route.meta.titleEn)
})
interface Crumb {
  label: string
  path?: string
}

/** 面包屑按菜单树的祖先链生成；静态或未知路由回退为 首页 > 当前标题 */
const breadcrumbs = computed<Crumb[]>(() => {
  if (route.path === '/dashboard') return [{ label: t('menu.dashboard'), path: '/dashboard' }]
  const menuId = typeof route.name === 'string' ? /^menu-(\d+)$/.exec(route.name) : null
  const trail = menuId ? menuTrail(userStore.menus, Number(menuId[1])) : []
  if (trail.length) {
    return trail.map((menu, index) => ({
      label: menuTitle(menu),
      path: index < trail.length - 1 && menu.menuType === 2 && menu.routePath
        ? `/${menu.routePath}`
        : undefined,
    }))
  }
  return currentTitle.value
    ? [{ label: t('menu.dashboard'), path: '/dashboard' }, { label: currentTitle.value }]
    : []
})
const avatarLabel = computed(() => userStore.displayName || String(userStore.loginId ?? t('layout.notLoggedIn')))
const avatarText = computed(() => (userStore.displayName || String(userStore.loginId ?? 'U')).charAt(0).toUpperCase())

/** 暗色主题固定面板色；浅色主题下由用户选择深色、浅色或主色侧边栏 */
const panelSidebar = computed(() => appStore.isDark || appStore.sidebarStyle === 'light')
const sidebarIsLight = computed(() => !appStore.isDark && appStore.sidebarStyle === 'light')
const sidebarIsPrimary = computed(() => !appStore.isDark && appStore.sidebarStyle === 'primary')
const sidebarLogo = computed(() => logoSrc(!sidebarIsLight.value))
const sidebarVariant = computed<SidebarVariant>(() => {
  if (appStore.isDark) return 'panel'
  if (appStore.sidebarStyle === 'light') return 'light'
  if (appStore.sidebarStyle === 'primary') return 'primary'
  return 'neutral'
})
const sidebarClass = computed(() => {
  if (panelSidebar.value) return 'border-r border-base-300 bg-base-100 text-base-content'
  if (sidebarIsPrimary.value) return 'bg-primary text-primary-content'
  return 'bg-neutral text-neutral-content'
})
const sidebarDivider = computed(() => {
  if (panelSidebar.value) return 'border-base-300'
  if (sidebarIsPrimary.value) return 'border-primary-content/20'
  return 'border-white/10'
})

type HeaderTone = 'base' | 'neutral' | 'primary'
/** 顶栏：跟随主题、固定深色，或与侧边栏保持一致 */
const headerTone = computed<HeaderTone>(() => {
  if (appStore.headerStyle === 'dark') return 'neutral'
  if (appStore.headerStyle !== 'sidebar') return 'base'
  if (appStore.isDark || appStore.sidebarStyle === 'light') return 'base'
  return appStore.sidebarStyle === 'primary' ? 'primary' : 'neutral'
})
const headerClass = computed(() => ({
  base: 'border-base-300 bg-base-100 text-base-content',
  neutral: 'border-white/10 bg-neutral text-neutral-content',
  primary: 'border-primary-content/20 bg-primary text-primary-content',
}[headerTone.value]))
const headerActionClass = computed(() => ({
  base: '',
  neutral: 'text-neutral-content hover:bg-white/10',
  primary: 'text-primary-content hover:bg-white/10',
}[headerTone.value]))
const headerAvatarHover = computed(() => (headerTone.value === 'base' ? 'hover:bg-base-200' : 'hover:bg-white/10'))
const headerAvatarTone = computed(() => (headerTone.value === 'primary' ? 'bg-primary-content text-primary' : 'bg-primary text-primary-content'))
const languageTone = computed(() => (headerTone.value === 'base' ? 'default' : headerTone.value))

const avatarMenuOptions = computed<DropdownOption[]>(() => [
  { key: 'profile', label: t('profile.title'), icon: () => h(User, { size: 16 }) },
  { type: 'divider', key: 'divider' },
  { key: 'logout', label: t('layout.logout'), icon: () => h(LogOut, { size: 16 }) },
])

const settingsVisible = ref(false)
const profileVisible = ref(false)
const mobileSidebarOpen = ref(false)

const fullscreenEnabled = screenfull.isEnabled
const isFullscreen = ref(screenfull.isFullscreen)

interface KeyboardLockApi {
  lock?: (keys?: string[]) => Promise<void>
  unlock?: () => void
}

const OVERLAY_SELECTOR =
  '.n-modal, .n-drawer, .n-popover, .n-dropdown-menu, .n-base-select-menu, .n-date-panel'

function keyboardLockApi(): KeyboardLockApi | null {
  return (navigator as Navigator & { keyboard?: KeyboardLockApi }).keyboard ?? null
}

// Chromium 默认把 Esc 留给“退出全屏”，页面无法用 preventDefault 拦截；
// Keyboard Lock 让 Esc 改由页面接收，才能实现“有弹窗时先关弹窗”
function syncKeyboardLock(): void {
  const api = keyboardLockApi()
  if (!api) {
    return
  }
  if (isFullscreen.value) {
    void api.lock?.(['Escape'])?.catch(() => undefined)
  } else {
    api.unlock?.()
  }
}

function onFullscreenChange(): void {
  isFullscreen.value = screenfull.isFullscreen
  syncKeyboardLock()
}

function hasVisibleOverlay(): boolean {
  if (tabMenu.value) {
    return true
  }
  return Array.from(document.querySelectorAll(OVERLAY_SELECTOR)).some(
    (element) => element.getClientRects().length > 0,
  )
}

function onFullscreenKeydown(event: KeyboardEvent): void {
  if (event.key !== 'Escape' || !isFullscreen.value) {
    return
  }
  if (hasVisibleOverlay()) {
    return
  }
  void screenfull.exit()
}

function toggleFullscreen(): void {
  if (screenfull.isEnabled) {
    void screenfull.toggle()
  }
}

function onAvatarSelect(key: string): void {
  if (key === 'profile') {
    profileVisible.value = true
    return
  }
  if (key === 'logout') {
    void onLogout()
  }
}

const tabsStore = useTabsStore()
// 布局重新挂载（如会话过期后重新登录）时不保留上一会话的标签
tabsStore.reset()

const DASHBOARD_TAB = { path: '/dashboard', titleKey: 'menu.dashboard', fixed: true } as const

function currentPageTab(): PageTab | null {
  if (!route.matched.some((record) => record.path === '/')) {
    return null
  }
  if (!route.meta.titleKey && !route.meta.title) {
    return null
  }
  return {
    path: route.path,
    titleKey: route.meta.titleKey,
    title: route.meta.title,
    titleEn: route.meta.titleEn,
    fixed: route.path === DASHBOARD_TAB.path,
  }
}

function tabLabel(tab: PageTab): string {
  return resolveTitle(tab.titleKey, tab.title, tab.titleEn)
}

watch(
  () => [appStore.tabMode, route.path] as const,
  () => {
    mobileSidebarOpen.value = false
    if (appStore.tabMode !== 'multi') {
      tabsStore.reset()
      return
    }
    if (tabsStore.tabs.length === 0 && hasMenuRoute(userStore.menus, 'dashboard')) {
      tabsStore.open(DASHBOARD_TAB)
    }
    const tab = currentPageTab()
    if (tab) {
      tabsStore.open(tab)
    }
  },
  { immediate: true },
)

function closeTab(tab: PageTab): void {
  const index = tabsStore.tabs.findIndex((item) => item.path === tab.path)
  if (index === -1 || tab.fixed) {
    return
  }
  const closingActive = route.path === tab.path
  tabsStore.close(tab.path)
  if (closingActive) {
    const next = tabsStore.tabs[index - 1] ?? tabsStore.tabs[0]
    if (next) {
      void router.push(next.path)
    }
  }
}

// 页签右键菜单
interface TabMenuState {
  x: number
  y: number
  tab: PageTab
}

/**
 * 多标签模式下按路由缓存页面实例：切回已打开的标签时保留筛选、分页与已加载数据。
 * 缓存名单跟随页签列表，关闭页签即淘汰对应缓存；只有登记过的页面路由进入名单。
 */
const keepAliveEnabled = computed(() => appStore.tabMode === 'multi')
const keepAliveSuspended = ref<string[]>([])
const pageRefreshKeys = ref<Record<string, number>>({})

const keepAliveNames = computed<string[]>(() => {
  if (!keepAliveEnabled.value) {
    return []
  }
  return tabsStore.tabs
    .map((tab) => cacheNameOfPath(tab.path, pagePaths))
    .filter(
      (name): name is string => Boolean(name) && !keepAliveSuspended.value.includes(name as string),
    )
})

function pageRefreshKey(path: string): number {
  return pageRefreshKeys.value[path] ?? 0
}

const tabMenu = ref<TabMenuState | null>(null)
const MENU_WIDTH = 216
const MENU_HEIGHT = 244

function openTabMenu(event: MouseEvent, tab: PageTab): void {
  tabMenu.value = {
    x: Math.max(8, Math.min(event.clientX, window.innerWidth - MENU_WIDTH - 8)),
    y: Math.max(8, Math.min(event.clientY, window.innerHeight - MENU_HEIGHT - 8)),
    tab,
  }
}

function hideTabMenu(): void {
  tabMenu.value = null
}

onMounted(() => {
  document.addEventListener('click', hideTabMenu)
  document.addEventListener('keydown', onTabMenuKeydown)
  document.addEventListener('keydown', onFullscreenKeydown, true)
  window.addEventListener('scroll', hideTabMenu, true)
  window.addEventListener('resize', hideTabMenu)
  if (screenfull.isEnabled) {
    screenfull.on('change', onFullscreenChange)
    syncKeyboardLock()
  }
})

onBeforeUnmount(() => {
  document.removeEventListener('click', hideTabMenu)
  document.removeEventListener('keydown', onTabMenuKeydown)
  document.removeEventListener('keydown', onFullscreenKeydown, true)
  window.removeEventListener('scroll', hideTabMenu, true)
  window.removeEventListener('resize', hideTabMenu)
  if (screenfull.isEnabled) {
    screenfull.off('change', onFullscreenChange)
  }
  keyboardLockApi()?.unlock?.()
})

function onTabMenuKeydown(event: KeyboardEvent): void {
  if (event.key === 'Escape') {
    hideTabMenu()
  }
}

const tabMenuIndex = computed(() => {
  if (!tabMenu.value) {
    return -1
  }
  return tabsStore.tabs.findIndex((item) => item.path === tabMenu.value?.tab.path)
})
const canCloseMenuTab = computed(() => Boolean(tabMenu.value && !tabMenu.value.tab.fixed))
const canCloseMenuRight = computed(() =>
  tabsStore.tabs.slice(tabMenuIndex.value + 1).some((item) => !item.fixed),
)
const canCloseMenuLeft = computed(() =>
  tabMenuIndex.value > 0 && tabsStore.tabs.slice(0, tabMenuIndex.value).some((item) => !item.fixed),
)
const canCloseMenuOthers = computed(() =>
  tabsStore.tabs.some((item, index) => index !== tabMenuIndex.value && !item.fixed),
)
const canCloseMenuAll = computed(() => tabsStore.tabs.some((item) => !item.fixed))

/** 批量关闭后若当前页签已被移除，回到右键页签或末尾的可选页签 */
function ensureActiveTab(preferredPath?: string): void {
  if (tabsStore.tabs.some((item) => item.path === route.path)) {
    return
  }
  const preferred = preferredPath
    ? tabsStore.tabs.find((item) => item.path === preferredPath)
    : undefined
  const next = preferred ?? tabsStore.tabs[tabsStore.tabs.length - 1]
  if (next) {
    void router.push(next.path)
  }
}

async function refreshMenuTab(tab: PageTab): Promise<void> {
  hideTabMenu()
  if (route.path !== tab.path) {
    await router.push(tab.path)
  }
  const cacheName = cacheNameOfPath(tab.path, pagePaths)
  if (keepAliveEnabled.value && cacheName) {
    // 先从缓存名单摘除并等待裁剪，再换 key 重挂，避免旧实例残留在 keep-alive 缓存里
    keepAliveSuspended.value = [...keepAliveSuspended.value, cacheName]
    await nextTick()
  }
  pageRefreshKeys.value[tab.path] = pageRefreshKey(tab.path) + 1
  if (cacheName) {
    keepAliveSuspended.value = keepAliveSuspended.value.filter((item) => item !== cacheName)
  }
}

function closeMenuTab(tab: PageTab): void {
  hideTabMenu()
  closeTab(tab)
}

function closeMenuRight(tab: PageTab): void {
  hideTabMenu()
  tabsStore.closeRight(tab.path)
  ensureActiveTab(tab.path)
}

function closeMenuLeft(tab: PageTab): void {
  hideTabMenu()
  tabsStore.closeLeft(tab.path)
  ensureActiveTab(tab.path)
}

function closeMenuOthers(tab: PageTab): void {
  hideTabMenu()
  tabsStore.closeOthers(tab.path)
  ensureActiveTab(tab.path)
}

function closeMenuAll(): void {
  hideTabMenu()
  tabsStore.closeAll()
  ensureActiveTab()
}

async function onLogout(): Promise<void> {
  const ok = await confirm(t('layout.logoutConfirm'), { title: t('layout.logout') })
  if (!ok) {
    return
  }
  await userStore.logout()
  tabsStore.reset()
  toast.success(t('layout.loggedOut'))
  await router.replace('/login')
}
</script>

<template>
  <div class="flex h-screen bg-base-200">
    <aside
      class="app-sidebar hidden shrink-0 flex-col overflow-hidden transition-[width] duration-200 md:flex"
      :class="[
        appStore.sidebarCollapsed ? 'w-16' : 'w-56',
        sidebarClass,
      ]"
    >
      <div
        class="flex h-14 shrink-0 items-center border-b whitespace-nowrap"
        :class="[
          sidebarDivider,
          appStore.sidebarCollapsed ? 'justify-center' : 'gap-2.5 px-4',
        ]"
      >
        <img
          :src="sidebarLogo"
          :alt="t('common.appTitle')"
          class="size-8 shrink-0 rounded-lg object-cover"
        />
        <span v-if="!appStore.sidebarCollapsed" class="min-w-0 truncate text-base font-semibold">
          {{ t('common.appTitle') }}
        </span>
      </div>

      <div class="app-sidebar-scroll min-h-0 flex-1 overflow-y-auto">
        <SidebarMenu
          :nodes="menus"
          :variant="sidebarVariant"
          :accent="appStore.accentColor"
          :collapsed="appStore.sidebarCollapsed"
        />
      </div>
    </aside>

    <div class="flex min-w-0 flex-1 flex-col">
      <header class="navbar h-14 min-h-0 shrink-0 border-b px-2 md:px-4" :class="headerClass">
        <div class="flex min-w-0 flex-1 items-center gap-2 md:gap-3">
          <button
            type="button"
            class="btn btn-square btn-ghost btn-sm md:hidden"
            :class="headerActionClass"
            :aria-label="t('layout.expandSidebar')"
            @click="mobileSidebarOpen = true"
          >
            <PanelLeftOpen class="size-5" />
          </button>
          <button
            type="button"
            class="btn btn-square btn-ghost btn-sm hidden md:inline-flex"
            :class="headerActionClass"
            :aria-label="appStore.sidebarCollapsed ? t('layout.expandSidebar') : t('layout.collapseSidebar')"
            @click="appStore.toggleSidebar()"
          >
            <PanelLeftOpen v-if="appStore.sidebarCollapsed" class="size-5" />
            <PanelLeftClose v-else class="size-5" />
          </button>
          <div class="breadcrumbs hidden min-w-0 text-sm md:block">
            <ul>
              <li v-for="(crumb, index) in breadcrumbs" :key="`${crumb.label}-${index}`">
                <router-link v-if="crumb.path" :to="crumb.path">{{ crumb.label }}</router-link>
                <span v-else>{{ crumb.label }}</span>
              </li>
            </ul>
          </div>
        </div>

        <div class="flex flex-none items-center gap-1 md:gap-2">
          <LanguageSwitcher :tone="languageTone" />
          <button
            class="btn btn-square btn-ghost btn-sm"
            :class="headerActionClass"
            :aria-label="appStore.isDark ? t('layout.lightMode') : t('layout.darkMode')"
            @click="appStore.toggleTheme()"
          >
            <Sun v-if="appStore.isDark" class="size-5" />
            <Moon v-else class="size-5" />
          </button>
          <button
            v-if="fullscreenEnabled"
            class="btn btn-square btn-ghost btn-sm hidden md:inline-flex"
            :class="headerActionClass"
            :aria-label="isFullscreen ? t('layout.exitFullscreen') : t('layout.fullscreen')"
            @click="toggleFullscreen"
          >
            <Minimize v-if="isFullscreen" class="size-5" />
            <Maximize v-else class="size-5" />
          </button>
          <button
            class="btn btn-square btn-ghost btn-sm"
            :class="headerActionClass"
            :aria-label="t('settings.open')"
            @click="settingsVisible = true"
          >
            <Settings class="size-5" />
          </button>
          <NDropdown trigger="click" placement="bottom-end" :options="avatarMenuOptions" @select="onAvatarSelect">
            <button
              type="button"
              class="flex cursor-pointer items-center gap-2 rounded-btn px-2 py-1"
              :class="headerAvatarHover"
              :aria-label="avatarLabel"
            >
              <div class="avatar avatar-placeholder">
                <div class="w-8 rounded-full" :class="headerAvatarTone">
                  <span class="text-sm">{{ avatarText }}</span>
                </div>
              </div>
              <span class="hidden text-sm sm:inline">{{ avatarLabel }}</span>
              <ChevronDown class="hidden size-4 sm:block" />
            </button>
          </NDropdown>
        </div>
      </header>

      <div
        v-if="appStore.tabMode === 'multi'"
        role="tablist"
        class="flex h-11 shrink-0 items-center gap-1 overflow-x-auto border-b border-base-300 bg-base-100 px-2"
      >
        <button
          v-for="tab in tabsStore.tabs"
          :key="tab.path"
          type="button"
          role="tab"
          class="flex h-8 shrink-0 cursor-pointer items-center gap-2 rounded-lg px-3 text-sm transition-colors"
          :class="
            route.path === tab.path
              ? 'bg-base-200 font-medium text-base-content'
              : 'text-base-content/70 hover:bg-base-200/60 hover:text-base-content'
          "
          :aria-selected="route.path === tab.path"
          @click="router.push(tab.path)"
          @contextmenu.prevent="openTabMenu($event, tab)"
        >
          {{ tabLabel(tab) }}
          <span
            v-if="!tab.fixed"
            role="button"
            tabindex="0"
            class="cursor-pointer rounded p-0.5 text-base-content/50 hover:bg-base-content/10 hover:text-base-content"
            :aria-label="`${t('layout.closeTab')}: ${tabLabel(tab)}`"
            @click.stop="closeTab(tab)"
            @keydown.enter.stop="closeTab(tab)"
          >
            <X class="size-3.5" />
          </span>
        </button>
      </div>

      <main class="flex-1 overflow-auto p-4">
        <router-view v-slot="{ Component: PageComponent, route: tabRoute }">
          <keep-alive v-if="keepAliveEnabled" :include="keepAliveNames" :max="20">
            <component
              :is="PageComponent"
              :key="`${tabRoute.path}#${pageRefreshKey(tabRoute.path)}`"
            />
          </keep-alive>
          <component :is="PageComponent" v-else />
        </router-view>
      </main>
    </div>

    <SettingsDrawer v-model:show="settingsVisible" />
    <UserProfileDialog v-model:show="profileVisible" />

    <Teleport to="body">
      <div
        v-if="tabMenu"
        role="menu"
        class="fixed z-50 w-52 rounded-box border border-base-300 bg-base-100 p-1 shadow-lg"
        :style="{ left: `${tabMenu.x}px`, top: `${tabMenu.y}px` }"
      >
        <button
          type="button"
          role="menuitem"
          class="flex w-full cursor-pointer items-center gap-2 rounded-md px-2 py-1.5 text-left text-sm hover:bg-base-200"
          @click="refreshMenuTab(tabMenu.tab)"
        >
          <RotateCw class="size-3.5 shrink-0" />
          {{ t('layout.tabRefresh') }}
        </button>
        <button
          type="button"
          role="menuitem"
          class="flex w-full items-center gap-2 rounded-md px-2 py-1.5 text-left text-sm disabled:cursor-default disabled:opacity-40 disabled:hover:bg-transparent"
          :class="canCloseMenuTab ? 'cursor-pointer hover:bg-base-200' : ''"
          :disabled="!canCloseMenuTab"
          @click="closeMenuTab(tabMenu.tab)"
        >
          <X class="size-3.5 shrink-0" />
          {{ t('layout.tabClose') }}
        </button>
        <div class="my-1 border-t border-base-300" />
        <button
          type="button"
          role="menuitem"
          class="flex w-full items-center gap-2 rounded-md px-2 py-1.5 text-left text-sm disabled:cursor-default disabled:opacity-40 disabled:hover:bg-transparent"
          :class="canCloseMenuRight ? 'cursor-pointer hover:bg-base-200' : ''"
          :disabled="!canCloseMenuRight"
          @click="closeMenuRight(tabMenu.tab)"
        >
          <ChevronsRight class="size-3.5 shrink-0" />
          {{ t('layout.tabCloseRight') }}
        </button>
        <button
          type="button"
          role="menuitem"
          class="flex w-full items-center gap-2 rounded-md px-2 py-1.5 text-left text-sm disabled:cursor-default disabled:opacity-40 disabled:hover:bg-transparent"
          :class="canCloseMenuLeft ? 'cursor-pointer hover:bg-base-200' : ''"
          :disabled="!canCloseMenuLeft"
          @click="closeMenuLeft(tabMenu.tab)"
        >
          <ChevronsLeft class="size-3.5 shrink-0" />
          {{ t('layout.tabCloseLeft') }}
        </button>
        <button
          type="button"
          role="menuitem"
          class="flex w-full items-center gap-2 rounded-md px-2 py-1.5 text-left text-sm disabled:cursor-default disabled:opacity-40 disabled:hover:bg-transparent"
          :class="canCloseMenuOthers ? 'cursor-pointer hover:bg-base-200' : ''"
          :disabled="!canCloseMenuOthers"
          @click="closeMenuOthers(tabMenu.tab)"
        >
          <ListX class="size-3.5 shrink-0" />
          {{ t('layout.tabCloseOthers') }}
        </button>
        <button
          type="button"
          role="menuitem"
          class="flex w-full items-center gap-2 rounded-md px-2 py-1.5 text-left text-sm disabled:cursor-default disabled:opacity-40 disabled:hover:bg-transparent"
          :class="canCloseMenuAll ? 'cursor-pointer hover:bg-base-200' : ''"
          :disabled="!canCloseMenuAll"
          @click="closeMenuAll"
        >
          <CircleX class="size-3.5 shrink-0" />
          {{ t('layout.tabCloseAll') }}
        </button>
      </div>
    </Teleport>

    <NDrawer
      v-model:show="mobileSidebarOpen"
      placement="left"
      :width="224"
    >
      <NDrawerContent :native-scrollbar="false" body-content-style="padding: 0; height: 100%;">
        <div class="flex h-full flex-col" :class="sidebarClass">
          <div
            class="flex h-14 shrink-0 items-center gap-2.5 border-b px-4 whitespace-nowrap"
            :class="sidebarDivider"
          >
            <img
              :src="sidebarLogo"
              :alt="t('common.appTitle')"
              class="size-8 shrink-0 rounded-lg object-cover"
            />
            <span class="min-w-0 truncate text-base font-semibold">
              {{ t('common.appTitle') }}
            </span>
          </div>
          <div class="app-sidebar-scroll min-h-0 flex-1 overflow-y-auto">
            <SidebarMenu
              :nodes="menus"
              :variant="sidebarVariant"
              :accent="appStore.accentColor"
            />
          </div>
        </div>
      </NDrawerContent>
    </NDrawer>
  </div>
</template>
