<script setup lang="ts">
import type { Component } from 'vue'
import { Code2, Database, ShieldCheck } from 'lucide-vue-next'
import { useUserStore } from '@/stores/user'

const userStore = useUserStore()

interface ModuleCard {
  icon: Component
  title: string
  desc: string
  iconClass: string
}

const modules: ModuleCard[] = [
  {
    icon: Database,
    title: '后端',
    desc: 'Spring Boot 4.1.1 / MyBatis-Plus 3.5.17 / 动态多数据源 / Redis',
    iconClass: 'text-primary bg-primary/10',
  },
  {
    icon: ShieldCheck,
    title: '认证鉴权',
    desc: 'Sa-Token 1.46.0，令牌通过请求头传递，支持注解与路由双重校验',
    iconClass: 'text-secondary bg-secondary/10',
  },
  {
    icon: Code2,
    title: '前端',
    desc: 'Vue 3 / Vite / TypeScript / Tailwind CSS + daisyUI / Pinia / Vue Router',
    iconClass: 'text-accent bg-accent/10',
  },
]
</script>

<template>
  <div class="space-y-4">
    <div class="card bg-base-100 shadow-sm">
      <div class="card-body">
        <h2 class="card-title">欢迎回来，{{ userStore.loginId }}</h2>
        <p class="text-base-content/70">
          这是 Spring Boot 4.1.1 + Vue 3 的前后端分离脚手架，已打通登录认证与权限控制。
        </p>
      </div>
    </div>

    <div class="grid grid-cols-1 gap-4 md:grid-cols-3">
      <div v-for="item in modules" :key="item.title" class="card bg-base-100 shadow-sm">
        <div class="card-body gap-3">
          <div :class="['flex size-10 items-center justify-center rounded-xl', item.iconClass]">
            <component :is="item.icon" class="size-5" />
          </div>
          <h3 class="font-semibold">{{ item.title }}</h3>
          <p class="text-sm leading-6 text-base-content/60">{{ item.desc }}</p>
        </div>
      </div>
    </div>

    <div class="card bg-base-100 shadow-sm">
      <div class="card-body gap-4">
        <h3 class="card-title text-base">当前账号权限</h3>
        <div class="overflow-x-auto">
          <table class="table table-sm">
            <tbody>
              <tr>
                <th class="w-28 font-normal text-base-content/60">登录 ID</th>
                <td>{{ userStore.loginId }}</td>
              </tr>
              <tr>
                <th class="font-normal text-base-content/60">角色</th>
                <td>
                  <span v-for="role in userStore.roles" :key="role" class="badge badge-neutral mr-2">
                    {{ role }}
                  </span>
                  <span v-if="userStore.roles.length === 0" class="text-base-content/40">无</span>
                </td>
              </tr>
              <tr>
                <th class="font-normal text-base-content/60">权限码</th>
                <td>
                  <span
                    v-for="perm in userStore.permissions"
                    :key="perm"
                    class="badge badge-success badge-outline mr-2"
                  >
                    {{ perm }}
                  </span>
                  <span v-if="userStore.permissions.length === 0" class="text-base-content/40">
                    无
                  </span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </div>
  </div>
</template>
