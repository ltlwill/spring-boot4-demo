<script setup lang="ts">
import { useRouter } from 'vue-router'
import { FileQuestion } from 'lucide-vue-next'

const router = useRouter()

function goHome(): void {
  void router.replace('/dashboard')
}
</script>

<template>
  <div class="flex min-h-screen flex-col items-center justify-center gap-4 bg-base-200 px-6 text-center">
    <div class="flex size-16 items-center justify-center rounded-2xl bg-info/15 text-info">
      <FileQuestion class="size-8" />
    </div>
    <p class="text-6xl font-black text-base-content">404</p>
    <p class="text-base-content/60">抱歉，你访问的页面不存在</p>
    <button class="btn btn-primary" @click="goHome">返回首页</button>
  </div>
</template>
