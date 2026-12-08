<script setup lang="ts">
import { watchEffect } from 'vue'
import { useRoute } from 'vue-router'
import { NConfigProvider, darkTheme, dateZhCN, zhCN, dateEnUS, enUS } from 'naive-ui'
import { i18n, pageTitle } from '@/i18n'
import { Toaster } from 'vue-sonner'
import ConfirmDialog from '@/components/ConfirmDialog.vue'
import { naiveDarkThemeOverrides, naiveThemeOverrides } from '@/theme/naive'
import { useAppStore } from '@/stores/app'

const appStore = useAppStore()
const route = useRoute()
const locale = i18n.global.locale

watchEffect(() => {
  document.documentElement.lang = locale.value
  document.title = pageTitle(route.meta.titleKey, route.meta.title, route.meta.titleEn)
})
</script>

<template>
  <NConfigProvider
    :theme="appStore.isDark ? darkTheme : null"
    :theme-overrides="appStore.isDark ? naiveDarkThemeOverrides : naiveThemeOverrides"
    :locale="locale === 'en-US' ? enUS : zhCN"
    :date-locale="locale === 'en-US' ? dateEnUS : dateZhCN"
  >
    <router-view />
    <Toaster
      :theme="appStore.isDark ? 'dark' : 'light'"
      position="top-center"
      rich-colors
      :duration="2500"
    />
    <ConfirmDialog />
  </NConfigProvider>
</template>
