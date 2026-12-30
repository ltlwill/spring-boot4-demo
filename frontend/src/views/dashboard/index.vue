<script setup lang="ts">
import { computed, onMounted, ref, type Component } from 'vue'
import dayjs from 'dayjs'
import 'dayjs/locale/zh-cn'
import {
  AlertTriangle,
  Bot,
  ClipboardList,
  FileText,
  LogIn,
  RefreshCw,
  Users,
} from 'lucide-vue-next'
import { toast } from 'vue-sonner'
import { i18n, t } from '@/i18n'
import type { MessageKey } from '@/i18n'
import { useAppStore } from '@/stores/app'
import { useUserStore } from '@/stores/user'
import AppChart from '@/components/AppChart.vue'
import AsyncState from '@/components/AsyncState.vue'
import MiniSparkline from '@/components/MiniSparkline.vue'
import { getDashboardOverviewApi, type DashboardAiTopUser, type DashboardAnomaly, type DashboardOverview } from '@/api/dashboard'
import { resolveGreetingKey } from './greeting'
import {
  anomalySourceKey,
  formatDuration,
  formatSuccessRate,
  formatTrendLabels,
} from './format'

const appStore = useAppStore()
const userStore = useUserStore()

const PRIMARY = '#6366f1'
const SUCCESS = '#22c55e'
const WARNING = '#f59e0b'
const ERROR = '#f43f5e'

const overview = ref<DashboardOverview | null>(null)
const loading = ref(true)
const refreshing = ref(false)
const loadError = ref<string | null>(null)
let requestSeq = 0

async function loadOverview(manual = false): Promise<void> {
  const seq = ++requestSeq
  if (manual) {
    refreshing.value = true
  } else if (!overview.value) {
    loading.value = true
  }
  loadError.value = null
  try {
    const data = await getDashboardOverviewApi()
    if (seq !== requestSeq) return
    overview.value = data
  } catch (error) {
    if (seq !== requestSeq) return
    const message = error instanceof Error && error.message ? error.message : t('dashboard.loadFailed')
    if (!overview.value) {
      loadError.value = message
    } else {
      toast.error(message)
    }
  } finally {
    if (seq === requestSeq) {
      loading.value = false
      refreshing.value = false
    }
  }
}

onMounted(() => {
  void loadOverview()
})

const locale = i18n.global.locale

const displayName = computed(() => userStore.displayName || String(userStore.loginId ?? ''))

const greeting = computed(() =>
  `${t(resolveGreetingKey(new Date().getHours()))}${locale.value === 'zh-CN' ? '，' : ', '}${displayName.value}`,
)

const dateText = computed(() => {
  const now = dayjs()
  return locale.value === 'zh-CN'
    ? now.locale('zh-cn').format('YYYY年M月D日 dddd')
    : now.locale('en').format('dddd, MMMM D, YYYY')
})

function formatNumber(value: number): string {
  if (!Number.isFinite(value)) return '—'
  return new Intl.NumberFormat(locale.value).format(value)
}

function formatTimestamp(value: string | null | undefined): string {
  if (!value) return ''
  const parsed = dayjs(value)
  return parsed.isValid() ? parsed.format('MM-DD HH:mm:ss') : value
}

const heroMetrics = computed(() => [
  {
    labelKey: 'dashboard.onlineUsers' as MessageKey,
    value: overview.value ? formatNumber(overview.value.onlineUsers) : '—',
    icon: Users,
  },
  {
    labelKey: 'dashboard.taskSuccessRate' as MessageKey,
    value: overview.value ? formatSuccessRate(overview.value.task.successRate) : '—',
    icon: ClipboardList,
  },
  {
    labelKey: 'dashboard.aiCalls' as MessageKey,
    value: overview.value ? formatNumber(overview.value.ai.calls) : '—',
    icon: Bot,
  },
])

interface KpiCard {
  key: string
  labelKey: MessageKey
  value: string
  hint: string
  icon: Component
  iconClass: string
  valueClass: string
  spark: number[]
  sparkClass: string
  live?: boolean
}

const kpis = computed<KpiCard[]>(() => {
  const data = overview.value
  if (!data) return []
  return [
    {
      key: 'users',
      labelKey: 'dashboard.statUsers',
      value: formatNumber(data.userTotal),
      hint: t('dashboard.statUsersHint', { count: formatNumber(data.userNew7d) }),
      icon: Users,
      iconClass: 'text-primary bg-primary/10',
      valueClass: 'text-primary',
      spark: data.userTrend.map((item) => item.value),
      sparkClass: 'text-primary',
    },
    {
      key: 'online',
      labelKey: 'dashboard.statOnline',
      value: formatNumber(data.onlineUsers),
      hint: t('dashboard.statOnlineHint'),
      icon: Users,
      iconClass: 'text-success bg-success/10',
      valueClass: 'text-success',
      spark: [],
      sparkClass: 'text-success',
      live: true,
    },
    {
      key: 'task',
      labelKey: 'dashboard.statTaskRate',
      value: formatSuccessRate(data.task.successRate),
      hint: t('dashboard.statTaskHint', {
        total: formatNumber(data.task.total),
        failed: formatNumber(data.task.failed),
      }),
      icon: ClipboardList,
      iconClass: 'text-warning bg-warning/10',
      valueClass: 'text-warning',
      spark: data.task.total > 0 ? data.task.trend.map((item) => item.success) : [],
      sparkClass: 'text-warning',
    },
    {
      key: 'ai',
      labelKey: 'dashboard.statAiCalls',
      value: formatNumber(data.ai.calls),
      hint: t('dashboard.statAiHint', {
        success: formatNumber(data.ai.success),
        failed: formatNumber(data.ai.failed),
        interrupted: formatNumber(data.ai.interrupted),
      }),
      icon: Bot,
      iconClass: 'text-secondary bg-secondary/10',
      valueClass: 'text-secondary',
      spark: data.ai.calls > 0 ? data.ai.trend.map((item) => item.calls) : [],
      sparkClass: 'text-secondary',
    },
  ]
})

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

const userTrend = computed(() => overview.value?.userTrend ?? [])
const hasUserTrend = computed(() => userTrend.value.some((item) => item.value > 0))

const taskTrend = computed(() => overview.value?.task.trend ?? [])
const hasTaskTrend = computed(() => taskTrend.value.some((item) => item.success + item.failed + item.skipped > 0))
const hasTaskOutcome = computed(() => (overview.value?.task.total ?? 0) > 0)

const aiTrend = computed(() => overview.value?.ai.trend ?? [])
const hasAiTrend = computed(() => aiTrend.value.some((item) => item.calls > 0))

const userTrendOption = computed(() => {
  const p = palette.value
  return {
    color: [PRIMARY],
    tooltip: {
      trigger: 'axis',
      backgroundColor: p.tooltipBg,
      borderColor: p.tooltipBorder,
      textStyle: { color: p.tooltipText },
    },
    grid: { left: 4, right: 10, top: 20, bottom: 0, containLabel: true },
    xAxis: {
      type: 'category',
      boundaryGap: false,
      data: formatTrendLabels(userTrend.value),
      axisLine: { lineStyle: { color: p.axis } },
      axisTick: { show: false },
      axisLabel: { color: p.text },
    },
    yAxis: {
      type: 'value',
      minInterval: 1,
      splitLine: { lineStyle: { color: p.split } },
      axisLabel: { color: p.text },
    },
    series: [
      {
        name: t('dashboard.userNewSeries'),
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
        data: userTrend.value.map((item) => item.value),
      },
    ],
  }
})

const taskStatusOption = computed(() => {
  const p = palette.value
  const task = overview.value?.task
  const items = [
    { name: t('dashboard.taskSuccess'), value: task?.success ?? 0, color: SUCCESS },
    { name: t('dashboard.taskFailed'), value: task?.failed ?? 0, color: ERROR },
    { name: t('dashboard.taskSkipped'), value: task?.skipped ?? 0, color: WARNING },
  ]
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
        center: ['50%', '44%'],
        avoidLabelOverlap: true,
        itemStyle: { borderColor: p.card, borderWidth: 3, borderRadius: 6 },
        label: { show: false },
        labelLine: { show: false },
        data: items.map((item) => ({
          name: item.name,
          value: item.value,
          itemStyle: { color: item.color },
        })),
      },
    ],
  }
})

const taskTrendOption = computed(() => {
  const p = palette.value
  return {
    color: [SUCCESS, ERROR, WARNING],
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
    grid: { left: 4, right: 10, top: 36, bottom: 0, containLabel: true },
    xAxis: {
      type: 'category',
      data: formatTrendLabels(taskTrend.value),
      axisLine: { lineStyle: { color: p.axis } },
      axisTick: { show: false },
      axisLabel: { color: p.text },
    },
    yAxis: {
      type: 'value',
      minInterval: 1,
      splitLine: { lineStyle: { color: p.split } },
      axisLabel: { color: p.text },
    },
    series: [
      {
        name: t('dashboard.taskSuccess'),
        type: 'bar',
        stack: 'tasks',
        barWidth: 14,
        data: taskTrend.value.map((item) => item.success),
      },
      {
        name: t('dashboard.taskFailed'),
        type: 'bar',
        stack: 'tasks',
        barWidth: 14,
        data: taskTrend.value.map((item) => item.failed),
      },
      {
        name: t('dashboard.taskSkipped'),
        type: 'bar',
        stack: 'tasks',
        barWidth: 14,
        itemStyle: { borderRadius: [4, 4, 0, 0] },
        data: taskTrend.value.map((item) => item.skipped),
      },
    ],
  }
})

const aiTrendOption = computed(() => {
  const p = palette.value
  return {
    color: [PRIMARY, ERROR],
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
    grid: { left: 4, right: 10, top: 36, bottom: 0, containLabel: true },
    xAxis: {
      type: 'category',
      boundaryGap: false,
      data: formatTrendLabels(aiTrend.value),
      axisLine: { lineStyle: { color: p.axis } },
      axisTick: { show: false },
      axisLabel: { color: p.text },
    },
    yAxis: {
      type: 'value',
      minInterval: 1,
      splitLine: { lineStyle: { color: p.split } },
      axisLabel: { color: p.text },
    },
    series: [
      {
        name: t('dashboard.aiCallsSeries'),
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
              { offset: 0, color: 'rgba(99, 102, 241, 0.24)' },
              { offset: 1, color: 'rgba(99, 102, 241, 0.02)' },
            ],
          },
        },
        data: aiTrend.value.map((item) => item.calls),
      },
      {
        name: t('dashboard.aiFailedSeries'),
        type: 'line',
        smooth: true,
        showSymbol: false,
        lineStyle: { width: 2 },
        data: aiTrend.value.map((item) => item.failed),
      },
    ],
  }
})

function anomalyIcon(source: string): Component {
  switch (source) {
    case 'job':
      return ClipboardList
    case 'ai':
      return Bot
    case 'login':
      return LogIn
    case 'operation':
      return FileText
    default:
      return AlertTriangle
  }
}

function anomalyTone(level: string): string {
  return level === 'error' ? 'text-error bg-error/10' : 'text-warning bg-warning/10'
}

const anomalies = computed<DashboardAnomaly[]>(() => overview.value?.recentAnomalies ?? [])

const aiTopUsers = computed<DashboardAiTopUser[]>(() => overview.value?.aiTopUsers ?? [])

function topUserLabel(item: DashboardAiTopUser): string {
  return item.nickname?.trim() || item.username?.trim() || t('dashboard.aiTopUserFallback', { id: item.userId })
}

function topUserSubtitle(item: DashboardAiTopUser): string {
  const username = item.username?.trim()
  const nickname = item.nickname?.trim()
  if (!username || !nickname || username === nickname) return ''
  return username
}

const taskAvgText = computed(() => {
  const task = overview.value?.task
  if (!task) return ''
  return t('dashboard.taskAvgDuration', { value: formatDuration(task.avgDurationMs) })
})

const aiAvgText = computed(() => {
  const ai = overview.value?.ai
  if (!ai || ai.avgLatencyMs === null) return ''
  return t('dashboard.aiAvgLatency', { value: formatDuration(ai.avgLatencyMs) })
})

const aiTokenText = computed(() => {
  const ai = overview.value?.ai
  if (!ai) return ''
  return t('dashboard.aiTokenSummary', {
    prompt: formatNumber(ai.promptTokens),
    completion: formatNumber(ai.completionTokens),
  })
})

const aiUsage = computed(() => {
  const ai = overview.value?.ai
  if (!ai) return null
  const totalTokens = ai.promptTokens + ai.completionTokens
  const promptPct = totalTokens > 0 ? (ai.promptTokens / totalTokens) * 100 : 0
  const callPct = (count: number) => (ai.calls > 0 ? (count / ai.calls) * 100 : 0)
  return {
    calls: ai.calls,
    success: ai.success,
    failed: ai.failed,
    interrupted: ai.interrupted,
    promptTokens: ai.promptTokens,
    completionTokens: ai.completionTokens,
    totalTokens,
    hasTokens: totalTokens > 0,
    promptPct,
    completionPct: totalTokens > 0 ? 100 - promptPct : 0,
    successRateText: ai.calls > 0 ? formatSuccessRate(callPct(ai.success)) : '—',
    avgLatencyText: ai.avgLatencyMs === null ? '—' : formatDuration(ai.avgLatencyMs),
    successPct: callPct(ai.success),
    failedPct: callPct(ai.failed),
    interruptedPct: callPct(ai.interrupted),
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
      <div class="relative flex min-h-[148px] flex-col gap-6 p-6 pb-12 lg:flex-row lg:items-center lg:justify-between lg:pb-6">
        <div class="space-y-1.5 lg:self-start">
          <p class="text-sm text-primary-content/70">{{ dateText }}</p>
          <h2 class="text-2xl font-semibold">{{ greeting }}</h2>
          <p class="max-w-xl text-sm leading-5 text-primary-content/80">
            {{ t('dashboard.heroSubtitle') }}
          </p>
        </div>
        <div class="grid shrink-0 grid-cols-3 gap-3 lg:w-80">
          <div
            v-for="metric in heroMetrics"
            :key="metric.labelKey"
            class="rounded-xl bg-white/10 p-3 text-center backdrop-blur-sm"
          >
            <component :is="metric.icon" class="mx-auto mb-1 size-4 text-primary-content/70" aria-hidden="true" />
            <p class="text-lg font-semibold tabular-nums">{{ metric.value }}</p>
            <p class="mt-0.5 text-xs text-primary-content/70">{{ t(metric.labelKey) }}</p>
          </div>
        </div>
        <div class="absolute bottom-1.5 left-6 flex flex-wrap items-center gap-x-3 gap-y-1 text-xs leading-4 text-primary-content/70">
          <span v-if="overview">
            {{ t('dashboard.updatedAt', { time: formatTimestamp(overview.generatedAt) }) }}
          </span>
          <button
            type="button"
            class="inline-flex -my-1 items-center gap-1 rounded-md px-1.5 py-1 text-xs leading-4 text-primary-content/80 transition-colors hover:bg-white/15 hover:text-primary-content focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary-content disabled:opacity-60"
            :disabled="refreshing || loading"
            :aria-label="t('dashboard.refreshData')"
            @click="loadOverview(true)"
          >
            <RefreshCw :class="['size-3.5', refreshing ? 'animate-spin' : '']" aria-hidden="true" />
            <span class="hidden sm:inline">{{ t('common.refresh') }}</span>
          </button>
        </div>
      </div>
    </section>

    <AsyncState
      :loading="loading && !overview"
      :error="overview ? null : loadError"
      @retry="loadOverview()"
    >
      <template #skeleton>
        <div class="space-y-4" aria-hidden="true">
          <div class="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <div v-for="row in 4" :key="row" class="skeleton h-[132px] rounded-2xl" />
          </div>
          <div class="grid grid-cols-1 gap-4 lg:grid-cols-3">
            <div v-for="row in 3" :key="row" class="skeleton h-[380px] rounded-2xl" />
          </div>
          <div class="grid grid-cols-1 gap-4 lg:grid-cols-3">
            <div class="skeleton h-[380px] rounded-2xl" />
            <div class="skeleton h-[380px] rounded-2xl lg:col-span-2" />
          </div>
          <div class="grid grid-cols-1 gap-4 lg:grid-cols-3">
            <div class="skeleton h-[300px] rounded-2xl lg:col-span-2" />
            <div class="skeleton h-[300px] rounded-2xl" />
          </div>
        </div>
      </template>

      <div v-if="overview" class="space-y-4">
        <section class="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
          <div v-for="kpi in kpis" :key="kpi.key" class="card bg-base-100 shadow-sm">
            <div class="card-body gap-2 p-5">
              <div class="flex items-start justify-between">
                <p class="text-sm text-base-content/60">{{ t(kpi.labelKey) }}</p>
                <span :class="['flex size-9 items-center justify-center rounded-xl', kpi.iconClass]">
                  <component :is="kpi.icon" class="size-4" aria-hidden="true" />
                </span>
              </div>
              <div class="flex items-end justify-between gap-2">
                <p :class="['text-2xl font-semibold tabular-nums', kpi.valueClass]">{{ kpi.value }}</p>
                <MiniSparkline
                  v-if="kpi.spark.length > 1"
                  :points="kpi.spark"
                  :class="['h-8 w-20 shrink-0', kpi.sparkClass]"
                />
                <span
                  v-else-if="kpi.live"
                  class="mb-1.5 size-2.5 shrink-0 animate-pulse rounded-full bg-success"
                  aria-hidden="true"
                />
              </div>
              <p class="text-xs text-base-content/45">{{ kpi.hint }}</p>
            </div>
          </div>
        </section>

        <section class="grid grid-cols-1 gap-4 lg:grid-cols-3">
          <div class="card bg-base-100 shadow-sm">
            <div class="card-body gap-1">
              <div class="flex items-start justify-between gap-3">
                <div>
                  <h3 class="card-title text-base">{{ t('dashboard.userTrendTitle') }}</h3>
                  <p class="text-xs text-base-content/50">{{ t('dashboard.userTrendHint') }}</p>
                </div>
                <span class="badge badge-ghost badge-sm">{{ t('dashboard.last7Days') }}</span>
              </div>
              <AsyncState
                :empty="!hasUserTrend"
                :empty-title="t('dashboard.userTrendEmpty')"
                min-height="300px"
                class="mt-2 flex flex-col justify-center"
              >
                <AppChart
                  :option="userTrendOption"
                  :height="300"
                  :aria-label="t('dashboard.userTrendTitle')"
                />
              </AsyncState>
            </div>
          </div>

          <div class="card bg-base-100 shadow-sm">
            <div class="card-body gap-1">
              <div class="flex items-start justify-between gap-3">
                <div>
                  <h3 class="card-title text-base">{{ t('dashboard.taskTrendTitle') }}</h3>
                  <p class="text-xs text-base-content/50">{{ t('dashboard.taskTrendHint') }}</p>
                </div>
                <span class="badge badge-ghost badge-sm">{{ t('dashboard.last7Days') }}</span>
              </div>
              <AsyncState
                :empty="!hasTaskTrend"
                :empty-title="t('dashboard.taskRunsEmpty')"
                min-height="300px"
                class="mt-2 flex flex-col justify-center"
              >
                <AppChart
                  :option="taskTrendOption"
                  :height="300"
                  :aria-label="t('dashboard.taskTrendTitle')"
                />
              </AsyncState>
            </div>
          </div>

          <div class="card bg-base-100 shadow-sm">
            <div class="card-body gap-1">
              <div class="flex items-start justify-between gap-3">
                <div>
                  <h3 class="card-title text-base">{{ t('dashboard.taskStatusTitle') }}</h3>
                  <p class="text-xs text-base-content/50">{{ t('dashboard.taskStatusHint') }}</p>
                </div>
              </div>
              <AsyncState
                :empty="!hasTaskOutcome"
                :empty-title="t('dashboard.taskRunsEmpty')"
                min-height="300px"
                class="mt-2 flex flex-col justify-center"
              >
                <div class="relative">
                  <AppChart
                    :option="taskStatusOption"
                    :height="300"
                    :aria-label="t('dashboard.taskStatusTitle')"
                  />
                  <div
                    class="pointer-events-none absolute inset-x-0 text-center"
                    :style="{ top: 'calc(44% - 26px)' }"
                  >
                    <p class="text-xl font-semibold tabular-nums">
                      {{ formatSuccessRate(overview.task.successRate) }}
                    </p>
                    <p class="text-xs text-base-content/50">{{ t('dashboard.taskSuccessRate') }}</p>
                  </div>
                </div>
              </AsyncState>
              <p v-if="hasTaskOutcome" class="mt-1 text-center text-xs text-base-content/45">
                {{ taskAvgText }}
              </p>
            </div>
          </div>
        </section>

        <section class="grid grid-cols-1 gap-4 lg:grid-cols-3">
          <div class="card bg-base-100 shadow-sm">
            <div class="card-body gap-1">
              <div class="flex items-start justify-between gap-3">
                <div class="min-w-0">
                  <h3 class="card-title text-base">{{ t('dashboard.aiTopTitle') }}</h3>
                  <p class="text-xs text-base-content/50">{{ t('dashboard.aiTopHint') }}</p>
                </div>
                <span
                  class="flex size-9 shrink-0 items-center justify-center rounded-xl bg-primary/10 text-primary"
                  aria-hidden="true"
                >
                  <Users class="size-4" />
                </span>
              </div>
              <AsyncState
                :empty="aiTopUsers.length === 0"
                :empty-title="t('dashboard.aiTopEmpty')"
                min-height="300px"
                :class="aiTopUsers.length === 0 ? 'mt-2 flex flex-col justify-center' : 'mt-2'"
              >
                <div class="flex flex-col">
                  <div class="flex items-center gap-2.5 border-b border-base-content/5 pb-2 text-xs text-base-content/45">
                    <span class="w-6 shrink-0 text-center">#</span>
                    <span class="min-w-0 flex-1">{{ t('dashboard.aiTopUser') }}</span>
                    <span class="w-10 shrink-0 text-right">{{ t('dashboard.aiTopCalls') }}</span>
                    <span class="w-16 shrink-0 text-right">{{ t('dashboard.aiTopTokens') }}</span>
                  </div>
                  <ul class="max-h-[292px] divide-y divide-base-content/5 overflow-y-auto pr-1">
                    <li
                      v-for="(item, index) in aiTopUsers"
                      :key="item.userId"
                      class="flex items-center gap-2.5 py-2.5"
                    >
                      <span
                        :class="[
                          'flex size-6 shrink-0 items-center justify-center rounded-full text-xs font-semibold tabular-nums',
                          index < 3 ? 'bg-primary/10 text-primary' : 'bg-base-content/5 text-base-content/55',
                        ]"
                      >
                        {{ index + 1 }}
                      </span>
                      <div class="min-w-0 flex-1">
                        <p class="truncate text-sm font-medium">{{ topUserLabel(item) }}</p>
                        <p v-if="topUserSubtitle(item)" class="truncate text-xs text-base-content/45">
                          {{ topUserSubtitle(item) }}
                        </p>
                      </div>
                      <span class="w-10 shrink-0 text-right text-sm tabular-nums">
                        {{ formatNumber(item.calls) }}
                      </span>
                      <span class="w-16 shrink-0 text-right text-sm tabular-nums text-base-content/70">
                        {{ formatNumber(item.totalTokens) }}
                      </span>
                    </li>
                  </ul>
                </div>
              </AsyncState>
            </div>
          </div>

          <div class="card bg-base-100 shadow-sm lg:col-span-2">
            <div class="card-body gap-1">
              <div class="flex flex-wrap items-start justify-between gap-3">
                <div>
                  <h3 class="card-title text-base">{{ t('dashboard.aiTrendTitle') }}</h3>
                  <p class="text-xs text-base-content/50">{{ t('dashboard.aiTrendHint') }}</p>
                </div>
                <span class="badge badge-ghost badge-sm">{{ t('dashboard.last7Days') }}</span>
              </div>
              <div
                v-if="overview.ai.calls > 0"
                class="mt-1 flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-base-content/55"
              >
                <span class="tabular-nums">{{ aiTokenText }}</span>
                <span v-if="aiAvgText" class="tabular-nums">{{ aiAvgText }}</span>
              </div>
              <AsyncState
                :empty="!hasAiTrend"
                :empty-title="t('dashboard.aiTrendEmpty')"
                min-height="280px"
                class="mt-2 flex flex-col justify-center"
              >
                <AppChart
                  :option="aiTrendOption"
                  :height="280"
                  :aria-label="t('dashboard.aiTrendTitle')"
                />
              </AsyncState>
            </div>
          </div>
        </section>

        <section class="grid grid-cols-1 gap-4 lg:grid-cols-3">
          <div class="card bg-base-100 shadow-sm lg:col-span-2">
            <div class="card-body gap-3">
              <div class="flex items-start justify-between gap-3">
                <div>
                  <h3 class="card-title text-base">{{ t('dashboard.anomaliesTitle') }}</h3>
                  <p class="text-xs text-base-content/50">
                    {{ t('dashboard.anomaliesHint', { count: formatNumber(overview.anomalyCount) }) }}
                  </p>
                </div>
              </div>
              <AsyncState
                :empty="anomalies.length === 0"
                :empty-title="t('dashboard.anomaliesEmpty')"
                min-height="220px"
                class="flex flex-col justify-center"
              >
                <ul class="max-h-80 space-y-2 overflow-y-auto pr-1">
                  <li
                    v-for="(item, index) in anomalies"
                    :key="`${item.source}-${item.time ?? ''}-${index}`"
                    class="flex items-start gap-3 rounded-xl border border-base-content/5 bg-base-content/[0.02] px-3 py-2.5"
                  >
                    <span :class="['mt-0.5 flex size-8 shrink-0 items-center justify-center rounded-full', anomalyTone(item.level)]">
                      <component :is="anomalyIcon(item.source)" class="size-4" aria-hidden="true" />
                    </span>
                    <div class="min-w-0 flex-1 space-y-1">
                      <div class="flex flex-wrap items-center gap-1.5">
                        <span class="badge badge-ghost badge-sm">{{ t(anomalySourceKey(item.source)) }}</span>
                        <span :class="['badge badge-sm', item.level === 'error' ? 'badge-error badge-outline' : 'badge-warning badge-outline']">
                          {{ t(item.level === 'error' ? 'dashboard.levelError' : 'dashboard.levelWarning') }}
                        </span>
                        <span v-if="item.time" class="ml-auto text-xs tabular-nums text-base-content/45">
                          {{ formatTimestamp(item.time) }}
                        </span>
                      </div>
                      <p class="break-words text-sm leading-5">{{ item.summary }}</p>
                    </div>
                  </li>
                </ul>
              </AsyncState>
            </div>
          </div>

          <div class="card bg-base-100 shadow-sm">
            <div class="card-body gap-3">
              <div class="flex items-start justify-between gap-3">
                <div class="min-w-0">
                  <h3 class="card-title text-base">{{ t('dashboard.aiUsageTitle') }}</h3>
                  <p class="text-xs leading-5 text-base-content/50">{{ t('dashboard.aiUsageHint') }}</p>
                </div>
                <span
                  class="flex size-9 shrink-0 items-center justify-center rounded-xl bg-secondary/10 text-secondary"
                  aria-hidden="true"
                >
                  <Bot class="size-4" />
                </span>
              </div>

              <AsyncState
                :empty="!aiUsage || aiUsage.calls === 0"
                :empty-title="t('dashboard.aiUsageEmpty')"
                min-height="220px"
                class="flex flex-col justify-center"
              >
                <div v-if="aiUsage" class="flex flex-1 flex-col gap-4">
                  <div>
                    <p class="text-xs text-base-content/50">{{ t('dashboard.aiTotalTokens') }}</p>
                    <p class="mt-0.5 text-2xl font-semibold tabular-nums text-secondary">
                      {{ formatNumber(aiUsage.totalTokens) }}
                    </p>
                    <template v-if="aiUsage.hasTokens">
                      <div class="mt-3 flex h-2 w-full overflow-hidden rounded-full bg-base-content/10" aria-hidden="true">
                        <span class="h-full bg-primary" :style="{ width: `${aiUsage.promptPct}%` }" />
                        <span class="h-full bg-secondary" :style="{ width: `${aiUsage.completionPct}%` }" />
                      </div>
                      <dl class="mt-3 grid grid-cols-2 gap-2 text-xs">
                        <div class="rounded-xl border border-base-content/5 bg-base-content/[0.02] px-3 py-2">
                          <dt class="flex items-center gap-1.5 text-base-content/50">
                            <span class="size-2 shrink-0 rounded-full bg-primary" aria-hidden="true" />
                            {{ t('dashboard.aiPromptTokens') }}
                          </dt>
                          <dd class="mt-0.5 text-sm font-medium tabular-nums">{{ formatNumber(aiUsage.promptTokens) }}</dd>
                        </div>
                        <div class="rounded-xl border border-base-content/5 bg-base-content/[0.02] px-3 py-2">
                          <dt class="flex items-center gap-1.5 text-base-content/50">
                            <span class="size-2 shrink-0 rounded-full bg-secondary" aria-hidden="true" />
                            {{ t('dashboard.aiCompletionTokens') }}
                          </dt>
                          <dd class="mt-0.5 text-sm font-medium tabular-nums">{{ formatNumber(aiUsage.completionTokens) }}</dd>
                        </div>
                      </dl>
                    </template>
                    <p
                      v-else
                      class="mt-3 rounded-xl border border-dashed border-base-content/15 px-3 py-2 text-xs text-base-content/50"
                    >
                      {{ t('dashboard.aiUsageNoToken') }}
                    </p>
                  </div>

                  <div class="grid grid-cols-2 gap-2">
                    <div class="rounded-xl border border-base-content/5 bg-base-content/[0.02] px-3 py-2.5">
                      <p class="text-xs text-base-content/50">{{ t('dashboard.aiSuccessRate') }}</p>
                      <p class="mt-1 text-lg font-semibold tabular-nums">{{ aiUsage.successRateText }}</p>
                    </div>
                    <div class="rounded-xl border border-base-content/5 bg-base-content/[0.02] px-3 py-2.5">
                      <p class="text-xs text-base-content/50">{{ t('dashboard.aiAvgLatencyLabel') }}</p>
                      <p class="mt-1 text-lg font-semibold tabular-nums">{{ aiUsage.avgLatencyText }}</p>
                    </div>
                  </div>

                  <div>
                    <div class="flex h-1.5 w-full overflow-hidden rounded-full bg-base-content/10" aria-hidden="true">
                      <span class="h-full bg-success" :style="{ width: `${aiUsage.successPct}%` }" />
                      <span class="h-full bg-error" :style="{ width: `${aiUsage.failedPct}%` }" />
                      <span class="h-full bg-warning" :style="{ width: `${aiUsage.interruptedPct}%` }" />
                    </div>
                    <div class="mt-2 flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-base-content/55">
                      <span class="inline-flex items-center gap-1.5">
                        <span class="size-2 rounded-full bg-success" aria-hidden="true" />
                        {{ t('dashboard.aiSuccess') }}
                        <span class="font-medium tabular-nums text-base-content/75">{{ formatNumber(aiUsage.success) }}</span>
                      </span>
                      <span class="inline-flex items-center gap-1.5">
                        <span class="size-2 rounded-full bg-error" aria-hidden="true" />
                        {{ t('dashboard.aiFailed') }}
                        <span class="font-medium tabular-nums text-base-content/75">{{ formatNumber(aiUsage.failed) }}</span>
                      </span>
                      <span class="inline-flex items-center gap-1.5">
                        <span class="size-2 rounded-full bg-warning" aria-hidden="true" />
                        {{ t('dashboard.aiInterrupted') }}
                        <span class="font-medium tabular-nums text-base-content/75">{{ formatNumber(aiUsage.interrupted) }}</span>
                      </span>
                    </div>
                  </div>
                </div>
              </AsyncState>
            </div>
          </div>
        </section>
      </div>
    </AsyncState>
  </div>
</template>
