import type { MenuDraft, MenuPayload, MenuType, SysMenu } from '../api/menu'
import type { MessageKey } from '../i18n'

const ROUTE_PATTERN = /^[a-z][a-z0-9-]*(\/[a-z][a-z0-9-]*)*$/
const EXTERNAL_URL_PATTERN = /^https?:\/\/\S+$/
const PERMISSION_PATTERN = /^[a-z][a-z0-9-]*(:[a-z][a-z0-9-]*)+$/
const I18N_PATTERN = /^[a-z][a-zA-Z0-9._-]{0,63}$/
const ICON_PATTERN = /^[a-z][a-z0-9-]{0,31}$/
const SYSTEM_MENU_ROOT_ID = 2
const SYSTEM_MENU_KEY = 'menu.system'

export interface MenuOption {
  label: string
  value: number
  disabled?: boolean
  children?: MenuOption[]
}

export function newMenuDraft(parentId = 0, menuType: MenuType = 1): MenuDraft {
  return {
    parentId,
    menuName: '',
    menuNameEn: '',
    i18nKey: '',
    menuType,
    routePath: '',
    permission: '',
    icon: '',
    sortOrder: 0,
    visible: 1,
    status: 1,
    isPublic: 0,
  }
}

export function menuDraftFrom(menu: SysMenu): MenuDraft {
  return {
    parentId: menu.parentId,
    menuName: menu.menuName,
    menuNameEn: menu.menuNameEn ?? '',
    i18nKey: menu.i18nKey ?? '',
    menuType: menu.menuType,
    routePath: menu.routePath ?? '',
    permission: menu.permission ?? '',
    icon: menu.icon ?? '',
    sortOrder: menu.sortOrder,
    visible: menu.visible,
    status: menu.status,
    isPublic: menu.isPublic === 1 ? 1 : 0,
  }
}

export function menuPayload(draft: MenuDraft, original?: SysMenu): MenuPayload {
  return {
    ...(original ? { id: original.id } : {}),
    parentId: draft.parentId,
    menuName: draft.menuName.trim(),
    menuNameEn: draft.menuNameEn.trim(),
    i18nKey: draft.i18nKey.trim(),
    // 保存前已通过 validateMenuDraft，菜单类型必然已选择
    menuType: draft.menuType as MenuType,
    routePath: draft.routePath.trim(),
    permission: draft.permission.trim(),
    icon: draft.icon.trim(),
    sortOrder: draft.sortOrder,
    visible: draft.visible,
    status: draft.status,
    isPublic: draft.isPublic,
  }
}

export function validateMenuDraft(draft: MenuDraft, tree: SysMenu[] = []): Partial<Record<keyof MenuDraft, MessageKey>> {
  const errors: Partial<Record<keyof MenuDraft, MessageKey>> = {}
  const name = draft.menuName.trim()
  if (!name || name.length > 64) errors.menuName = 'menu.nameInvalid'
  if (draft.menuNameEn.trim().length > 64) errors.menuNameEn = 'menu.nameEnInvalid'
  if (draft.menuType !== 1 && draft.menuType !== 2 && draft.menuType !== 3 && draft.menuType !== 4) errors.menuType = 'menu.typeInvalid'
  if (draft.parentId < 0) errors.parentId = 'menu.parentInvalid'
  if (draft.i18nKey.trim() && !I18N_PATTERN.test(draft.i18nKey.trim())) errors.i18nKey = 'menu.i18nInvalid'
  if (draft.icon.trim() && !ICON_PATTERN.test(draft.icon.trim())) errors.icon = 'menu.iconInvalid'
  const route = draft.routePath.trim()
  if (draft.menuType === 2) {
    if (!route) errors.routePath = 'menu.routeRequired'
    else if (!ROUTE_PATTERN.test(route)) errors.routePath = 'menu.routeInvalid'
  } else if (draft.menuType === 4) {
    if (!route) errors.routePath = 'menu.urlRequired'
    else if (route.length > 255 || !EXTERNAL_URL_PATTERN.test(route)) errors.routePath = 'menu.urlInvalid'
  } else if (route) {
    errors.routePath = 'menu.routeForbidden'
  }
  const permission = draft.permission.trim()
  if (draft.menuType === 3) {
    if (!permission) errors.permission = 'menu.permissionRequired'
    else if (!PERMISSION_PATTERN.test(permission)) errors.permission = 'menu.permissionInvalid'
  } else if (draft.menuType === 1 && permission) {
    errors.permission = 'menu.permissionForbidden'
  } else if (permission && !PERMISSION_PATTERN.test(permission)) {
    errors.permission = 'menu.permissionInvalid'
  }
  if (!Number.isInteger(draft.sortOrder) || draft.sortOrder < 0 || draft.sortOrder > 9999) {
    errors.sortOrder = 'menu.sortInvalid'
  }
  if (draft.isPublic !== 0 && draft.isPublic !== 1) {
    errors.isPublic = 'menu.accessInvalid'
  } else if (draft.isPublic === 1 && draft.menuType !== 2 && draft.menuType !== 4) {
    errors.isPublic = 'menu.publicForbidden'
  } else if (draft.isPublic === 1 && isSystemManagedDraft(draft, tree)) {
    errors.isPublic = 'menu.systemPublicForbidden'
  }
  return errors
}

export function isSystemManagedRoute(routePath?: string | null): boolean {
  const route = routePath?.trim()
  return route === 'system' || Boolean(route?.startsWith('system/'))
}

export function isSystemManagedMenu(menu: Pick<SysMenu, 'id' | 'i18nKey' | 'routePath'>): boolean {
  return menu.id === SYSTEM_MENU_ROOT_ID
    || menu.i18nKey === SYSTEM_MENU_KEY
    || isSystemManagedRoute(menu.routePath)
}

export function systemManagedMenuIds(tree: SysMenu[]): Set<number> {
  const ids = new Set<number>()
  const walk = (nodes: SysMenu[], inherited: boolean): void => {
    for (const node of nodes) {
      const managed = inherited || isSystemManagedMenu(node)
      if (managed) ids.add(node.id)
      walk(node.children ?? [], managed)
    }
  }
  walk(tree, false)
  return ids
}

export function isSystemManagedDraft(
  draft: Pick<MenuDraft, 'parentId' | 'i18nKey' | 'routePath'>,
  tree: SysMenu[] = [],
): boolean {
  if (isSystemManagedMenu({ id: 0, i18nKey: draft.i18nKey.trim(), routePath: draft.routePath.trim() })) return true
  if (draft.parentId === SYSTEM_MENU_ROOT_ID) return true
  return draft.parentId > 0 && systemManagedMenuIds(tree).has(draft.parentId)
}

export function isPublicMenu(menu: Pick<SysMenu, 'menuType' | 'isPublic'>): boolean {
  return menu.isPublic === 1 && (menu.menuType === 2 || menu.menuType === 4)
}

export function publicMenuIds(tree: SysMenu[]): Set<number> {
  const systemManaged = systemManagedMenuIds(tree)
  return new Set(flattenMenus(tree)
    .filter(menu => isPublicMenu(menu) && !systemManaged.has(menu.id))
    .map(menu => menu.id))
}

/** 内置菜单只允许改名、改图标、改排序和显隐状态 */
export function isBuiltinLockedField(menu: SysMenu | null, field: keyof MenuDraft): boolean {
  if (!menu || menu.builtin !== 1) return false
  return field === 'parentId' || field === 'menuType' || field === 'routePath' || field === 'permission'
}

export function parentAccepts(type: MenuType | null, parent: SysMenu | undefined): boolean {
  if (type === null) return false
  if (!parent) return type !== 3
  if (type === 3) return parent.menuType === 2
  if (type === 2 || type === 4) return parent.menuType === 1
  return parent.menuType === 1
}

export function flattenMenus(tree: SysMenu[]): SysMenu[] {
  return tree.flatMap(node => [node, ...flattenMenus(node.children ?? [])])
}

/** 用户菜单树中是否授予了某个页面路由（菜单即权限，含首页这类静态页面路由） */
export function hasMenuRoute(tree: SysMenu[], routePath: string): boolean {
  return flattenMenus(tree).some(menu => menu.menuType === 2 && menu.routePath === routePath)
}

/** 按页面路由查菜单（忽略首尾斜杠），只匹配页面菜单，供页面标题图标等复用菜单配置 */
export function findMenuByRoute(tree: SysMenu[], path: string): SysMenu | undefined {
  const route = path.replace(/^\/+|\/+$/g, '')
  if (!route) return undefined
  return flattenMenus(tree).find(menu => menu.menuType === 2 && menu.routePath === route)
}

/** 菜单树中第一个可落地的地址（页面菜单或外链菜单），没有可用菜单时返回 null */
export function firstMenuPath(tree: SysMenu[]): string | null {
  for (const menu of flattenMenus(tree)) {
    if (!menu.routePath) continue
    if (menu.menuType === 2) return `/${menu.routePath}`
    if (menu.menuType === 4) return `/ext/${menu.id}`
  }
  return null
}

export function findMenu(tree: SysMenu[], id: number): SysMenu | undefined {
  for (const node of tree) {
    if (node.id === id) return node
    const found = findMenu(node.children ?? [], id)
    if (found) return found
  }
  return undefined
}

export function menuParentMap(tree: SysMenu[], parentId = 0, map = new Map<number, number>()): Map<number, number> {
  for (const node of tree) {
    map.set(node.id, parentId)
    menuParentMap(node.children ?? [], node.id, map)
  }
  return map
}

/** 从根到目标菜单的祖先链，用于面包屑；找不到时返回空数组 */
export function menuTrail(tree: SysMenu[], id: number): SysMenu[] {
  const parents = menuParentMap(tree)
  const chain: SysMenu[] = []
  const seen = new Set<number>()
  let current = findMenu(tree, id)
  while (current && !seen.has(current.id)) {
    chain.unshift(current)
    seen.add(current.id)
    const parentId = parents.get(current.id) ?? 0
    current = parentId ? findMenu(tree, parentId) : undefined
  }
  return chain
}

export function filterMenuTree(
  tree: SysMenu[],
  keyword = '',
  type: '' | MenuType = '',
  status: '' | 0 | 1 = '',
): SysMenu[] {
  const term = keyword.trim().toLowerCase()
  const walk = (nodes: SysMenu[]): SysMenu[] => nodes.flatMap(node => {
    const children = walk(node.children ?? [])
    const matches = (!term
      || node.menuName.toLowerCase().includes(term)
      || (node.menuNameEn ?? '').toLowerCase().includes(term)
      || (node.routePath ?? '').toLowerCase().includes(term)
      || (node.permission ?? '').toLowerCase().includes(term))
      && (type === '' || node.menuType === type)
      && (status === '' || node.status === status)
    if (!matches && !children.length) return []
    return [{ ...node, children: children.length ? children : undefined }]
  })
  return walk(tree)
}

export function buildParentOptions(
  tree: SysMenu[],
  excludeId: number | null,
  labelOf: (menu: SysMenu) => string,
  childType: MenuType,
): MenuOption[] {
  const walk = (nodes: SysMenu[]): MenuOption[] => nodes.flatMap(node => {
    if (excludeId !== null && node.id === excludeId) return []
    if (node.menuType === 3 || node.menuType === 4) return []
    const children = walk(node.children ?? [])
    return [{
      label: labelOf(node),
      value: node.id,
      disabled: !parentAccepts(childType, node),
      children: children.length ? children : undefined,
    }]
  })
  return walk(tree)
}

export function selectableMenuIds(tree: SysMenu[], roles: string[], permissions: string[]): Set<number> {
  const admin = roles.includes('admin')
  const selectable = new Set<number>()
  const walk = (nodes: SysMenu[], ancestorAllowed: boolean, ancestorSystemManaged: boolean): void => {
    for (const node of nodes) {
      const systemManaged = ancestorSystemManaged || isSystemManagedMenu(node)
      const isPublic = !systemManaged && isPublicMenu(node)
      const own = admin || isPublic || !node.permission || permissions.includes(node.permission)
      const allowed = ancestorAllowed && own
      if (allowed && !isPublic) selectable.add(node.id)
      walk(node.children ?? [], allowed, systemManaged)
    }
  }
  walk(tree, true, false)
  return selectable
}

export function toggleMenuSelection(
  selected: number[],
  tree: SysMenu[],
  id: number,
  checked: boolean,
  selectable: Set<number>,
): number[] {
  const target = findMenu(tree, id)
  if (!target) return selected
  const parents = menuParentMap(tree)
  const result = new Set(selected)
  const subtree = [target.id, ...flattenMenus(target.children ?? []).map(menu => menu.id)]
  if (checked) {
    if (!selectable.has(id)) return selected
    for (const nodeId of subtree) {
      if (selectable.has(nodeId)) result.add(nodeId)
    }
    let cursor = parents.get(id)
    for (let guard = 0; cursor !== undefined && cursor !== 0 && guard < 64; guard++) {
      result.add(cursor)
      cursor = parents.get(cursor)
    }
  } else {
    for (const nodeId of subtree) result.delete(nodeId)
    let cursor = parents.get(id)
    for (let guard = 0; cursor !== undefined && cursor !== 0 && guard < 64; guard++) {
      const descendants = flattenMenus(findMenu(tree, cursor)?.children ?? []).map(menu => menu.id)
      if (descendants.some(nodeId => result.has(nodeId))) break
      result.delete(cursor)
      cursor = parents.get(cursor)
    }
  }
  return [...result].sort((left, right) => left - right)
}

export interface MenuSelectionSummary {
  chosen: number
  total: number
}

/** 统计每个节点子树内可选与已选项数，用于父级半选态和已选计数 */
export function menuSelectionSummaries(
  tree: SysMenu[],
  selected: Iterable<number>,
  selectable: Set<number>,
): Map<number, MenuSelectionSummary> {
  const chosenSet = new Set(selected)
  const map = new Map<number, MenuSelectionSummary>()
  const walk = (nodes: SysMenu[]): MenuSelectionSummary => {
    let chosen = 0
    let total = 0
    for (const node of nodes) {
      const own = selectable.has(node.id) ? 1 : 0
      const ownChosen = own && chosenSet.has(node.id) ? 1 : 0
      const child = walk(node.children ?? [])
      map.set(node.id, { chosen: ownChosen + child.chosen, total: own + child.total })
      chosen += ownChosen + child.chosen
      total += own + child.total
    }
    return { chosen, total }
  }
  walk(tree)
  return map
}

export function menuPermissionCodes(tree: SysMenu[], ids: number[]): string[] {
  const wanted = new Set(ids)
  return flattenMenus(tree)
    .filter(menu => wanted.has(menu.id) && menu.permission)
    .map(menu => menu.permission as string)
}

export function canGrantMenuSelection(
  tree: SysMenu[],
  ids: number[],
  roles: string[],
  permissions: string[],
): boolean {
  if (roles.includes('admin')) return true
  const selectable = selectableMenuIds(tree, roles, permissions)
  return ids.every(id => selectable.has(id))
}
