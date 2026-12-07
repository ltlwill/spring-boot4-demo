<script setup lang="ts">
import { NConfigProvider, dateZhCN, zhCN } from 'naive-ui'
import { Toaster } from 'vue-sonner'
import ConfirmDialog from '@/components/ConfirmDialog.vue'
import { naiveThemeOverrides } from '@/theme/naive'
</script>

<template>
  <NConfigProvider
    :theme-overrides="naiveThemeOverrides"
    :locale="zhCN"
    :date-locale="dateZhCN"
  >
    <router-view />
    <Toaster position="top-center" rich-colors :duration="2500" />
    <ConfirmDialog />
  </NConfigProvider>
</template>
