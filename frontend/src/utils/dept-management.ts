import type { DeptDraft, DeptUpdate, SysDept } from '../api/dept'
import type { MessageKey } from '../i18n'

const DEPT_CODE_PATTERN = /^[A-Za-z0-9][A-Za-z0-9_-]{0,63}$/

export interface DeptTreeOption {
  key: number
  value: number
  label: string
  disabled?: boolean
  children?: DeptTreeOption[]
}

export function newDeptDraft(parentId = 0): DeptDraft {
  return { parentId, deptCode: '', deptName: '', deptNameEn: '', sortOrder: 0, status: 1, remark: '' }
}

export function deptDraftFrom(dept: SysDept): DeptDraft {
  return {
    parentId: dept.parentId,
    deptCode: dept.deptCode,
    deptName: dept.deptName,
    deptNameEn: dept.deptNameEn ?? '',
    sortOrder: dept.sortOrder,
    status: dept.status === 0 ? 0 : 1,
    remark: dept.remark ?? '',
  }
}

export function deptPayload(draft: DeptDraft, original: SysDept): DeptUpdate
export function deptPayload(draft: DeptDraft): DeptDraft
export function deptPayload(draft: DeptDraft, original?: SysDept): DeptDraft | DeptUpdate {
  const payload: DeptDraft = {
    parentId: draft.parentId,
    deptCode: draft.deptCode.trim(),
    deptName: draft.deptName.trim(),
    deptNameEn: draft.deptNameEn.trim(),
    sortOrder: draft.sortOrder,
    status: draft.parentId === 0 ? 1 : draft.status,
    remark: draft.remark.trim(),
  }
  return original ? { ...payload, id: original.id, version: original.version } : payload
}

export function deptDisplayName(dept: { deptName?: string | null; deptNameEn?: string | null }, locale = 'zh-CN'): string {
  return locale === 'en-US' ? dept.deptNameEn?.trim() || dept.deptName || '' : dept.deptName || ''
}

function compareDept(a: SysDept, b: SysDept): number {
  return (a.sortOrder ?? 0) - (b.sortOrder ?? 0) || (a.id ?? 0) - (b.id ?? 0)
}

function sortDeptBranch(nodes: SysDept[]): SysDept[] {
  return nodes
    .map(dept => ({
      ...dept,
      children: dept.children?.length ? sortDeptBranch(dept.children) : undefined,
    }))
    .sort(compareDept)
}

/** 支持后端树接口返回的嵌套结构与选项接口返回的扁平列表 */
export function buildDeptTree(depts: SysDept[]): SysDept[] {
  if (!depts.length) return []
  if (depts.some(dept => dept.children?.length)) return sortDeptBranch(depts)
  const nodes: SysDept[] = depts.map(dept => ({ ...dept, children: undefined }))
  const index = new Map(nodes.map(dept => [dept.id, dept]))
  const roots: SysDept[] = []
  for (const node of nodes) {
    const parent = node.parentId === 0 ? undefined : index.get(node.parentId)
    if (!parent || parent === node) {
      roots.push(node)
      continue
    }
    if (!parent.children) parent.children = []
    parent.children.push(node)
  }
  return sortDeptBranch(roots)
}

export function findDept(tree: SysDept[], id: number): SysDept | undefined {
  for (const dept of tree) {
    if (dept.id === id) return dept
    if (dept.children?.length) {
      const hit = findDept(dept.children, id)
      if (hit) return hit
    }
  }
  return undefined
}

export function collectSubtreeIds(dept: SysDept): Set<number> {
  const ids = new Set<number>()
  const walk = (node: SysDept): void => {
    ids.add(node.id)
    node.children?.forEach(walk)
  }
  walk(dept)
  return ids
}

function flattenDeptTree(tree: SysDept[]): SysDept[] {
  const result: SysDept[] = []
  const walk = (nodes: SysDept[]): void => {
    for (const node of nodes) {
      result.push(node)
      if (node.children?.length) walk(node.children)
    }
  }
  walk(tree)
  return result
}

export function deptCodeTaken(tree: SysDept[], code: string, excludeId?: number | null): boolean {
  const normalized = code.trim().toLowerCase()
  if (!normalized) return false
  return flattenDeptTree(tree).some(dept =>
    dept.id !== excludeId && dept.deptCode.trim().toLowerCase() === normalized)
}

export function validateDeptDraft(
  draft: DeptDraft,
  tree: SysDept[] = [],
  original?: SysDept | null,
): Partial<Record<keyof DeptDraft, MessageKey>> {
  const errors: Partial<Record<keyof DeptDraft, MessageKey>> = {}
  const code = draft.deptCode
  if (!DEPT_CODE_PATTERN.test(code)) {
    errors.deptCode = 'dept.codeInvalid'
  } else if (tree.length && deptCodeTaken(tree, code, original?.id ?? null)) {
    errors.deptCode = 'dept.codeExists'
  }
  const name = draft.deptName.trim()
  if (!name || name.length > 64) errors.deptName = 'dept.nameInvalid'
  if (draft.deptNameEn.trim().length > 64) errors.deptNameEn = 'dept.nameEnInvalid'

  const parentId = draft.parentId
  if (!Number.isInteger(parentId) || parentId < 0) {
    errors.parentId = 'dept.parentInvalid'
  } else if (tree.length && parentId !== 0) {
    const parent = findDept(tree, parentId)
    if (!parent) {
      errors.parentId = 'dept.parentInvalid'
    } else {
      const originalSubtree = original
        ? collectSubtreeIds(findDept(tree, original.id) ?? original)
        : new Set<number>()
      if (original && (parent.id === original.id || originalSubtree.has(parent.id))) {
        errors.parentId = 'dept.parentCycle'
      } else if (parent.status !== 1 && !(original && parent.id === original.parentId)) {
        errors.parentId = 'dept.parentDisabled'
      }
    }
  }

  if (draft.status !== 0 && draft.status !== 1) {
    errors.status = 'dept.statusInvalid'
  } else if (draft.parentId === 0 && draft.status === 0) {
    errors.status = 'dept.rootDisableForbidden'
  }
  if (!Number.isInteger(draft.sortOrder) || draft.sortOrder < 0 || draft.sortOrder > 9999) {
    errors.sortOrder = 'dept.sortInvalid'
  }
  if ((draft.remark?.length ?? 0) > 255) errors.remark = 'dept.remarkInvalid'
  return errors
}

export function buildDeptParentOptions(tree: SysDept[], excludeId?: number | null, locale = 'zh-CN'): DeptTreeOption[] {
  const excluded = new Set<number>()
  if (excludeId !== null && excludeId !== undefined) {
    const target = findDept(tree, excludeId)
    if (target) {
      for (const id of collectSubtreeIds(target)) excluded.add(id)
    } else {
      excluded.add(excludeId)
    }
  }
  const mapNodes = (nodes: SysDept[]): DeptTreeOption[] => [...nodes]
    .sort(compareDept)
    .filter(node => !excluded.has(node.id))
    .map(node => {
      const children = node.children?.length ? mapNodes(node.children) : undefined
      const option: DeptTreeOption = {
        key: node.id,
        value: node.id,
        label: deptDisplayName(node, locale),
        ...(node.status !== 1 ? { disabled: true } : {}),
      }
      if (children?.length) option.children = children
      return option
    })
  return mapNodes(tree)
}

function buildUserDeptOptions(tree: SysDept[], currentDeptId: number | null, selectableAll: boolean, locale: string): DeptTreeOption[] {
  const mapNodes = (nodes: SysDept[]): DeptTreeOption[] => [...nodes].sort(compareDept).map(node => {
    const children = node.children?.length ? mapNodes(node.children) : undefined
    const option: DeptTreeOption = { key: node.id, value: node.id, label: deptDisplayName(node, locale) }
    if (!selectableAll && node.status !== 1 && node.id !== currentDeptId) option.disabled = true
    if (children?.length) option.children = children
    return option
  })
  return mapNodes(tree)
}

export function buildDeptSelectOptions(tree: SysDept[], currentDeptId: number | null = null, locale = 'zh-CN'): DeptTreeOption[] {
  return buildUserDeptOptions(tree, currentDeptId, false, locale)
}

export function buildDeptFilterOptions(tree: SysDept[], locale = 'zh-CN'): DeptTreeOption[] {
  return buildUserDeptOptions(tree, null, true, locale)
}

export function isRootDept(dept: Pick<SysDept, 'parentId'>): boolean {
  return dept.parentId === 0
}

export function canDeleteDept(dept: Pick<SysDept, 'parentId' | 'children'>): boolean {
  return !isRootDept(dept) && !(dept.children && dept.children.length > 0)
}
