import type {
  DictItemDraft,
  DictItemUpdate,
  DictOption,
  DictTagType,
  DictTypeDraft,
  DictTypeUpdate,
  SysDictItem,
  SysDictType,
} from '../api/dict'
import type { MessageKey } from '../i18n'

export const DICT_CODE_PATTERN = /^[a-z][a-z0-9_]{0,63}$/
export const DICT_ITEM_VALUE_PATTERN = /^[A-Za-z0-9][A-Za-z0-9_.-]{0,63}$/
export const DICT_TAG_TYPES: readonly DictTagType[] = ['default', 'success', 'warning', 'error', 'info']
export const MAX_DICT_CODES_PER_REQUEST = 20

export interface DictTypeForm {
  dictCode: string
  dictName: string
  dictNameEn: string
  status: 0 | 1
  sortOrder: number
  remark: string
}

export interface DictItemForm {
  itemValue: string
  itemLabel: string
  itemLabelEn: string
  tagType: string
  status: 0 | 1
  sortOrder: number
}

export function isValidDictCode(code: string): boolean {
  return DICT_CODE_PATTERN.test(code)
}

export function isValidItemValue(value: string): boolean {
  return DICT_ITEM_VALUE_PATTERN.test(value)
}

export function validateDictCode(code: string): MessageKey | undefined {
  return isValidDictCode(code) ? undefined : 'dict.codeInvalid'
}

export function validateItemValue(value: string): MessageKey | undefined {
  return isValidItemValue(value) ? undefined : 'dict.valueInvalid'
}

/** 去除首尾空白、空值与重复编码，保持调用顺序（请求分片由 store 负责） */
export function normalizeDictCodes(codes: readonly string[]): string[] {
  const seen = new Set<string>()
  const result: string[] = []
  for (const raw of codes) {
    const code = raw.trim()
    if (!code || seen.has(code)) continue
    seen.add(code)
    result.push(code)
  }
  return result
}

export function resolveDictLabel(option: DictOption, locale: string): string {
  if (locale === 'en-US') return option.labelEn?.trim() || option.label
  return option.label
}

export function resolveTagType(tagType?: string | null): DictTagType {
  return DICT_TAG_TYPES.includes(tagType as DictTagType) ? (tagType as DictTagType) : 'default'
}

export function newDictTypeDraft(): DictTypeForm {
  return { dictCode: '', dictName: '', dictNameEn: '', status: 1, sortOrder: 0, remark: '' }
}

export function dictTypeDraftFrom(type: SysDictType): DictTypeForm {
  return {
    dictCode: type.dictCode,
    dictName: type.dictName,
    dictNameEn: type.dictNameEn ?? '',
    status: type.status,
    sortOrder: type.sortOrder,
    remark: type.remark ?? '',
  }
}

export function validateDictTypeDraft(draft: DictTypeForm): Partial<Record<keyof DictTypeForm, MessageKey>> {
  const errors: Partial<Record<keyof DictTypeForm, MessageKey>> = {}
  if (!draft.dictName.trim() || draft.dictName.trim().length > 64) errors.dictName = 'dict.nameInvalid'
  if (draft.dictNameEn.trim().length > 64) errors.dictNameEn = 'dict.nameEnInvalid'
  const codeError = validateDictCode(draft.dictCode)
  if (codeError) errors.dictCode = codeError
  if (draft.status !== 0 && draft.status !== 1) errors.status = 'dict.statusInvalid'
  if (!Number.isInteger(draft.sortOrder) || draft.sortOrder < 0 || draft.sortOrder > 9999) errors.sortOrder = 'dict.sortInvalid'
  if (draft.remark.length > 255) errors.remark = 'dict.remarkInvalid'
  return errors
}

export function dictTypePayload(draft: DictTypeForm): DictTypeDraft
export function dictTypePayload(draft: DictTypeForm, original: SysDictType): DictTypeUpdate
export function dictTypePayload(draft: DictTypeForm, original?: SysDictType): DictTypeDraft | DictTypeUpdate {
  return {
    ...(original ? { id: original.id } : {}),
    dictCode: original ? original.dictCode : draft.dictCode.trim(),
    dictName: draft.dictName.trim(),
    dictNameEn: draft.dictNameEn.trim(),
    status: draft.status,
    sortOrder: draft.sortOrder,
    remark: draft.remark.trim(),
  }
}

export function newDictItemDraft(): DictItemForm {
  return { itemValue: '', itemLabel: '', itemLabelEn: '', tagType: '', status: 1, sortOrder: 0 }
}

export function dictItemDraftFrom(item: SysDictItem): DictItemForm {
  return {
    itemValue: item.itemValue,
    itemLabel: item.itemLabel,
    itemLabelEn: item.itemLabelEn ?? '',
    tagType: item.tagType ?? '',
    status: item.status,
    sortOrder: item.sortOrder,
  }
}

export function validateDictItemDraft(draft: DictItemForm): Partial<Record<keyof DictItemForm, MessageKey>> {
  const errors: Partial<Record<keyof DictItemForm, MessageKey>> = {}
  if (!draft.itemLabel.trim() || draft.itemLabel.trim().length > 64) errors.itemLabel = 'dict.labelInvalid'
  if (draft.itemLabelEn.trim().length > 64) errors.itemLabelEn = 'dict.labelEnInvalid'
  const valueError = validateItemValue(draft.itemValue)
  if (valueError) errors.itemValue = valueError
  if (draft.tagType !== '' && !DICT_TAG_TYPES.includes(draft.tagType as DictTagType)) {
    errors.tagType = 'dict.tagTypeInvalid'
  }
  if (draft.status !== 0 && draft.status !== 1) errors.status = 'dict.statusInvalid'
  if (!Number.isInteger(draft.sortOrder) || draft.sortOrder < 0 || draft.sortOrder > 9999) errors.sortOrder = 'dict.sortInvalid'
  return errors
}

export function dictItemPayload(draft: DictItemForm): DictItemDraft
export function dictItemPayload(draft: DictItemForm, original: SysDictItem): DictItemUpdate
export function dictItemPayload(draft: DictItemForm, original?: SysDictItem): DictItemDraft | DictItemUpdate {
  return {
    ...(original ? { id: original.id } : {}),
    itemValue: draft.itemValue.trim(),
    itemLabel: draft.itemLabel.trim(),
    itemLabelEn: draft.itemLabelEn.trim(),
    tagType: draft.tagType === '' ? '' : (draft.tagType as DictTagType),
    status: draft.status,
    sortOrder: draft.sortOrder,
  }
}
