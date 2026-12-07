<script setup lang="ts">
import { computed } from 'vue'
import type { Component } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import type { RouteRecordRaw } from 'vue-router'
import { toast } from 'vue-sonner'
import {
  ChevronDown,
  Home,
  LogOut,
  Moon,
  PanelLeftClose,
  PanelLeftOpen,
  Sun,
  Users,
} from 'lucide-vue-next'
import { constantRoutes } from '@/router/routes'
import { useAppStore } from '@/stores/app'
import { useUserStore } from '@/stores/user'
import { confirm } from '@/composables/confirm'
import { t } from '@/i18n'
import LanguageSwitcher from '@/components/LanguageSwitcher.vue'

const route = useRoute()
const router = useRouter()
const appStore = useAppStore()
const userStore = useUserStore()

const iconMap: Record<string, Component> = {
  home: Home,
  users: Users,
}

interface MenuItem {
  path: string
  title: string
  icon?: Component
}

const menus = computed<MenuItem[]>(() => {
  const layout = constantRoutes.find((item) => item.path === '/') as
    | { children?: RouteRecordRaw[] }
    | undefined
  const children = layout?.children ?? []
  return children
    .filter((child) => child.meta?.hidden !== true)
    .map((child) => ({
      path: `/${child.path}`,
      title: child.meta?.titleKey ? t(child.meta.titleKey) : String(child.name ?? child.path),
      icon: child.meta?.icon ? iconMap[child.meta.icon] : undefined,
    }))
})

const currentTitle = computed(() => route.meta.titleKey ? t(route.meta.titleKey) : '')
const avatarText = computed(() => String(userStore.loginId ?? 'U').charAt(0).toUpperCase())

async function onLogout(): Promise<void> {
  const ok = await confirm(t('layout.logoutConfirm'), { title: t('layout.logout') })
  if (!ok) {
    return
  }
  await userStore.logout()
  toast.success(t('layout.loggedOut'))
  await router.replace('/login')
}
</script>

<template>
  <div class="flex h-screen bg-base-200">
    <aside
      class="flex shrink-0 flex-col overflow-hidden bg-neutral text-neutral-content transition-[width] duration-200"
      :class="appStore.sidebarCollapsed ? 'w-16' : 'w-56'"
    >
      <div
        class="flex h-14 shrink-0 items-center justify-center border-b border-white/10 text-base font-semibold whitespace-nowrap"
      >
        {{ appStore.sidebarCollapsed ? 'XXXX' : t('common.appTitle') }}
      </div>

      <ul class="menu w-full gap-1 p-2">
        <li v-for="menu in menus" :key="menu.path">
          <router-link
            :to="menu.path"
            :title="menu.title"
            :class="[
              'flex items-center gap-3',
              route.path === menu.path ? 'menu-active' : 'text-neutral-content/70',
              appStore.sidebarCollapsed ? 'justify-center' : '',
            ]"
          >
            <component :is="menu.icon" v-if="menu.icon" class="size-5 shrink-0" />
            <span v-if="!appStore.sidebarCollapsed">{{ menu.title }}</span>
          </router-link>
        </li>
      </ul>
    </aside>

    <div class="flex min-w-0 flex-1 flex-col">
      <header class="navbar h-14 min-h-0 shrink-0 border-b border-base-300 bg-base-100 px-4">
        <div class="flex min-w-0 flex-1 items-center gap-3">
          <button
            class="btn btn-square btn-ghost btn-sm"
            :aria-label="appStore.sidebarCollapsed ? t('layout.expandSidebar') : t('layout.collapseSidebar')"
            @click="appStore.toggleSidebar()"
          >
            <PanelLeftOpen v-if="appStore.sidebarCollapsed" class="size-5" />
            <PanelLeftClose v-else class="size-5" />
          </button>
          <div class="breadcrumbs text-sm">
            <ul>
              <li>
                <router-link to="/dashboard">{{ t('menu.dashboard') }}</router-link>
              </li>
              <li v-if="currentTitle && route.meta.titleKey !== 'menu.dashboard'">{{ currentTitle }}</li>
            </ul>
          </div>
        </div>

        <div class="flex flex-none items-center gap-2">
          <LanguageSwitcher />
          <button
            class="btn btn-square btn-ghost btn-sm"
            :aria-label="appStore.isDark ? t('layout.lightMode') : t('layout.darkMode')"
            @click="appStore.toggleTheme()"
          >
            <Sun v-if="appStore.isDark" class="size-5" />
            <Moon v-else class="size-5" />
          </button>
          <details class="dropdown dropdown-end">
            <summary
              class="flex cursor-pointer list-none items-center gap-2 rounded-btn px-2 py-1 hover:bg-base-200"
            >
              <div class="avatar avatar-placeholder">
                <div class="w-8 rounded-full bg-primary text-primary-content">
                  <span class="text-sm">{{ avatarText }}</span>
                </div>
              </div>
              <span class="text-sm">{{ userStore.loginId ?? t('layout.notLoggedIn') }}</span>
              <ChevronDown class="size-4" />
            </summary>
            <ul class="menu dropdown-content z-10 mt-2 w-40 rounded-box bg-base-100 p-2 shadow">
              <li>
                <button class="gap-2" @click="onLogout">
                  <LogOut class="size-4" />
                  {{ t('layout.logout') }}
                </button>
              </li>
            </ul>
          </details>
        </div>
      </header>

      <main class="flex-1 overflow-auto p-4">
        <router-view />
      </main>
    </div>
  </div>
</template>
