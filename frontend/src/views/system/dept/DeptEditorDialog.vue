<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { Save, X } from 'lucide-vue-next'
import { toast } from 'vue-sonner'
import {
  NButton,
  NForm,
  NFormItem,
  NInput,
  NInputNumber,
  NModal,
  NRadio,
  NRadioGroup,
  NTreeSelect,
} from 'naive-ui'
import type { TreeSelectOption } from 'naive-ui'
import { createDeptApi, updateDeptApi } from '@/api/dept'
import type { DeptDraft, DeptEditorTarget, SysDept } from '@/api/dept'
import { usePageAccess } from '@/composables/usePageAccess'
import {
  buildDeptParentOptions,
  deptDraftFrom,
  deptPayload,
  newDeptDraft,
  validateDeptDraft,
} from '@/utils/dept-management'
import type { DeptTreeOption } from '@/utils/dept-management'
import { i18n, t } from '@/i18n'
import type { MessageKey } from '@/i18n'

const props = defineProps<{
  target: DeptEditorTarget | null
  tree: SysDept[]
}>()
const emit = defineEmits<{ close: []; saved: [] }>()
const { ensureMutationAccess } = usePageAccess('dept:list')

const draft = reactive<DeptDraft>(newDeptDraft())
const attempted = ref(false)
const submitting = ref(false)
const original = computed(() => props.target?.dept ?? null)
const parentLocked = computed(() => Boolean(original.value && original.value.parentId === 0))
const rootSelected = computed(() => draft.parentId === 0)

const statusOptions = computed<{ label: string; value: 0 | 1 }[]>(() => [
  { label: t('common.enabled'), value: 1 },
  { label: t('common.disabled'), value: 0 },
])

function toTreeOptions(options: DeptTreeOption[]): TreeSelectOption[] {
  return options.map(({ value, label, disabled, children }) => ({
    key: value,
    value,
    label,
    disabled,
    children: children ? toTreeOptions(children) : undefined,
  }))
}

const parentOptions = computed<TreeSelectOption[]>(() => [
  { key: 0, value: 0, label: t('dept.root') },
  ...toTreeOptions(buildDeptParentOptions(props.tree, original.value?.id ?? null, i18n.global.locale.value)),
])

const errors = computed(() => (attempted.value
  ? validateDeptDraft(draft, props.tree, original.value)
  : {}))

function feedback(field: keyof DeptDraft, hint?: string): string {
  const error = errors.value[field]
  return error ? t(error as MessageKey) : hint ?? ''
}

const title = computed(() => (original.value ? t('dept.edit') : t('dept.add')))

function close(): void {
  if (!submitting.value) emit('close')
}

function onParentChange(value: number | null): void {
  draft.parentId = value ?? 0
  if (draft.parentId === 0) draft.status = 1
}

async function save(): Promise<void> {
  if (submitting.value) return
  attempted.value = true
  if (Object.keys(errors.value).length) return
  submitting.value = true
  try {
    const dept = original.value
    if (!await ensureMutationAccess(dept ? 'dept:update' : 'dept:add')) return
    if (dept) {
      await updateDeptApi(deptPayload(draft, dept))
      toast.success(t('dept.updateSuccess'))
    } else {
      await createDeptApi(deptPayload(draft))
      toast.success(t('dept.createSuccess'))
    }
    emit('close')
    emit('saved')
  } catch {
    // Keep the draft so the user can correct conflicts or stale versions.
  } finally {
    submitting.value = false
  }
}

watch(() => props.target, (target) => {
  attempted.value = false
  if (!target) return
  Object.assign(draft, target.dept ? deptDraftFrom(target.dept) : newDeptDraft(target.parentId))
}, { flush: 'post' })
</script>

<template>
  <NModal
    :show="Boolean(target)"
    preset="card"
    :title="title"
    :closable="!submitting"
    :mask-closable="!submitting"
    style="width: 580px; max-width: 92vw"
    @update:show="(value: boolean) => { if (!value) close() }"
  >
    <NForm label-placement="top" @submit.prevent="save">
      <NFormItem
        :label="t('dept.parent')"
        :validation-status="errors.parentId ? 'error' : undefined"
        :feedback="feedback('parentId', rootSelected ? t('dept.rootHint') : (parentLocked ? t('dept.rootHint') : t('dept.parentDisabledHint')))"
      >
        <NTreeSelect
          :value="draft.parentId"
          class="w-full"
          :options="parentOptions"
          clearable
          :disabled="submitting || parentLocked"
          :placeholder="t('dept.parentPlaceholder')"
          @update:value="onParentChange"
        />
      </NFormItem>

      <div class="grid grid-cols-1 items-start gap-4 sm:grid-cols-2">
        <NFormItem
          :label="t('dept.name')"
          :validation-status="errors.deptName ? 'error' : undefined"
          :feedback="feedback('deptName')"
        >
          <NInput
            v-model:value="draft.deptName"
            maxlength="64"
            clearable
            :disabled="submitting"
            :placeholder="t('dept.namePlaceholder')"
          />
        </NFormItem>
        <NFormItem
          :label="t('dept.nameEn')"
          :validation-status="errors.deptNameEn ? 'error' : undefined"
          :feedback="feedback('deptNameEn', t('dept.nameEnHint'))"
        >
          <NInput
            v-model:value="draft.deptNameEn"
            maxlength="64"
            clearable
            :disabled="submitting"
            :placeholder="t('dept.nameEnPlaceholder')"
          />
        </NFormItem>
      </div>

      <NFormItem
        :label="t('dept.code')"
        :validation-status="errors.deptCode ? 'error' : undefined"
        :feedback="feedback('deptCode', t('dept.codeHint'))"
      >
        <NInput
          v-model:value="draft.deptCode"
          maxlength="64"
          clearable
          :disabled="submitting"
          :placeholder="t('dept.codePlaceholder')"
        />
      </NFormItem>

      <div class="grid grid-cols-1 items-start gap-4 sm:grid-cols-2">
        <NFormItem
          :label="t('dept.sort')"
          :validation-status="errors.sortOrder ? 'error' : undefined"
          :feedback="feedback('sortOrder')"
        >
          <NInputNumber
            :value="draft.sortOrder"
            :min="0"
            :max="9999"
            :step="1"
            :precision="0"
            class="w-full"
            :disabled="submitting"
            @update:value="(value: number | null) => { draft.sortOrder = value ?? 0 }"
          />
        </NFormItem>
        <NFormItem
          :label="t('user.status')"
          :validation-status="errors.status ? 'error' : undefined"
          :feedback="feedback('status')"
        >
          <NRadioGroup v-model:value="draft.status" :disabled="submitting">
            <NRadio
              v-for="option in statusOptions"
              :key="option.value"
              :value="option.value"
              :disabled="rootSelected && option.value === 0"
            >
              {{ option.label }}
            </NRadio>
          </NRadioGroup>
        </NFormItem>
      </div>

      <NFormItem
        :label="t('dept.remark')"
        :validation-status="errors.remark ? 'error' : undefined"
        :feedback="feedback('remark')"
      >
        <NInput
          v-model:value="draft.remark"
          type="textarea"
          :autosize="{ minRows: 2, maxRows: 4 }"
          maxlength="255"
          show-count
          clearable
          :disabled="submitting"
          :placeholder="t('dept.remarkPlaceholder')"
        />
      </NFormItem>

      <p v-if="original" class="m-0 text-xs leading-relaxed opacity-65">
        {{ t('dept.versionHint') }}
      </p>
    </NForm>

    <template #footer>
      <div class="flex flex-wrap justify-end gap-2">
        <NButton :disabled="submitting" @click="close">
          <template #icon><X :size="16" /></template>
          {{ t('common.cancel') }}
        </NButton>
        <NButton
          v-permission="original ? 'dept:update' : 'dept:add'"
          type="primary"
          :loading="submitting"
          @click="save"
        >
          <template #icon><Save :size="16" /></template>
          {{ t('common.confirm') }}
        </NButton>
      </div>
    </template>
  </NModal>
</template>
