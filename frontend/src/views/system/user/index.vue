<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { toast } from 'vue-sonner'
import { useForm } from 'vee-validate'
import dayjs from 'dayjs'
import {
  ChevronLeft,
  ChevronRight,
  Pencil,
  Plus,
  RefreshCw,
  RotateCcw,
  Search,
  Trash2,
} from 'lucide-vue-next'
import { createUserApi, deleteUserApi, pageUsersApi, updateUserApi } from '@/api/user'
import type { SysUser } from '@/api/user'
import { confirm } from '@/composables/confirm'
import { t } from '@/i18n'

const loading = ref(false)
const tableData = ref<SysUser[]>([])
const total = ref(0)
const pageQuery = reactive({ current: 1, size: 10 })
const filters = reactive<{ username: string; nickname: string; status: '' | 0 | 1 }>({
  username: '',
  nickname: '',
  status: '',
})
const hasFilters = computed(
  () => Boolean(filters.username.trim() || filters.nickname.trim() || filters.status !== ''),
)

const dialogRef = ref<HTMLDialogElement>()
const dialogVisible = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const submitting = ref(false)

const validationSchema = computed(() => {
  const usernameRequired = t('user.usernamePlaceholder')
  return {
    username: (value: string) => (value && value.trim() ? true : usernameRequired),
  }
})

const { handleSubmit, errors, defineField, resetForm } = useForm<SysUser>({
  initialValues: { username: '', nickname: '', status: 1 },
  validationSchema,
})

const [username] = defineField('username')
const [nickname] = defineField('nickname')
const [status] = defineField('status')

const statusOn = computed({
  get: () => status.value === 1,
  set: (value: boolean) => {
    status.value = value ? 1 : 0
  },
})

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageQuery.size)))

function formatTime(value?: string): string {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm:ss') : '-'
}

async function loadData(): Promise<void> {
  loading.value = true
  try {
    const res = await pageUsersApi({
      current: pageQuery.current,
      size: pageQuery.size,
      ...(filters.username.trim() ? { username: filters.username.trim() } : {}),
      ...(filters.nickname.trim() ? { nickname: filters.nickname.trim() } : {}),
      ...(filters.status !== '' ? { status: filters.status } : {}),
    })
    tableData.value = res.records ?? []
    total.value = res.total ?? 0
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  pageQuery.current = 1
  void loadData()
}

function handleReset(): void {
  filters.username = ''
  filters.nickname = ''
  filters.status = ''
  pageQuery.current = 1
  void loadData()
}

function openCreate(): void {
  dialogMode.value = 'create'
  resetForm({ values: { username: '', nickname: '', status: 1 } })
  dialogVisible.value = true
}

function openEdit(row: SysUser): void {
  dialogMode.value = 'edit'
  resetForm({ values: { ...row } })
  dialogVisible.value = true
}

const onSubmit = handleSubmit(async (values) => {
  submitting.value = true
  try {
    if (dialogMode.value === 'create') {
      await createUserApi({
        username: values.username,
        nickname: values.nickname,
        status: values.status,
      })
      toast.success(t('user.createSuccess'))
    } else {
      await updateUserApi({ ...values })
      toast.success(t('user.updateSuccess'))
    }
    dialogVisible.value = false
    await loadData()
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    submitting.value = false
  }
})

async function handleDelete(row: SysUser): Promise<void> {
  if (row.id === undefined) {
    return
  }
  const ok = await confirm(t('user.deleteConfirm', { username: row.username }), {
    title: t('user.delete'),
    confirmText: t('common.delete'),
  })
  if (!ok) {
    return
  }
  try {
    await deleteUserApi(row.id)
    toast.success(t('user.deleteSuccess'))
    if (tableData.value.length === 1 && pageQuery.current > 1) {
      pageQuery.current -= 1
    }
    await loadData()
  } catch {
    // 错误提示已由请求拦截器统一处理
  }
}

function handleSizeChange(): void {
  pageQuery.current = 1
  void loadData()
}

function handleCurrentChange(current: number): void {
  if (current < 1 || current > totalPages.value) {
    return
  }
  pageQuery.current = current
  void loadData()
}

watch(dialogVisible, (visible) => {
  const el = dialogRef.value
  if (!el) {
    return
  }
  if (visible && !el.open) {
    el.showModal()
  } else if (!visible && el.open) {
    el.close()
  }
})

onMounted(() => {
  void loadData()
})
</script>

<template>
  <div class="card bg-base-100 shadow-sm">
    <div class="card-body gap-4">
      <div class="flex flex-wrap items-center justify-between gap-3">
        <h2 class="card-title text-base">{{ t('user.list') }}</h2>
        <div class="flex items-center gap-2">
          <button v-permission="'user:add'" class="btn btn-primary btn-sm" @click="openCreate">
            <Plus class="size-4" />
            {{ t('user.create') }}
          </button>
          <button class="btn btn-secondary btn-sm" :disabled="loading" @click="loadData">
            <RefreshCw :class="['size-4', loading ? 'animate-spin' : '']" />
            {{ t('common.refresh') }}
          </button>
        </div>
      </div>

      <form class="flex flex-wrap items-center gap-3" @submit.prevent="handleSearch">
        <input
          v-model="filters.username"
          type="text"
          class="input input-bordered input-sm w-44"
          :placeholder="t('user.username')"
          :aria-label="t('user.username')"
        />
        <input
          v-model="filters.nickname"
          type="text"
          class="input input-bordered input-sm w-44"
          :placeholder="t('user.nickname')"
          :aria-label="t('user.nickname')"
        />
        <select
          v-model="filters.status"
          class="select select-bordered select-sm w-32"
          :aria-label="t('user.status')"
        >
          <option value="">{{ t('user.allStatuses') }}</option>
          <option :value="1">{{ t('common.enabled') }}</option>
          <option :value="0">{{ t('common.disabled') }}</option>
        </select>
        <button type="submit" class="btn btn-primary btn-sm">
          <Search class="size-4" />
          {{ t('common.search') }}
        </button>
        <button type="button" class="btn btn-secondary btn-sm" @click="handleReset">
          <RotateCcw class="size-4" />
          {{ t('common.reset') }}
        </button>
      </form>

      <div class="overflow-x-auto">
        <table class="table table-sm">
          <thead class="text-base-content/60">
            <tr>
              <th class="w-16">ID</th>
              <th class="min-w-28">{{ t('user.username') }}</th>
              <th class="min-w-28">{{ t('user.nickname') }}</th>
              <th class="w-20">{{ t('user.status') }}</th>
              <th class="w-44">{{ t('user.createdAt') }}</th>
              <th class="w-44">{{ t('user.updatedAt') }}</th>
              <th class="w-36">{{ t('user.actions') }}</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in tableData" :key="row.id">
              <td>{{ row.id }}</td>
              <td class="font-medium">{{ row.username }}</td>
              <td>{{ row.nickname || '-' }}</td>
              <td>
                <span :class="['badge badge-sm', row.status === 1 ? 'badge-success' : 'badge-ghost']">
                  {{ row.status === 1 ? t('common.enabled') : t('common.disabled') }}
                </span>
              </td>
              <td class="whitespace-nowrap">{{ formatTime(row.createTime) }}</td>
              <td class="whitespace-nowrap">{{ formatTime(row.updateTime) }}</td>
              <td>
                <div class="flex items-center gap-1">
                  <button
                    v-permission="'user:update'"
                    class="btn btn-ghost btn-xs"
                    @click="openEdit(row)"
                  >
                    <Pencil class="size-3.5" />
                    {{ t('common.edit') }}
                  </button>
                  <button
                    v-permission="'user:delete'"
                    class="btn btn-ghost btn-xs text-error"
                    @click="handleDelete(row)"
                  >
                    <Trash2 class="size-3.5" />
                    {{ t('common.delete') }}
                  </button>
                </div>
              </td>
            </tr>
            <tr v-if="loading">
              <td colspan="7" class="py-12 text-center">
                <span class="loading loading-spinner loading-md"></span>
              </td>
            </tr>
            <tr v-else-if="tableData.length === 0">
              <td colspan="7" class="py-12 text-center text-base-content/50">
                {{ hasFilters ? t('user.noMatches') : t('user.noData') }}
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <div class="flex flex-wrap items-center justify-between gap-3 text-sm">
        <div class="flex items-center gap-3 text-base-content/60">
          <span>{{ t('user.total', { total }) }}</span>
          <select
            v-model.number="pageQuery.size"
            class="select select-bordered select-sm w-36"
            :aria-label="t('user.pageSize')"
            @change="handleSizeChange"
          >
            <option :value="10">{{ t('user.perPage', { size: 10 }) }}</option>
            <option :value="20">{{ t('user.perPage', { size: 20 }) }}</option>
            <option :value="50">{{ t('user.perPage', { size: 50 }) }}</option>
            <option :value="100">{{ t('user.perPage', { size: 100 }) }}</option>
          </select>
        </div>
        <div class="join">
          <button
            class="join-item btn btn-sm"
            :disabled="pageQuery.current <= 1"
            @click="handleCurrentChange(pageQuery.current - 1)"
          >
            <ChevronLeft class="size-4" />
            {{ t('user.previous') }}
          </button>
          <button class="join-item btn btn-sm btn-active pointer-events-none">
            {{ pageQuery.current }} / {{ totalPages }}
          </button>
          <button
            class="join-item btn btn-sm"
            :disabled="pageQuery.current >= totalPages"
            @click="handleCurrentChange(pageQuery.current + 1)"
          >
            {{ t('user.next') }}
            <ChevronRight class="size-4" />
          </button>
        </div>
      </div>
    </div>

    <dialog
      ref="dialogRef"
      class="modal"
      @cancel.prevent="dialogVisible = false"
      @close="dialogVisible = false"
    >
      <div class="modal-box w-11/12 max-w-md">
        <h3 class="text-lg font-semibold">
          {{ dialogMode === 'create' ? t('user.create') : t('user.edit') }}
        </h3>

        <form class="mt-5 space-y-4" novalidate @submit.prevent="onSubmit">
          <div>
            <label class="mb-2 block text-sm font-medium" for="user-username">
              {{ t('user.username') }}
            </label>
            <input
              id="user-username"
              v-model="username"
              type="text"
              class="input w-full"
              :disabled="dialogMode === 'edit'"
              :placeholder="t('user.usernamePlaceholder')"
            />
            <p v-if="errors.username" class="mt-1.5 text-xs text-error">{{ errors.username }}</p>
          </div>

          <div>
            <label class="mb-2 block text-sm font-medium" for="user-nickname">
              {{ t('user.nickname') }}
            </label>
            <input
              id="user-nickname"
              v-model="nickname"
              type="text"
              class="input w-full"
              :placeholder="t('user.nicknamePlaceholder')"
            />
          </div>

          <div class="flex items-center gap-3">
            <span class="text-sm font-medium">{{ t('user.status') }}</span>
            <input
              v-model="statusOn"
              type="checkbox"
              class="toggle toggle-primary"
              :aria-label="t('user.status')"
            />
            <span class="text-sm text-base-content/60">
              {{ statusOn ? t('common.enabled') : t('common.disabled') }}
            </span>
          </div>

          <div class="modal-action">
            <button type="button" class="btn" @click="dialogVisible = false">
              {{ t('common.cancel') }}
            </button>
            <button type="submit" class="btn btn-primary" :disabled="submitting">
              <span v-if="submitting" class="loading loading-spinner loading-sm"></span>
              {{ t('common.confirm') }}
            </button>
          </div>
        </form>
      </div>
      <form method="dialog" class="modal-backdrop">
        <button>{{ t('common.close') }}</button>
      </form>
    </dialog>
  </div>
</template>
