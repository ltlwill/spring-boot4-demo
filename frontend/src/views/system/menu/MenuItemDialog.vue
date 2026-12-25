<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { Save, X } from 'lucide-vue-next'
import { toast } from 'vue-sonner'
import {
  NAutoComplete,
  NButton,
  NForm,
  NFormItem,
  NInput,
  NInputNumber,
  NModal,
  NRadio,
  NRadioGroup,
  NSelect,
  NTreeSelect,
} from 'naive-ui'
import type { SelectOption, TreeSelectOption } from 'naive-ui'
import { createMenuApi, updateMenuApi } from '@/api/menu'
import type { MenuDraft, MenuEditorTarget, MenuType, SysMenu } from '@/api/menu'
import { pageModuleMap, pagePaths } from '@/router/page-modules'
import { usePageAccess } from '@/composables/usePageAccess'
import IconPicker from '@/components/IconPicker.vue'
import {
  buildParentOptions,
  findMenu,
  isBuiltinLockedField,
  isSystemManagedDraft,
  menuDraftFrom,
  menuPayload,
  newMenuDraft,
  parentAccepts,
  validateMenuDraft,
} from '@/utils/menu-management'
import type { MenuOption } from '@/utils/menu-management'
import { menuDisplayName } from '@/utils/menu-display'
import { t } from '@/i18n'
import type { MessageKey } from '@/i18n'

const props = defineProps<{
  target: MenuEditorTarget | null
  tree: SysMenu[]
}>()
const emit = defineEmits<{ close: []; saved: [] }>()
const { ensureMutationAccess } = usePageAccess('menu:list')

const draft = reactive<MenuDraft>(newMenuDraft())
const attempted = ref(false)
const submitting = ref(false)
const original = computed(() => props.target?.menu ?? null)
const builtin = computed(() => original.value?.builtin === 1)
const systemManaged = computed(() => isSystemManagedDraft(draft, props.tree))

const typeOptions = computed<SelectOption[]>(() => [
  { label: t('menuPage.directory'), value: 1 },
  { label: t('menuPage.page'), value: 2 },
  { label: t('menuPage.button'), value: 3 },
  { label: t('menuPage.external'), value: 4 },
])
const visibleOptions = computed<SelectOption[]>(() => [
  { label: t('menuPage.shown'), value: 1 },
  { label: t('menuPage.hidden'), value: 0 },
])
const statusOptions = computed<SelectOption[]>(() => [
  { label: t('common.enabled'), value: 1 },
  { label: t('common.disabled'), value: 0 },
])
const accessOptions = computed<SelectOption[]>(() => [
  { label: t('menuPage.accessAuthorized'), value: 0 },
  { label: t('menuPage.accessPublic'), value: 1, disabled: systemManaged.value },
])
const routeOptions = computed(() => {
  const term = draft.routePath.trim().toLowerCase()
  return pagePaths
    .filter((path) => !term || path.toLowerCase().includes(term))
    .map((path) => ({ label: path, value: path }))
})
const routePending = computed(() => {
  const route = draft.routePath.trim()
  return draft.menuType === 2 && Boolean(route) && !pageModuleMap.has(route)
})

function menuLabel(menu: SysMenu): string {
  return menuDisplayName(menu)
}

function toTreeOptions(options: MenuOption[]): TreeSelectOption[] {
  return options.map(({ label: optionLabel, value, disabled, children }) => ({
    key: value,
    value,
    label: optionLabel,
    disabled,
    children: children ? toTreeOptions(children) : undefined,
  }))
}

const parentOptions = computed<TreeSelectOption[]>(() => [
  { key: 0, value: 0, label: t('menuPage.root'), disabled: draft.menuType === 3 },
  ...toTreeOptions(buildParentOptions(props.tree, original.value?.id ?? null, menuLabel, draft.menuType ?? 1)),
])

function locked(field: keyof MenuDraft): boolean {
  return isBuiltinLockedField(original.value, field)
}

function validateMissingParent(): boolean {
  const parent = draft.parentId ? findMenu(props.tree, draft.parentId) : undefined
  return !parentAccepts(draft.menuType, parent)
}

const errors = computed(() => {
  if (!attempted.value) return {}
  const result: Partial<Record<keyof MenuDraft, MessageKey>> = validateMenuDraft(draft, props.tree)
  if (!result.parentId && validateMissingParent()) result.parentId = 'menu.parentInvalid'
  return result
})

const accessHint = computed(() => {
  if (systemManaged.value) return t('menuPage.systemPublicHint')
  return draft.isPublic === 1 ? t('menuPage.publicWarning') : t('menuPage.accessModeHint')
})

function feedback(field: keyof MenuDraft, hint?: string): string {
  const error = errors.value[field]
  return error ? t(error) : hint ?? ''
}

const title = computed(() => {
  if (original.value) return t('menuPage.edit')
  return props.target?.parentId ? t('menuPage.addChild') : t('menuPage.addRoot')
})

function close(): void {
  if (!submitting.value) emit('close')
}

async function save(): Promise<void> {
  const menu = original.value
  if (submitting.value) return
  attempted.value = true
  if (Object.keys(errors.value).length) return
  submitting.value = true
  try {
    if (!await ensureMutationAccess(menu ? 'menu:update' : 'menu:add')) return
    if (menu) {
      const payload = menuPayload(draft, menu)
      await updateMenuApi({ ...payload, id: menu.id })
      toast.success(t('menuPage.updateSuccess'))
    } else {
      await createMenuApi(menuPayload(draft))
      toast.success(t('menuPage.createSuccess'))
    }
    emit('close')
    emit('saved')
  } catch {
    // Keep the draft so the user can correct validation or uniqueness conflicts.
  } finally {
    submitting.value = false
  }
}

watch(() => props.target, (target) => {
  attempted.value = false
  if (!target) return
  if (target.menu) {
    const next = menuDraftFrom(target.menu)
    if (isSystemManagedDraft(next, props.tree)) next.isPublic = 0
    Object.assign(draft, next)
    return
  }
  const parent = target.parentId ? findMenu(props.tree, target.parentId) : undefined
  const type: MenuType = !parent ? 1 : parent.menuType === 1 ? 2 : 3
  Object.assign(draft, newMenuDraft(target.parentId, type))
}, { flush: 'post' })

watch(systemManaged, (managed) => {
  if (managed && draft.isPublic === 1) draft.isPublic = 0
})

/** 只在用户手动改类型时调用；回显草稿不会触发，避免清空已回显的路由 */
function changeType(type: MenuType | null): void {
  if (builtin.value || type === draft.menuType) return
  draft.menuType = type
  draft.routePath = ''
  if (type === 1) draft.permission = ''
  if (type !== 2 && type !== 4) draft.isPublic = 0
  if (type === null) return
  const parent = draft.parentId ? findMenu(props.tree, draft.parentId) : undefined
  if (!parentAccepts(type, parent)) draft.parentId = 0
}
</script>

<template>
  <NModal
    :show="Boolean(target)"
    preset="card"
    :title="title"
    :closable="!submitting"
    :mask-closable="!submitting"
    style="width: 560px; max-width: 92vw"
    @update:show="(value: boolean) => { if (!value) close() }"
  >
    <p v-if="builtin" role="alert" class="mb-3 rounded-lg bg-base-200 px-3 py-2 text-xs leading-relaxed opacity-80">
      {{ t('menuPage.builtinHint') }}
    </p>

    <NForm label-placement="top" @submit.prevent="save">
      <NFormItem
        :label="t('menuPage.parent')"
        :validation-status="errors.parentId ? 'error' : undefined"
        :feedback="feedback('parentId', draft.parentId ? undefined : t('menuPage.rootHint'))"
      >
        <NTreeSelect
          :value="draft.parentId || null"
          class="w-full"
          :options="parentOptions"
          clearable
          :disabled="submitting || locked('parentId')"
          :placeholder="t('menuPage.parentPlaceholder')"
          @update:value="(value: number | null) => { draft.parentId = value ?? 0 }"
        />
      </NFormItem>

      <div class="grid grid-cols-1 items-start gap-4 sm:grid-cols-2">
        <NFormItem
          :label="t('menuPage.type')"
          :validation-status="errors.menuType ? 'error' : undefined"
          :feedback="feedback('menuType')"
        >
          <NSelect
            :value="draft.menuType"
            :options="typeOptions"
            clearable
            :disabled="submitting || locked('menuType')"
            @update:value="changeType"
          />
        </NFormItem>
        <NFormItem
          :label="t('menuPage.name')"
          :validation-status="errors.menuName ? 'error' : undefined"
          :feedback="feedback('menuName')"
        >
          <NInput
            v-model:value="draft.menuName"
            maxlength="64"
            clearable
            :disabled="submitting"
            :placeholder="t('menuPage.namePlaceholder')"
          />
        </NFormItem>
      </div>

      <NFormItem
        :label="t('menuPage.nameEn')"
        :validation-status="errors.menuNameEn ? 'error' : undefined"
        :feedback="feedback('menuNameEn', t('menuPage.nameEnHint'))"
      >
        <NInput
          v-model:value="draft.menuNameEn"
          maxlength="64"
          clearable
          :disabled="submitting"
          :placeholder="t('menuPage.nameEnPlaceholder')"
        />
      </NFormItem>

      <NFormItem
        :label="t('menuPage.i18nKey')"
        :validation-status="errors.i18nKey ? 'error' : undefined"
        :feedback="feedback('i18nKey', t('menuPage.i18nHint'))"
      >
        <NInput
          v-model:value="draft.i18nKey"
          maxlength="64"
          clearable
          :disabled="submitting"
          :placeholder="t('menuPage.i18nPlaceholder')"
        />
      </NFormItem>

      <div v-if="draft.menuType === 2" class="grid grid-cols-1 items-start gap-4 sm:grid-cols-2">
        <NFormItem
          :label="t('menuPage.route')"
          :validation-status="errors.routePath ? 'error' : undefined"
          :feedback="feedback('routePath', routePending ? t('menuPage.routePending') : t('menuPage.routeHint'))"
        >
          <NAutoComplete
            v-model:value="draft.routePath"
            clearable
            :options="routeOptions"
            :disabled="submitting || locked('routePath')"
            :placeholder="t('menuPage.routePlaceholder')"
          />
        </NFormItem>
        <NFormItem
          :label="t('menuPage.permission')"
          :validation-status="errors.permission ? 'error' : undefined"
          :feedback="feedback('permission', t('menuPage.permissionHint'))"
        >
          <NInput
            v-model:value="draft.permission"
            maxlength="64"
            clearable
            :disabled="submitting || locked('permission')"
            :placeholder="t('menuPage.permissionPlaceholder')"
          />
        </NFormItem>
      </div>

      <div v-else-if="draft.menuType === 3">
        <NFormItem
          :label="t('menuPage.permission')"
          :validation-status="errors.permission ? 'error' : undefined"
          :feedback="feedback('permission', t('menuPage.permissionHint'))"
        >
          <NInput
            v-model:value="draft.permission"
            maxlength="64"
            clearable
            :disabled="submitting || locked('permission')"
            :placeholder="t('menuPage.permissionPlaceholder')"
          />
        </NFormItem>
      </div>

      <div v-else-if="draft.menuType === 4">
        <NFormItem
          :label="t('menuPage.externalAddress')"
          :validation-status="errors.routePath ? 'error' : undefined"
          :feedback="feedback('routePath', t('menuPage.externalHint'))"
        >
          <NInput
            v-model:value="draft.routePath"
            maxlength="255"
            clearable
            :disabled="submitting || locked('routePath')"
            :placeholder="t('menuPage.externalPlaceholder')"
          />
        </NFormItem>
        <NFormItem
          :label="t('menuPage.permission')"
          :validation-status="errors.permission ? 'error' : undefined"
          :feedback="feedback('permission', t('menuPage.permissionHint'))"
        >
          <NInput
            v-model:value="draft.permission"
            maxlength="64"
            clearable
            :disabled="submitting || locked('permission')"
            :placeholder="t('menuPage.permissionPlaceholder')"
          />
        </NFormItem>
      </div>

      <NFormItem
        v-if="draft.menuType === 2 || draft.menuType === 4"
        :label="t('menuPage.accessMode')"
        :validation-status="errors.isPublic ? 'error' : undefined"
        :feedback="feedback('isPublic', accessHint)"
      >
        <NRadioGroup v-model:value="draft.isPublic" :disabled="submitting">
          <NRadio
            v-for="option in accessOptions"
            :key="option.value"
            :value="option.value"
            :disabled="Boolean(option.disabled) || (systemManaged && option.value === 1)"
          >
            {{ option.label }}
          </NRadio>
        </NRadioGroup>
      </NFormItem>

      <div class="grid grid-cols-1 items-start gap-4 sm:grid-cols-2">
        <NFormItem
          :label="t('menuPage.icon')"
          :validation-status="errors.icon ? 'error' : undefined"
          :feedback="feedback('icon', t('menuPage.iconHint'))"
        >
          <IconPicker v-model:value="draft.icon" :disabled="submitting" />
        </NFormItem>
        <NFormItem
          :label="t('menuPage.sort')"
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
      </div>

      <div class="grid grid-cols-1 items-start gap-4 sm:grid-cols-2">
        <NFormItem
          :label="t('menuPage.visible')"
          :feedback="t('menuPage.visibleHint')"
        >
          <NRadioGroup v-model:value="draft.visible" :disabled="submitting">
            <NRadio v-for="option in visibleOptions" :key="option.value" :value="option.value">
              {{ option.label }}
            </NRadio>
          </NRadioGroup>
        </NFormItem>
        <NFormItem
          :label="t('menuPage.status')"
          :feedback="t('menuPage.statusHint')"
        >
          <NRadioGroup v-model:value="draft.status" :disabled="submitting">
            <NRadio v-for="option in statusOptions" :key="option.value" :value="option.value">
              {{ option.label }}
            </NRadio>
          </NRadioGroup>
        </NFormItem>
      </div>
    </NForm>

    <template #footer>
      <div class="flex flex-wrap justify-end gap-2">
        <NButton :disabled="submitting" @click="close">
          <template #icon><X :size="16" /></template>
          {{ t('common.cancel') }}
        </NButton>
        <NButton
          v-permission="original ? 'menu:update' : 'menu:add'"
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
