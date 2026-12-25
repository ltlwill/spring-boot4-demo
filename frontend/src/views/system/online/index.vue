<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue'
import { toast } from 'vue-sonner'
import dayjs from 'dayjs'
import { LogOut, RefreshCw, RotateCcw, Search, UserX } from 'lucide-vue-next'
import {
  NButton,
  NCard,
  NDataTable,
  NInput,
  NPopconfirm,
  NTag,
  NTooltip,
} from 'naive-ui'
import type { DataTableColumns, PaginationProps } from 'naive-ui'
import {
  kickoutSessionApi,
  kickoutUserSessionsApi,
  pageOnlineSessionsApi,
} from '@/api/online'
import type { OnlineSession } from '@/api/online'
import { usePageAccess } from '@/composables/usePageAccess'
import { useMenuIcon } from '@/composables/useMenuIcon'
import { t } from '@/i18n'
import { AUDIT_TIME_FORMAT } from '@/utils/audit-log'

type OnlineFilterQuery = { username?: string; ip?: string }

const { store, ensureAccess, ensureMutationAccess } = usePageAccess('online:list')
const pageIcon = useMenuIcon()
const loading = ref(false)
const kickingKey = ref<string | null>(null)
const tableData = ref<OnlineSession[]>([])
const total = ref(0)
const pageQuery = reactive({ current: 1, size: 10 })
const filters = reactive({ username: '', ip: '' })
const appliedQuery = ref<OnlineFilterQuery>({})
const hasFilters = computed(() => Object.keys(appliedQuery.value).length > 0)
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageQuery.size)))
const pagination = computed<PaginationProps>(() => ({
  page: pageQuery.current,
  pageSize: pageQuery.size,
  itemCount: total.value,
  showSizePicker: true,
  pageSizes: [10, 20, 50, 100],
  prefix: () => t('user.total', { total: total.value }),
}))

function displayText(value?: string | number | null): string {
  if (value === null || value === undefined) return '—'
  const text = String(value).trim()
  return text ? text : '—'
}

function formatTime(value?: string | null): string {
  return value ? dayjs(value).format(AUDIT_TIME_FORMAT) : '—'
}

function loginTypeText(value?: number | null): string {
  if (value === 1) return t('onlinePage.loginTypePassword')
  if (value === 2) return t('onlinePage.loginTypeWecom')
  if (value === 3) return t('onlinePage.loginTypeSession')
  return '—'
}

function isSelfUser(row: OnlineSession): boolean {
  if (row.userId === null || row.userId === undefined) return false
  if (store.loginId === null || store.loginId === undefined || store.loginId === '') return false
  return String(store.loginId) === String(row.userId)
}

function buildFilterQuery(): OnlineFilterQuery {
  const query: OnlineFilterQuery = {}
  const username = filters.username.trim()
  const ip = filters.ip.trim()
  if (username) query.username = username
  if (ip) query.ip = ip
  return query
}

const columns = computed<DataTableColumns<OnlineSession>>(() => {
  const busy = loading.value || kickingKey.value !== null
  const list: DataTableColumns<OnlineSession> = [
    {
      title: t('onlinePage.sessionId'),
      key: 'sessionId',
      width: 150,
      fixed: 'left',
      render: (row) => {
        const full = displayText(row.sessionId)
        if (full === '—') return h('span', { class: 'text-xs' }, full)
        const short = full.length > 12 ? `${full.slice(0, 12)}…` : full
        return h(NTooltip, {}, {
          trigger: () => h('span', { class: 'cursor-default font-mono text-xs' }, short),
          default: () => h('div', { class: 'max-w-[360px] break-all font-mono text-xs' }, full),
        })
      },
    },
    {
      title: t('onlinePage.username'),
      key: 'username',
      width: 140,
      render: (row) => h('div', { class: 'flex min-w-0 flex-col gap-0.5' }, [
        h('span', { class: 'break-all font-medium' }, displayText(row.username)),
        row.userId !== null && row.userId !== undefined
          ? h('span', { class: 'text-xs opacity-50' }, `ID: ${row.userId}`)
          : null,
      ]),
    },
    {
      title: t('onlinePage.nickname'),
      key: 'nickname',
      width: 120,
      render: (row) => h('span', { class: 'break-words' }, displayText(row.nickname)),
    },
    {
      title: t('onlinePage.loginIp'),
      key: 'loginIp',
      width: 136,
      render: (row) => h('span', { class: 'break-all text-xs' }, displayText(row.loginIp)),
    },
    {
      title: t('onlinePage.userAgent'),
      key: 'userAgent',
      width: 220,
      render: (row) => {
        const ua = displayText(row.userAgent)
        if (ua === '—') return h('span', { class: 'text-xs' }, ua)
        return h(NTooltip, {}, {
          trigger: () => h('span', { class: 'block max-w-[200px] cursor-default truncate text-xs' }, ua),
          default: () => h('div', { class: 'max-w-[360px] whitespace-normal break-all text-xs' }, String(row.userAgent)),
        })
      },
    },
    {
      title: t('onlinePage.loginTime'),
      key: 'loginTime',
      width: 165,
      render: (row) => formatTime(row.loginTime),
    },
    {
      title: t('onlinePage.expireTime'),
      key: 'expireTime',
      width: 165,
      render: (row) => formatTime(row.expireTime),
    },
    {
      title: t('onlinePage.loginType'),
      key: 'authType',
      width: 120,
      render: (row) => loginTypeText(row.authType),
    },
    {
      title: t('onlinePage.currentLabel'),
      key: 'current',
      width: 110,
      render: (row) => (row.current
        ? h(NTag, { size: 'small', type: 'success', bordered: false }, { default: () => t('onlinePage.currentYes') })
        : h('span', { class: 'opacity-60' }, t('onlinePage.currentNo'))),
    },
  ]

  if (store.hasPermission('online:kickout')) {
    list.push({
      title: t('onlinePage.actions'),
      key: 'actions',
      width: 240,
      fixed: 'right',
      render: (row) => {
        const sessionKey = `session:${row.sessionId}`
        const userKey = `user:${row.userId}`
        const sessionKicking = kickingKey.value === sessionKey
        const userKicking = kickingKey.value === userKey
        const sessionButton = h(
          NButton,
          {
            size: 'tiny',
            type: 'primary',
            disabled: busy || row.current,
          },
          {
            icon: () => h(sessionKicking ? RefreshCw : LogOut, {
              size: 14,
              class: sessionKicking ? 'animate-spin' : '',
            }),
            default: () => t('onlinePage.kickout'),
          },
        )
        const sessionAction = row.current
          ? h(NTooltip, {}, {
              trigger: () => h('span', { class: 'inline-flex' }, [sessionButton]),
              default: () => t('onlinePage.kickoutCurrentTip'),
            })
          : h(NPopconfirm, { onPositiveClick: () => { void kickoutSession(row) } }, {
              trigger: () => sessionButton,
              default: () => t('onlinePage.kickoutConfirm'),
            })

        const hasUserId = row.userId !== null && row.userId !== undefined
        const self = isSelfUser(row)
        const userButton = h(
          NButton,
          {
            size: 'tiny',
            type: 'primary',
            disabled: busy || !hasUserId || self,
          },
          {
            icon: () => h(userKicking ? RefreshCw : UserX, {
              size: 14,
              class: userKicking ? 'animate-spin' : '',
            }),
            default: () => t('onlinePage.kickoutUser'),
          },
        )
        const userAction = !hasUserId
          ? userButton
          : self
            ? h(NTooltip, {}, {
                trigger: () => h('span', { class: 'inline-flex' }, [userButton]),
                default: () => t('onlinePage.kickoutSelfTip'),
              })
            : h(NPopconfirm, {
                onPositiveClick: () => { void kickoutUser(row.userId as number) },
              }, {
                trigger: () => userButton,
                default: () => t('onlinePage.kickoutUserConfirm', { username: displayText(row.username) }),
              })

        return h('div', { class: 'flex items-center gap-1 whitespace-nowrap' }, [sessionAction, userAction])
      },
    })
  }

  return list
})

const tableScrollX = computed(() =>
  columns.value.reduce((sum, column) => {
    if (typeof column.width === 'number') return sum + column.width
    if (typeof column.minWidth === 'number') return sum + column.minWidth
    return sum
  }, 0),
)

async function loadData(force = true): Promise<void> {
  if (loading.value) return
  loading.value = true
  try {
    if (!await ensureAccess('online:list', force)) return
    const res = await pageOnlineSessionsApi({
      ...pageQuery,
      ...appliedQuery.value,
    })
    tableData.value = res.records ?? []
    total.value = res.total ?? 0
    if (pageQuery.current > totalPages.value) {
      pageQuery.current = totalPages.value
      loading.value = false
      await loadData(false)
    }
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    loading.value = false
  }
}

function search(): void {
  if (loading.value) return
  pageQuery.current = 1
  appliedQuery.value = buildFilterQuery()
  void loadData()
}

function resetFilters(): void {
  Object.assign(filters, { username: '', ip: '' })
  search()
}

function onPageChange(page: number): void {
  if (loading.value) return
  pageQuery.current = page
  void loadData()
}

function onPageSizeChange(size: number): void {
  if (loading.value) return
  pageQuery.size = size
  pageQuery.current = 1
  void loadData()
}

async function kickoutSession(row: OnlineSession): Promise<void> {
  if (kickingKey.value !== null || loading.value) return
  kickingKey.value = `session:${row.sessionId}`
  try {
    if (!await ensureMutationAccess('online:kickout')) return
    await kickoutSessionApi(row.sessionId)
    toast.success(t('onlinePage.kickoutSuccess'))
    if (await ensureAccess()) await loadData(false)
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    kickingKey.value = null
  }
}

async function kickoutUser(userId: number): Promise<void> {
  if (kickingKey.value !== null || loading.value) return
  kickingKey.value = `user:${userId}`
  try {
    if (!await ensureMutationAccess('online:kickout')) return
    const count = await kickoutUserSessionsApi(userId)
    toast.success(t('onlinePage.kickoutUserSuccess', { count }))
    if (await ensureAccess()) await loadData(false)
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    kickingKey.value = null
  }
}

onMounted(() => {
  void loadData(false)
})
</script>

<template>
  <NCard size="small">
    <div class="flex flex-col gap-4">
      <div class="flex flex-wrap items-start justify-between gap-3">
        <div class="flex min-w-0 flex-col gap-1">
          <h2 class="flex items-center gap-2 text-base font-semibold">
            <component :is="pageIcon" v-if="pageIcon" :size="18" />
            {{ t('onlinePage.title') }}
          </h2>
          <p class="text-xs leading-5 opacity-60">{{ t('onlinePage.description') }}</p>
        </div>
        <NButton type="primary" size="small" :disabled="loading || kickingKey !== null" @click="loadData()">
          <template #icon><RefreshCw :size="16" :class="{ 'animate-spin': loading }" /></template>
          {{ t('common.refresh') }}
        </NButton>
      </div>

      <form class="flex flex-wrap items-center gap-3" @submit.prevent="search">
        <div class="w-full sm:w-48">
          <NInput
            v-model:value="filters.username"
            class="w-full"
            size="small"
            clearable
            :disabled="loading"
            :placeholder="t('onlinePage.usernamePlaceholder')"
            :aria-label="t('onlinePage.username')"
          />
        </div>
        <div class="w-full sm:w-48">
          <NInput
            v-model:value="filters.ip"
            class="w-full"
            size="small"
            clearable
            :disabled="loading"
            :placeholder="t('onlinePage.ipPlaceholder')"
            :aria-label="t('onlinePage.loginIp')"
          />
        </div>
        <NButton attr-type="submit" type="primary" size="small" :disabled="loading">
          <template #icon><Search :size="16" /></template>
          {{ t('common.search') }}
        </NButton>
        <NButton type="primary" size="small" :disabled="loading" @click="resetFilters">
          <template #icon><RotateCcw :size="16" /></template>
          {{ t('common.reset') }}
        </NButton>
      </form>

      <NDataTable
        remote
        size="small"
        :data="tableData"
        :columns="columns"
        :loading="loading"
        :scroll-x="tableScrollX"
        :pagination="pagination"
        :row-key="(row: OnlineSession) => row.sessionId"
        @update:page="onPageChange"
        @update:page-size="onPageSizeChange"
      >
        <template #empty>
          <div class="py-10 text-center text-sm opacity-60">
            {{ hasFilters ? t('onlinePage.noMatches') : t('onlinePage.noData') }}
          </div>
        </template>
      </NDataTable>
    </div>
  </NCard>
</template>
