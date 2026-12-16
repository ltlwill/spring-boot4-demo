import assert from 'node:assert/strict'
import { test } from 'node:test'
import { readFileSync } from 'node:fs'
import { registerHooks, stripTypeScriptTypes } from 'node:module'
import { compileScript, parse } from 'vue/compiler-sfc'

registerHooks({
  load(url, context, nextLoad) {
    if (!url.endsWith('.vue')) return nextLoad(url, context)
    const { descriptor } = parse(readFileSync(new URL(url), 'utf8'), { filename: url })
    const { content } = compileScript(descriptor, {
      id: url, inlineTemplate: true, templateOptions: { compilerOptions: { hoistStatic: false } },
    })
    return { format: 'module', source: stripTypeScriptTypes(content), shortCircuit: true }
  },
})

const policy = await import('../src/utils/menu-management.ts')

const tree = [{
  id: 2, parentId: 0, menuName: 'System', menuType: 1, i18nKey: 'menu.system', sortOrder: 0, visible: 1, status: 1, builtin: 1,
  children: [
    {
      id: 3, parentId: 2, menuName: 'Users', menuType: 2, routePath: 'system/user', permission: 'user:list', sortOrder: 0, visible: 1, status: 1, builtin: 1,
      children: [
        { id: 5, parentId: 3, menuName: 'Edit users', menuType: 3, permission: 'user:update', sortOrder: 1, visible: 1, status: 1, builtin: 1 },
        { id: 6, parentId: 3, menuName: 'Delete users', menuType: 3, permission: 'user:delete', sortOrder: 2, visible: 1, status: 0, builtin: 1 },
      ],
    },
    {
      id: 8, parentId: 2, menuName: 'Roles', menuType: 2, routePath: 'system/role', permission: 'role:list', sortOrder: 1, visible: 1, status: 1, builtin: 1,
      children: [
        { id: 12, parentId: 8, menuName: 'Grant roles', menuType: 3, permission: 'role:grant', sortOrder: 1, visible: 0, status: 1, builtin: 1 },
      ],
    },
  ],
}]
const label = menu => menu.menuName

test('new drafts default by parent type and payload trims input', () => {
  assert.deepEqual(policy.newMenuDraft(), {
    parentId: 0, menuName: '', menuNameEn: '', i18nKey: '', menuType: 1, routePath: '', permission: '', icon: '', sortOrder: 0, visible: 1, status: 1, isPublic: 0,
  })
  assert.equal(policy.newMenuDraft(0, 3).menuType, 3)
  const menu = { id: 9, parentId: 2, menuName: 'Report', i18nKey: null, menuType: 2, routePath: 'system/report', permission: 'report:list', icon: null, sortOrder: 3, visible: 1, status: 1, builtin: 0, isPublic: 1 }
  assert.deepEqual(policy.menuDraftFrom(menu), {
    parentId: 2, menuName: 'Report', menuNameEn: '', i18nKey: '', menuType: 2, routePath: 'system/report', permission: 'report:list', icon: '', sortOrder: 3, visible: 1, status: 1, isPublic: 1,
  })
  assert.equal(policy.menuDraftFrom({ ...menu, isPublic: undefined }).isPublic, 0)
  assert.deepEqual(policy.menuPayload({ ...policy.menuDraftFrom(menu), menuName: ' Report ', menuNameEn: ' Reports ', remark: undefined }), {
    parentId: 2, menuName: 'Report', menuNameEn: 'Reports', i18nKey: '', menuType: 2, routePath: 'system/report', permission: 'report:list', icon: '', sortOrder: 3, visible: 1, status: 1, isPublic: 1,
  })
  assert.deepEqual(policy.menuPayload(policy.menuDraftFrom(menu), menu).id, 9)
  assert.equal(policy.menuPayload(policy.menuDraftFrom(menu)).isPublic, 1)
})

test('validation covers names, types, routes, permissions, i18n keys, icons and sort', () => {
  const base = policy.newMenuDraft(0, 2)
  base.menuName = 'Report'
  base.routePath = 'reports/overview'
  assert.deepEqual(policy.validateMenuDraft(base), {})
  for (const [field, value, key] of [
    ['menuName', '  ', 'menu.nameInvalid'],
    ['menuName', 'n'.repeat(65), 'menu.nameInvalid'],
    ['menuNameEn', 'n'.repeat(65), 'menu.nameEnInvalid'],
    ['menuType', 5, 'menu.typeInvalid'],
    ['parentId', -1, 'menu.parentInvalid'],
    ['i18nKey', '1bad key', 'menu.i18nInvalid'],
    ['icon', 'Bad Icon', 'menu.iconInvalid'],
    ['routePath', '', 'menu.routeRequired'],
    ['routePath', 'System/Report', 'menu.routeInvalid'],
    ['sortOrder', -1, 'menu.sortInvalid'],
    ['sortOrder', 1.5, 'menu.sortInvalid'],
    ['sortOrder', 10000, 'menu.sortInvalid'],
  ]) assert.equal(policy.validateMenuDraft({ ...base, [field]: value })[field], key, `${field}: ${value}`)
  const page = { ...base, permission: 'user:Delete' }
  assert.equal(policy.validateMenuDraft(page).permission, 'menu.permissionInvalid')
  assert.equal(policy.validateMenuDraft({ ...base, menuType: 1, routePath: 'system/report', permission: 'user:list' }).routePath, 'menu.routeForbidden')
  assert.equal(policy.validateMenuDraft({ ...base, menuType: 1, routePath: '', permission: 'user:list' }).permission, 'menu.permissionForbidden')
  assert.equal(policy.validateMenuDraft({ ...base, menuType: 3, routePath: '', permission: '' }).permission, 'menu.permissionRequired')
  assert.deepEqual(policy.validateMenuDraft({ ...base, menuName: 'n'.repeat(64), routePath: 'a-b/c9', permission: 'a-b:c9', i18nKey: 'menu.users', icon: 'shield-check', sortOrder: 9999 }), {})
  assert.equal(policy.validateMenuDraft({ ...base, isPublic: 2 }).isPublic, 'menu.accessInvalid')
  assert.equal(policy.validateMenuDraft({ ...base, isPublic: 1 }).isPublic, undefined)
  assert.equal(policy.validateMenuDraft({ ...base, menuType: 4, routePath: 'https://example.com', permission: '', isPublic: 1 }).isPublic, undefined)
  assert.equal(policy.validateMenuDraft({ ...base, menuType: 1, routePath: '', permission: '', isPublic: 1 }).isPublic, 'menu.publicForbidden')
  assert.equal(policy.validateMenuDraft({ ...base, menuType: 3, routePath: '', permission: 'user:add', isPublic: 1 }).isPublic, 'menu.publicForbidden')
  assert.equal(policy.validateMenuDraft({ ...base, routePath: 'system/report', isPublic: 1 }).isPublic, 'menu.systemPublicForbidden')
  assert.equal(policy.validateMenuDraft({ ...base, parentId: 2, routePath: 'reports/custom', isPublic: 1 }).isPublic, 'menu.systemPublicForbidden')
  assert.equal(policy.validateMenuDraft({ ...base, parentId: 2, routePath: 'reports/custom', isPublic: 1 }, tree).isPublic, 'menu.systemPublicForbidden')
  assert.equal(policy.validateMenuDraft({ ...base, parentId: 3, routePath: 'reports/nested', isPublic: 1 }, tree).isPublic, 'menu.systemPublicForbidden')
  assert.equal(policy.validateMenuDraft({ ...base, parentId: 8, routePath: 'reports/nested', isPublic: 1 }, tree).isPublic, 'menu.systemPublicForbidden')
  assert.equal(policy.validateMenuDraft({ ...base, i18nKey: 'menu.system', routePath: 'reports/custom', isPublic: 1 }).isPublic, 'menu.systemPublicForbidden')
  assert.equal(policy.validateMenuDraft({ ...base, parentId: 2, menuType: 4, routePath: 'https://example.com/portal', permission: '', isPublic: 1 }, tree).isPublic, 'menu.systemPublicForbidden')
  const customTree = [{ id: 20, parentId: 0, menuName: 'Portal', menuType: 1, sortOrder: 0, visible: 1, status: 1, builtin: 0, children: [] }]
  assert.equal(policy.validateMenuDraft({ ...base, parentId: 20, routePath: 'reports/custom', isPublic: 1 }, customTree).isPublic, undefined)
})

test('built-in menus lock structural fields while custom menus stay free', () => {
  const builtin = tree[0]
  assert.equal(policy.isBuiltinLockedField(builtin, 'parentId'), true)
  assert.equal(policy.isBuiltinLockedField(builtin, 'menuType'), true)
  assert.equal(policy.isBuiltinLockedField(builtin, 'routePath'), true)
  assert.equal(policy.isBuiltinLockedField(builtin, 'permission'), true)
  assert.equal(policy.isBuiltinLockedField(builtin, 'menuName'), false)
  assert.equal(policy.isBuiltinLockedField(builtin, 'isPublic'), false)
  assert.equal(policy.isBuiltinLockedField({ ...builtin, builtin: 0 }, 'routePath'), false)
  assert.equal(policy.isBuiltinLockedField(null, 'routePath'), false)
})

test('parent acceptance follows the directory → page → button hierarchy', () => {
  assert.equal(policy.parentAccepts(1, undefined), true)
  assert.equal(policy.parentAccepts(2, undefined), true)
  assert.equal(policy.parentAccepts(3, undefined), false)
  assert.equal(policy.parentAccepts(2, tree[0]), true)
  assert.equal(policy.parentAccepts(2, tree[0].children[0]), false)
  assert.equal(policy.parentAccepts(3, tree[0].children[0]), true)
  assert.equal(policy.parentAccepts(3, tree[0]), false)
})

test('filtering keeps matching descendants and their ancestors', () => {
  const found = policy.filterMenuTree(tree, 'delete')
  assert.deepEqual(found.map(node => node.id), [2])
  assert.deepEqual(found[0].children.map(node => node.id), [3])
  assert.deepEqual(found[0].children[0].children.map(node => node.id), [6])
  assert.deepEqual(policy.filterMenuTree(tree, '', 3).map(node => node.id), [2])
  assert.deepEqual(policy.filterMenuTree(tree, '', '', 0)[0].children[0].children.map(node => node.id), [6])
  assert.deepEqual(policy.filterMenuTree(tree, 'user:list').map(node => node.id), [2])
  assert.deepEqual(policy.filterMenuTree(tree, 'missing'), [])
  assert.equal(policy.filterMenuTree(tree, '')[0].children[0].children[0].children, undefined)
})

test('parent options exclude the edited subtree and disable incompatible levels', () => {
  const forPage = policy.buildParentOptions(tree, 3, label, 2)
  assert.deepEqual(forPage.map(option => option.value), [2])
  assert.deepEqual(forPage[0].children.map(option => option.value), [8])
  assert.equal(forPage[0].disabled, false)
  const forButton = policy.buildParentOptions(tree, null, label, 3)
  assert.deepEqual(forButton.map(option => option.value), [2])
  assert.equal(forButton[0].disabled, true)
  assert.deepEqual(forButton[0].children.map(option => option.value), [3, 8])
  assert.equal(forButton[0].children[0].disabled, false)
  assert.deepEqual(policy.buildParentOptions(tree, 2, label, 1), [])
})

test('public menus are detected only for page and external nodes', () => {
  assert.equal(policy.isPublicMenu({ menuType: 2, isPublic: 1 }), true)
  assert.equal(policy.isPublicMenu({ menuType: 4, isPublic: 1 }), true)
  assert.equal(policy.isPublicMenu({ menuType: 1, isPublic: 1 }), false)
  assert.equal(policy.isPublicMenu({ menuType: 3, isPublic: 1 }), false)
  assert.equal(policy.isPublicMenu({ menuType: 2, isPublic: 0 }), false)
  const publicTree = [{ id: 20, parentId: 0, menuName: 'Portal', menuType: 1, sortOrder: 0, visible: 1, status: 1, builtin: 0, children: [
    { id: 21, parentId: 20, menuName: 'Public page', menuType: 2, routePath: 'reports/public', sortOrder: 0, visible: 1, status: 1, builtin: 0, isPublic: 1 },
  ] }]
  assert.deepEqual([...policy.publicMenuIds(publicTree)], [21])
  assert.deepEqual([...policy.publicMenuIds(tree)], [])
})

test('system management nodes are identified and misconfigured public flags stay ineffective', () => {
  assert.equal(policy.isSystemManagedRoute('system'), true)
  assert.equal(policy.isSystemManagedRoute('system/'), true)
  assert.equal(policy.isSystemManagedRoute('system/user'), true)
  assert.equal(policy.isSystemManagedRoute('reports/system'), false)
  assert.equal(policy.isSystemManagedRoute('system-other'), false)
  assert.equal(policy.isSystemManagedRoute(null), false)
  assert.equal(policy.isSystemManagedMenu({ id: 2, i18nKey: '', routePath: '' }), true)
  assert.equal(policy.isSystemManagedMenu({ id: 9, i18nKey: 'menu.system', routePath: '' }), true)
  assert.equal(policy.isSystemManagedMenu({ id: 9, i18nKey: '', routePath: 'system/report' }), true)
  assert.equal(policy.isSystemManagedMenu({ id: 9, i18nKey: 'menu.reports', routePath: 'reports/list' }), false)
  assert.equal(policy.isSystemManagedDraft({ parentId: 0, i18nKey: '', routePath: 'reports/list' }, tree), false)
  assert.equal(policy.isSystemManagedDraft({ parentId: 3, i18nKey: '', routePath: 'reports/list' }, tree), true)
  assert.deepEqual([...policy.systemManagedMenuIds(tree)].sort((a, b) => a - b), [2, 3, 5, 6, 8, 12])
  const misconfigured = structuredClone(tree)
  misconfigured[0].children[0].isPublic = 1
  misconfigured.push({ id: 20, parentId: 0, menuName: 'Portal', menuType: 1, sortOrder: 1, visible: 1, status: 1, builtin: 0, children: [
    { id: 21, parentId: 20, menuName: 'Public page', menuType: 2, routePath: 'reports/public', sortOrder: 0, visible: 1, status: 1, builtin: 0, isPublic: 1 },
  ] })
  assert.deepEqual([...policy.publicMenuIds(misconfigured)], [21])
})

test('selection is scoped to owned permissions with ancestor pruning', () => {
  assert.deepEqual([...policy.selectableMenuIds(tree, ['admin'], [])].sort((a, b) => a - b), [2, 3, 5, 6, 8, 12])
  assert.deepEqual([...policy.selectableMenuIds(tree, [], ['user:list', 'user:delete'])].sort((a, b) => a - b), [2, 3, 6])
  assert.deepEqual([...policy.selectableMenuIds(tree, [], ['user:delete'])].sort((a, b) => a - b), [2])
  assert.deepEqual([...policy.selectableMenuIds(tree, [], ['role:grant'])].sort((a, b) => a - b), [2])
})

test('public menus stay visible as ancestors but are not manually selectable', () => {
  const publicTree = [{ id: 20, parentId: 0, menuName: 'Portal', menuType: 1, sortOrder: 0, visible: 1, status: 1, builtin: 0, children: [
    { id: 21, parentId: 20, menuName: 'Public page', menuType: 2, routePath: 'reports/public', sortOrder: 0, visible: 1, status: 1, builtin: 0, isPublic: 1, children: [
      { id: 22, parentId: 21, menuName: 'Export', menuType: 3, permission: 'report:export', sortOrder: 0, visible: 1, status: 1, builtin: 0 },
    ] },
  ] }]
  assert.deepEqual([...policy.selectableMenuIds(publicTree, ['admin'], [])].sort((a, b) => a - b), [20, 22])
  assert.deepEqual([...policy.selectableMenuIds(publicTree, [], ['report:export'])].sort((a, b) => a - b), [20, 22])
  assert.deepEqual([...policy.selectableMenuIds(publicTree, [], [])].sort((a, b) => a - b), [20])
  assert.equal(policy.canGrantMenuSelection(publicTree, [20, 22], [], ['report:export']), true)
  assert.equal(policy.canGrantMenuSelection(publicTree, [21], [], []), false)
  const misconfigured = structuredClone(tree)
  misconfigured[0].children[0].isPublic = 1
  assert.deepEqual([...policy.selectableMenuIds(misconfigured, ['admin'], [])].sort((a, b) => a - b), [2, 3, 5, 6, 8, 12])
})

test('checking cascades to selectable descendants and ancestors; unchecking prunes empties', () => {
  const selectable = new Set([2, 3, 5, 6, 8, 12])
  assert.deepEqual(policy.toggleMenuSelection([], tree, 6, true, selectable), [2, 3, 6])
  assert.deepEqual(policy.toggleMenuSelection([2, 3, 6], tree, 6, false, selectable), [])
  assert.deepEqual(policy.toggleMenuSelection([2, 3, 6, 8, 12], tree, 3, false, selectable), [2, 8, 12])
  assert.deepEqual(policy.toggleMenuSelection([2, 3], tree, 3, true, selectable), [2, 3, 5, 6])
  assert.deepEqual(policy.toggleMenuSelection([], tree, 5, true, new Set([2, 3])), [])
  assert.deepEqual(policy.toggleMenuSelection([], tree, 6, true, new Set([2])), [])
})

test('selection summaries report chosen/total per subtree for tri-state display', () => {
  const all = new Set([2, 3, 5, 6, 8, 12])
  let summaries = policy.menuSelectionSummaries(tree, [], all)
  assert.deepEqual(summaries.get(2), { chosen: 0, total: 6 })
  assert.deepEqual(summaries.get(3), { chosen: 0, total: 3 })
  assert.deepEqual(summaries.get(8), { chosen: 0, total: 2 })
  assert.deepEqual(summaries.get(6), { chosen: 0, total: 1 })
  summaries = policy.menuSelectionSummaries(tree, [2, 3, 6], all)
  assert.deepEqual(summaries.get(2), { chosen: 3, total: 6 })
  assert.deepEqual(summaries.get(3), { chosen: 2, total: 3 })
  assert.deepEqual(summaries.get(6), { chosen: 1, total: 1 })
  const scoped = new Set([2, 3, 6])
  summaries = policy.menuSelectionSummaries(tree, [2, 3, 6], scoped)
  assert.deepEqual(summaries.get(2), { chosen: 3, total: 3 })
  assert.deepEqual(summaries.get(3), { chosen: 2, total: 2 })
  assert.deepEqual(summaries.get(8), { chosen: 0, total: 0 })
  assert.deepEqual(policy.menuSelectionSummaries(tree, [12], scoped).get(2), { chosen: 0, total: 3 })
})

test('grant codes and scope checks reject selections outside the actor scope', () => {
  assert.deepEqual(policy.menuPermissionCodes(tree, [2, 3, 6]), ['user:list', 'user:delete'])
  assert.deepEqual(policy.menuPermissionCodes(tree, [2]), [])
  assert.equal(policy.canGrantMenuSelection(tree, [2, 3, 6], ['admin'], []), true)
  assert.equal(policy.canGrantMenuSelection(tree, [2, 3, 6], [], ['user:list']), false)
  assert.equal(policy.canGrantMenuSelection(tree, [2, 3], [], ['user:list']), true)
  assert.equal(policy.canGrantMenuSelection(tree, [], [], []), true)
})

test('menu trail walks ancestors from the root down to the target menu', () => {
  assert.deepEqual(policy.menuTrail(tree, 8).map(menu => menu.id), [2, 8])
  assert.deepEqual(policy.menuTrail(tree, 6).map(menu => menu.id), [2, 3, 6])
  assert.deepEqual(policy.menuTrail(tree, 2).map(menu => menu.id), [2])
  assert.deepEqual(policy.menuTrail(tree, 999), [])
})

test('landing page detection follows granted page menus only', () => {
  const dashboard = { id: 1, parentId: 0, menuName: 'Home', menuType: 2, routePath: 'dashboard', sortOrder: 0, visible: 1, status: 1, builtin: 1 }
  const granted = [dashboard, ...tree]
  assert.equal(policy.hasMenuRoute(granted, 'dashboard'), true)
  assert.equal(policy.hasMenuRoute(tree, 'dashboard'), false)
  assert.equal(policy.firstMenuPath(granted), '/dashboard')
  assert.equal(policy.firstMenuPath(tree), '/system/user')
  const external = [{ id: 9, parentId: 0, menuName: 'Docs', menuType: 4, routePath: 'https://example.com', sortOrder: 0, visible: 1, status: 1, builtin: 0 }]
  assert.equal(policy.firstMenuPath(external), '/ext/9')
  assert.equal(policy.firstMenuPath([]), null)
  assert.equal(policy.hasMenuRoute([], 'dashboard'), false)
})

test('page menus resolve by route path regardless of leading and trailing slashes', () => {
  assert.equal(policy.findMenuByRoute(tree, '/system/user')?.id, 3)
  assert.equal(policy.findMenuByRoute(tree, 'system/user')?.id, 3)
  assert.equal(policy.findMenuByRoute(tree, '/system/user/')?.id, 3)
  assert.equal(policy.findMenuByRoute(tree, '/system/role')?.id, 8)
})

test('route lookup ignores button and external menus and unknown paths', () => {
  const external = [{ id: 9, parentId: 0, menuName: 'Docs', menuType: 4, routePath: 'https://example.com', sortOrder: 0, visible: 1, status: 1, builtin: 0 }]
  assert.equal(policy.findMenuByRoute(tree, '/system/user/update'), undefined)
  assert.equal(policy.findMenuByRoute(external, '/https://example.com'), undefined)
  assert.equal(policy.findMenuByRoute(tree, '/system/nope'), undefined)
  assert.equal(policy.findMenuByRoute([], '/system/user'), undefined)
})
