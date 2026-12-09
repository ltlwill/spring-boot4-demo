<script setup lang="ts">
import { computed, type Component } from 'vue'
import dayjs from 'dayjs'
import 'dayjs/locale/zh-cn'
import {
  Activity,
  ArrowDownRight,
  ArrowUpRight,
  Bell,
  BookOpen,
  ClipboardList,
  Database,
  Eye,
  LogIn,
  Menu,
  RefreshCw,
  ShieldCheck,
  UserPlus,
  Users,
  Zap,
} from 'lucide-vue-next'
import { NProgress } from 'naive-ui'
import { i18n, t } from '@/i18n'
import type { MessageKey } from '@/i18n'
import { useAppStore } from '@/stores/app'
import { useUserStore } from '@/stores/user'
import AppChart from '@/components/AppChart.vue'
import MiniSparkline from '@/components/MiniSparkline.vue'
import { resolveGreetingKey } from './greeting'

const appStore = useAppStore()
const userStore = useUserStore()

const PRIMARY = '#6366f1'
const SECONDARY = '#8b5cf6'
const SUCCESS = '#22c55e'
const WARNING = '#f59e0b'
const ERROR = '#f43f5e'
const PINK = '#ec4899'

const weekdayKeys: MessageKey[] = [
  'dashboard.weekdaySun',
  'dashboard.weekdayMon',
  'dashboard.weekdayTue',
  'dashboard.weekdayWed',
  'dashboard.weekdayThu',
  'dashboard.weekdayFri',
  'dashboard.weekdaySat',
]

const heroMetrics = [
  { labelKey: 'dashboard.onlineUsers' as MessageKey, value: '128', icon: Users },
  { labelKey: 'dashboard.avgResponse' as MessageKey, value: '86 ms', icon: Zap },
  { labelKey: 'dashboard.availability' as MessageKey, value: '99.98%', icon: Activity },
]

const quickLinks = [
  { labelKey: 'menu.users' as MessageKey, to: '/system/user', icon: Users },
  { labelKey: 'menu.roles' as MessageKey, to: '/system/role', icon: ShieldCheck },
  { labelKey: 'menu.menus' as MessageKey, to: '/system/menu', icon: Menu },
  { labelKey: 'menu.dict' as MessageKey, to: '/system/dict', icon: BookOpen },
]

interface KpiCard {
  labelKey: MessageKey
  compareKey: MessageKey
  value: number
  delta: string
  trend: 'up' | 'down'
  icon: Component
  iconClass: string
  valueClass: string
  spark: number[]
  sparkClass: string
}

const kpis: KpiCard[] = [
  {
    labelKey: 'dashboard.statUsers',
    compareKey: 'dashboard.vsLastMonth',
    value: 1286,
    delta: '+12.5%',
    trend: 'up',
    icon: Users,
    iconClass: 'text-primary bg-primary/10',
    valueClass: 'text-primary',
    spark: [12, 16, 14, 21, 19, 25, 23, 29, 27, 33, 31, 38],
    sparkClass: 'text-primary',
  },
  {
    labelKey: 'dashboard.statVisits',
    compareKey: 'dashboard.vsYesterday',
    value: 3642,
    delta: '+8.2%',
    trend: 'up',
    icon: Eye,
    iconClass: 'text-success bg-success/10',
    valueClass: 'text-success',
    spark: [30, 26, 34, 31, 38, 33, 41, 37, 45, 40, 48, 52],
    sparkClass: 'text-success',
  },
  {
    labelKey: 'dashboard.statTasks',
    compareKey: 'dashboard.vsYesterday',
    value: 18,
    delta: '-3.1%',
    trend: 'down',
    icon: ClipboardList,
    iconClass: 'text-warning bg-warning/10',
    valueClass: 'text-warning',
    spark: [22, 21, 25, 20, 23, 19, 21, 18, 20, 17, 19, 18],
    sparkClass: 'text-warning',
  },
  {
    labelKey: 'dashboard.statMessages',
    compareKey: 'dashboard.vsYesterday',
    value: 7,
    delta: '-6.4%',
    trend: 'down',
    icon: Bell,
    iconClass: 'text-secondary bg-secondary/10',
    valueClass: 'text-secondary',
    spark: [14, 13, 15, 12, 11, 13, 10, 9, 11, 8, 9, 7],
    sparkClass: 'text-secondary',
  },
]

const trafficPv = [820, 932, 901, 934, 1290, 1330, 1320, 1100, 1250, 1420, 1380, 1560, 1610, 1740]
const trafficUv = [320, 402, 381, 434, 590, 630, 620, 540, 610, 700, 680, 760, 790, 860]

const sourceSeries = [
  { labelKey: 'dashboard.sourceDirect' as MessageKey, value: 4820, color: PRIMARY },
  { labelKey: 'dashboard.sourceSearch' as MessageKey, value: 3910, color: SUCCESS },
  { labelKey: 'dashboard.sourceExternal' as MessageKey, value: 2140, color: WARNING },
  { labelKey: 'dashboard.sourceSocial' as MessageKey, value: 1610, color: PINK },
]
const sourceTotal = sourceSeries.reduce((sum, item) => sum + item.value, 0)

const requestSuccess = [420, 380, 460, 520, 490, 560, 610]
const requestFail = [12, 9, 18, 15, 22, 11, 14]

const healthCurrent = [96, 88, 99, 93, 91]
const healthLastWeek = [92, 84, 98, 90, 88]
const healthKeys: MessageKey[] = [
  'dashboard.healthStability',
  'dashboard.healthSpeed',
  'dashboard.healthAvailability',
  'dashboard.healthSecurity',
  'dashboard.healthSatisfaction',
]

const activities: {
  labelKey: MessageKey
  timeKey: MessageKey
  icon: Component
  tone: string
}[] = [
  { labelKey: 'dashboard.activityLogin', timeKey: 'dashboard.timeJustNow', icon: LogIn, tone: 'text-primary bg-primary/10' },
  { labelKey: 'dashboard.activityRoleUpdated', timeKey: 'dashboard.timeMinutes10', icon: ShieldCheck, tone: 'text-secondary bg-secondary/10' },
  { labelKey: 'dashboard.activityUserCreated', timeKey: 'dashboard.timeMinutes32', icon: UserPlus, tone: 'text-success bg-success/10' },
  { labelKey: 'dashboard.activityDictUpdated', timeKey: 'dashboard.timeHour1', icon: RefreshCw, tone: 'text-warning bg-warning/10' },
  { labelKey: 'dashboard.activityBackup', timeKey: 'dashboard.timeHour2', icon: Database, tone: 'text-info bg-info/10' },
]

const todos: { labelKey: MessageKey; dueKey: MessageKey; urgent: boolean }[] = [
  { labelKey: 'dashboard.todoApprove', dueKey: 'dashboard.todoDueToday', urgent: true },
  { labelKey: 'dashboard.todoTicket', dueKey: 'dashboard.todoDueToday', urgent: false },
  { labelKey: 'dashboard.todoBackup', dueKey: 'dashboard.todoDueTomorrow', urgent: false },
  { labelKey: 'dashboard.todoDictCache', dueKey: 'dashboard.todoDueWeek', urgent: false },
]
const todoDone = 1
const todoPercent = Math.round((todoDone / todos.length) * 100)

const locale = i18n.global.locale

const greeting = computed(() =>
  `${t(resolveGreetingKey(new Date().getHours()))}${locale.value === 'zh-CN' ? '，' : ', '}${displayName.value}`,
)
const displayName = computed(() => userStore.displayName || String(userStore.loginId ?? ''))

const dateText = computed(() => {
  const now = dayjs()
  return locale.value === 'zh-CN'
    ? now.locale('zh-cn').format('YYYY年M月D日 dddd')
    : now.locale('en').format('dddd, MMMM D, YYYY')
})

const trendLabels = computed(() => Array.from({ length: 14 }, (_, index) =>
  dayjs().subtract(13 - index, 'day').format('MM-DD'),
))

const weekLabels = computed(() => Array.from({ length: 7 }, (_, index) =>
  t(weekdayKeys[dayjs().subtract(6 - index, 'day').day()]),
))

function formatNumber(value: number): string {
  return new Intl.NumberFormat(locale.value).format(value)
}

interface ChartPalette {
  text: string
  axis: string
  split: string
  tooltipBg: string
  tooltipBorder: string
  tooltipText: string
  card: string
}

const palette = computed<ChartPalette>(() => appStore.isDark
  ? {
      text: '#9aa4b2',
      axis: 'rgba(255, 255, 255, 0.14)',
      split: 'rgba(255, 255, 255, 0.08)',
      tooltipBg: 'rgba(29, 35, 42, 0.96)',
      tooltipBorder: 'rgba(255, 255, 255, 0.12)',
      tooltipText: '#e6e9ee',
      card: '#1d232a',
    }
  : {
      text: '#64748b',
      axis: 'rgba(15, 23, 42, 0.14)',
      split: 'rgba(15, 23, 42, 0.07)',
      tooltipBg: 'rgba(255, 255, 255, 0.98)',
      tooltipBorder: 'rgba(15, 23, 42, 0.08)',
      tooltipText: '#0f172a',
      card: '#ffffff',
    })

const trafficOption = computed(() => {
  const p = palette.value
  return {
    color: [PRIMARY, SECONDARY],
    tooltip: {
      trigger: 'axis',
      backgroundColor: p.tooltipBg,
      borderColor: p.tooltipBorder,
      textStyle: { color: p.tooltipText },
    },
    legend: {
      top: 0,
      right: 0,
      icon: 'circle',
      itemWidth: 8,
      itemHeight: 8,
      textStyle: { color: p.text },
    },
    grid: { left: 4, right: 10, top: 38, bottom: 0, containLabel: true },
    xAxis: {
      type: 'category',
      boundaryGap: false,
      data: trendLabels.value,
      axisLine: { lineStyle: { color: p.axis } },
      axisTick: { show: false },
      axisLabel: { color: p.text },
    },
    yAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: p.split } },
      axisLabel: { color: p.text },
    },
    series: [
      {
        name: t('dashboard.seriesPv'),
        type: 'line',
        smooth: true,
        showSymbol: false,
        lineStyle: { width: 3 },
        areaStyle: {
          color: {
            type: 'linear',
            x: 0,
            y: 0,
            x2: 0,
            y2: 1,
            colorStops: [
              { offset: 0, color: 'rgba(99, 102, 241, 0.28)' },
              { offset: 1, color: 'rgba(99, 102, 241, 0.02)' },
            ],
          },
        },
        data: trafficPv,
      },
      {
        name: t('dashboard.seriesUv'),
        type: 'line',
        smooth: true,
        showSymbol: false,
        lineStyle: { width: 3 },
        areaStyle: {
          color: {
            type: 'linear',
            x: 0,
            y: 0,
            x2: 0,
            y2: 1,
            colorStops: [
              { offset: 0, color: 'rgba(139, 92, 246, 0.22)' },
              { offset: 1, color: 'rgba(139, 92, 246, 0.02)' },
            ],
          },
        },
        data: trafficUv,
      },
    ],
  }
})

const sourceOption = computed(() => {
  const p = palette.value
  return {
    tooltip: {
      trigger: 'item',
      formatter: '{b}: {c} ({d}%)',
      backgroundColor: p.tooltipBg,
      borderColor: p.tooltipBorder,
      textStyle: { color: p.tooltipText },
    },
    legend: {
      bottom: 0,
      left: 'center',
      icon: 'circle',
      itemWidth: 8,
      itemHeight: 8,
      textStyle: { color: p.text },
    },
    series: [
      {
        type: 'pie',
        radius: ['58%', '80%'],
        center: ['50%', '46%'],
        avoidLabelOverlap: true,
        itemStyle: { borderColor: p.card, borderWidth: 3, borderRadius: 6 },
        label: { show: false },
        labelLine: { show: false },
        data: sourceSeries.map((item) => ({
          name: t(item.labelKey),
          value: item.value,
          itemStyle: { color: item.color },
        })),
      },
    ],
  }
})

const requestsOption = computed(() => {
  const p = palette.value
  return {
    color: [PRIMARY, ERROR],
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      backgroundColor: p.tooltipBg,
      borderColor: p.tooltipBorder,
      textStyle: { color: p.tooltipText },
    },
    legend: {
      top: 0,
      right: 0,
      icon: 'circle',
      itemWidth: 8,
      itemHeight: 8,
      textStyle: { color: p.text },
    },
    grid: { left: 4, right: 10, top: 38, bottom: 0, containLabel: true },
    xAxis: {
      type: 'category',
      data: weekLabels.value,
      axisLine: { lineStyle: { color: p.axis } },
      axisTick: { show: false },
      axisLabel: { color: p.text },
    },
    yAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: p.split } },
      axisLabel: { color: p.text },
    },
    series: [
      {
        name: t('dashboard.requestsSuccess'),
        type: 'bar',
        stack: 'requests',
        barWidth: 18,
        itemStyle: { borderRadius: [0, 0, 0, 0] },
        data: requestSuccess,
      },
      {
        name: t('dashboard.requestsFail'),
        type: 'bar',
        stack: 'requests',
        barWidth: 18,
        itemStyle: { borderRadius: [4, 4, 0, 0] },
        data: requestFail,
      },
    ],
  }
})

const healthOption = computed(() => {
  const p = palette.value
  return {
    tooltip: {
      trigger: 'item',
      backgroundColor: p.tooltipBg,
      borderColor: p.tooltipBorder,
      textStyle: { color: p.tooltipText },
    },
    legend: {
      bottom: 0,
      left: 'center',
      icon: 'circle',
      itemWidth: 8,
      itemHeight: 8,
      textStyle: { color: p.text },
    },
    radar: {
      radius: '62%',
      center: ['50%', '48%'],
      indicator: healthKeys.map((key) => ({ name: t(key), max: 100 })),
      axisName: { color: p.text },
      splitLine: { lineStyle: { color: p.split } },
      splitArea: { areaStyle: { color: ['rgba(99, 102, 241, 0.02)', 'rgba(99, 102, 241, 0.06)'] } },
      axisLine: { lineStyle: { color: p.split } },
    },
    series: [
      {
        type: 'radar',
        data: [
          {
            value: healthCurrent,
            name: t('dashboard.healthCurrent'),
            itemStyle: { color: SECONDARY },
            lineStyle: { width: 2 },
            areaStyle: { opacity: 0.24 },
          },
          {
            value: healthLastWeek,
            name: t('dashboard.healthLastWeek'),
            itemStyle: { color: '#94a3b8' },
            lineStyle: { width: 2, type: 'dashed' },
            areaStyle: { opacity: 0.06 },
          },
        ],
      },
    ],
  }
})
</script>

<template>
  <div class="space-y-4">
    <section
      class="relative overflow-hidden rounded-2xl bg-gradient-to-br from-primary via-primary to-secondary text-primary-content shadow-sm"
    >
      <div class="pointer-events-none absolute -right-16 -top-20 size-56 rounded-full bg-white/10 blur-2xl" />
      <div class="pointer-events-none absolute -bottom-24 left-1/3 size-64 rounded-full bg-white/10 blur-3xl" />
      <div class="relative flex flex-col gap-6 p-6 lg:flex-row lg:items-center lg:justify-between">
        <div class="space-y-3">
          <p class="text-sm text-primary-content/70">{{ dateText }}</p>
          <h2 class="text-2xl font-semibold">{{ greeting }}</h2>
          <p class="max-w-xl text-sm leading-6 text-primary-content/80">
            {{ t('dashboard.heroSubtitle') }}
          </p>
          <div class="flex flex-wrap gap-2 pt-1">
            <RouterLink
              v-for="link in quickLinks"
              :key="link.to"
              :to="link.to"
              class="btn btn-sm border-0 bg-white/15 text-primary-content hover:bg-white/25"
            >
              <component :is="link.icon" class="size-4" />
              {{ t(link.labelKey) }}
            </RouterLink>
          </div>
        </div>
        <div class="grid shrink-0 grid-cols-3 gap-3 lg:w-80">
          <div
            v-for="metric in heroMetrics"
            :key="metric.labelKey"
            class="rounded-xl bg-white/10 p-3 text-center backdrop-blur-sm"
          >
            <component :is="metric.icon" class="mx-auto mb-1 size-4 text-primary-content/70" />
            <p class="text-lg font-semibold tabular-nums">{{ metric.value }}</p>
            <p class="mt-0.5 text-xs text-primary-content/70">{{ t(metric.labelKey) }}</p>
          </div>
        </div>
      </div>
    </section>

    <section class="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
      <div v-for="kpi in kpis" :key="kpi.labelKey" class="card bg-base-100 shadow-sm">
        <div class="card-body gap-2 p-5">
          <div class="flex items-start justify-between">
            <p class="text-sm text-base-content/60">{{ t(kpi.labelKey) }}</p>
            <span :class="['flex size-9 items-center justify-center rounded-xl', kpi.iconClass]">
              <component :is="kpi.icon" class="size-4" />
            </span>
          </div>
          <p :class="['text-2xl font-semibold tabular-nums', kpi.valueClass]">{{ formatNumber(kpi.value) }}</p>
          <div class="flex items-center justify-between gap-2">
            <span
              :class="[
                'flex items-center gap-0.5 text-xs font-medium',
                kpi.trend === 'up' ? 'text-success' : 'text-error',
              ]"
            >
              <component :is="kpi.trend === 'up' ? ArrowUpRight : ArrowDownRight" class="size-3.5" />
              {{ kpi.delta }}
            </span>
            <MiniSparkline :points="kpi.spark" :class="['h-8 w-20', kpi.sparkClass]" />
          </div>
          <p class="text-xs text-base-content/45">{{ t(kpi.compareKey) }}</p>
        </div>
      </div>
    </section>

    <section class="grid grid-cols-1 gap-4 lg:grid-cols-3">
      <div class="card bg-base-100 shadow-sm lg:col-span-2">
        <div class="card-body gap-1">
          <div class="flex items-start justify-between gap-3">
            <div>
              <h3 class="card-title text-base">{{ t('dashboard.trafficTrend') }}</h3>
              <p class="text-xs text-base-content/50">{{ t('dashboard.trafficTrendHint') }}</p>
            </div>
            <span class="badge badge-ghost badge-sm">{{ t('dashboard.last14Days') }}</span>
          </div>
          <AppChart :option="trafficOption" :height="300" :aria-label="t('dashboard.trafficTrend')" class="mt-2" />
        </div>
      </div>
      <div class="card bg-base-100 shadow-sm">
        <div class="card-body gap-1">
          <div class="flex items-start justify-between gap-3">
            <h3 class="card-title text-base">{{ t('dashboard.visitSource') }}</h3>
            <span class="badge badge-ghost badge-sm">{{ t('dashboard.thisMonth') }}</span>
          </div>
          <div class="relative mt-2">
            <AppChart :option="sourceOption" :height="300" :aria-label="t('dashboard.visitSource')" />
            <div
              class="pointer-events-none absolute inset-x-0 text-center"
              :style="{ top: 'calc(46% - 26px)' }"
            >
              <p class="text-xs text-base-content/50">{{ t('dashboard.sourceTotal') }}</p>
              <p class="text-xl font-semibold tabular-nums">{{ formatNumber(sourceTotal) }}</p>
            </div>
          </div>
        </div>
      </div>
    </section>

    <section class="grid grid-cols-1 gap-4 lg:grid-cols-3">
      <div class="card bg-base-100 shadow-sm lg:col-span-2">
        <div class="card-body gap-1">
          <div class="flex items-start justify-between gap-3">
            <div>
              <h3 class="card-title text-base">{{ t('dashboard.requestsTitle') }}</h3>
              <p class="text-xs text-base-content/50">{{ t('dashboard.requestsHint') }}</p>
            </div>
            <span class="badge badge-ghost badge-sm">{{ t('dashboard.thisWeek') }}</span>
          </div>
          <AppChart :option="requestsOption" :height="280" :aria-label="t('dashboard.requestsTitle')" class="mt-2" />
        </div>
      </div>
      <div class="card bg-base-100 shadow-sm">
        <div class="card-body gap-1">
          <div class="flex items-start justify-between gap-3">
            <h3 class="card-title text-base">{{ t('dashboard.healthTitle') }}</h3>
            <span class="badge badge-ghost badge-sm">{{ t('dashboard.healthHint') }}</span>
          </div>
          <AppChart :option="healthOption" :height="280" :aria-label="t('dashboard.healthTitle')" class="mt-2" />
        </div>
      </div>
    </section>

    <section class="grid grid-cols-1 gap-4 lg:grid-cols-3">
      <div class="card bg-base-100 shadow-sm">
        <div class="card-body gap-3">
          <h3 class="card-title text-base">{{ t('dashboard.activityTitle') }}</h3>
          <ol class="space-y-4">
            <li v-for="item in activities" :key="item.labelKey" class="flex gap-3">
              <span :class="['mt-0.5 flex size-8 shrink-0 items-center justify-center rounded-full', item.tone]">
                <component :is="item.icon" class="size-4" />
              </span>
              <div class="min-w-0 flex-1">
                <p class="text-sm leading-5">{{ t(item.labelKey) }}</p>
                <p class="mt-0.5 text-xs text-base-content/50">{{ t(item.timeKey) }}</p>
              </div>
            </li>
          </ol>
        </div>
      </div>

      <div class="card bg-base-100 shadow-sm">
        <div class="card-body gap-3">
          <div class="flex items-center justify-between gap-3">
            <h3 class="card-title text-base">{{ t('dashboard.todoTitle') }}</h3>
            <span class="text-xs text-base-content/50">
              {{ t('dashboard.todoCount', { done: todoDone, total: todos.length }) }}
            </span>
          </div>
          <NProgress
            :percentage="todoPercent"
            :height="6"
            :show-indicator="false"
            color="#6366f1"
            rail-color="rgba(99, 102, 241, 0.14)"
          />
          <ul class="space-y-3">
            <li v-for="todo in todos" :key="todo.labelKey" class="flex items-start gap-2.5">
              <span class="mt-1 size-4 shrink-0 rounded-full border-2 border-base-content/20" />
              <div class="min-w-0 flex-1">
                <p class="text-sm leading-5">{{ t(todo.labelKey) }}</p>
                <p class="mt-1 text-xs text-base-content/50">{{ t(todo.dueKey) }}</p>
              </div>
              <span :class="['badge badge-sm shrink-0', todo.urgent ? 'badge-error badge-outline' : 'badge-ghost']">
                {{ t(todo.urgent ? 'dashboard.todoTagUrgent' : 'dashboard.todoTagNormal') }}
              </span>
            </li>
          </ul>
        </div>
      </div>

      <div class="card bg-base-100 shadow-sm">
        <div class="card-body gap-3">
          <h3 class="card-title text-base">{{ t('dashboard.accountTitle') }}</h3>
          <dl class="space-y-3 text-sm">
            <div class="flex items-center justify-between gap-3">
              <dt class="text-base-content/50">{{ t('dashboard.accountLoginId') }}</dt>
              <dd class="font-medium">{{ userStore.loginId }}</dd>
            </div>
            <div>
              <dt class="mb-1.5 text-base-content/50">{{ t('dashboard.accountRoles') }}</dt>
              <dd class="flex flex-wrap gap-1.5">
                <span v-for="role in userStore.roles" :key="role" class="badge badge-neutral badge-sm">
                  {{ role }}
                </span>
                <span v-if="userStore.roles.length === 0" class="text-xs text-base-content/40">
                  {{ t('common.none') }}
                </span>
              </dd>
            </div>
            <div>
              <dt class="mb-1.5 flex items-center justify-between gap-2 text-base-content/50">
                <span>{{ t('dashboard.accountPermissions') }}</span>
                <span class="text-xs">{{ t('dashboard.accountPermissionCount', { count: userStore.permissions.length }) }}</span>
              </dt>
              <dd class="flex max-h-24 flex-wrap gap-1 overflow-y-auto pr-1">
                <span
                  v-for="perm in userStore.permissions"
                  :key="perm"
                  class="badge badge-success badge-outline badge-sm"
                >
                  {{ perm }}
                </span>
                <span v-if="userStore.permissions.length === 0" class="text-xs text-base-content/40">
                  {{ t('common.none') }}
                </span>
              </dd>
            </div>
          </dl>
        </div>
      </div>
    </section>
  </div>
</template>
