<script setup lang="ts">
import { computed, type Component } from 'vue'
import { Code2, Database, ShieldCheck } from 'lucide-vue-next'
import { useUserStore } from '@/stores/user'
import { t } from '@/i18n'

const userStore = useUserStore()

interface ModuleCard {
  icon: Component
  title: string
  desc: string
  iconClass: string
}

const modules = computed<ModuleCard[]>(() => [
  {
    icon: Database,
    title: t('dashboard.backend'),
    desc: t('dashboard.backendDescription'),
    iconClass: 'text-primary bg-primary/10',
  },
  {
    icon: ShieldCheck,
    title: t('dashboard.auth'),
    desc: t('dashboard.authDescription'),
    iconClass: 'text-secondary bg-secondary/10',
  },
  {
    icon: Code2,
    title: t('dashboard.frontend'),
    desc: t('dashboard.frontendDescription'),
    iconClass: 'text-accent bg-accent/10',
  },
])
</script>

<template>
  <div class="space-y-4">
    <div class="card bg-base-100 shadow-sm">
      <div class="card-body">
        <h2 class="card-title">
          {{ t('dashboard.welcome', { name: userStore.displayName || String(userStore.loginId ?? '') }) }}
        </h2>
        <p class="text-base-content/70">
          {{ t('dashboard.description') }}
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
        <h3 class="card-title text-base">{{ t('dashboard.permissions') }}</h3>
        <div class="overflow-x-auto">
          <table class="table table-sm">
            <tbody>
              <tr>
                <th class="w-28 font-normal text-base-content/60">{{ t('dashboard.loginId') }}</th>
                <td>{{ userStore.loginId }}</td>
              </tr>
              <tr>
                <th class="font-normal text-base-content/60">{{ t('dashboard.roles') }}</th>
                <td>
                  <span v-for="role in userStore.roles" :key="role" class="badge badge-neutral mr-2">
                    {{ role }}
                  </span>
                  <span v-if="userStore.roles.length === 0" class="text-base-content/40">
                    {{ t('common.none') }}
                  </span>
                </td>
              </tr>
              <tr>
                <th class="font-normal text-base-content/60">{{ t('dashboard.permissionCodes') }}</th>
                <td>
                  <span
                    v-for="perm in userStore.permissions"
                    :key="perm"
                    class="badge badge-success badge-outline mr-2"
                  >
                    {{ perm }}
                  </span>
                  <span v-if="userStore.permissions.length === 0" class="text-base-content/40">
                    {{ t('common.none') }}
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
