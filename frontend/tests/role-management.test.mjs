import assert from 'node:assert/strict'
import { test } from 'node:test'
import { readFileSync } from 'node:fs'
import { registerHooks, stripTypeScriptTypes } from 'node:module'
import { setImmediate as flushPromises } from 'node:timers/promises'
import { createRenderer, h, nextTick, ref, shallowRef } from 'vue'
import { compileScript, parse } from 'vue/compiler-sfc'
import { createPinia } from 'pinia'

// Compile the real dialogs; substitute only I/O and translated text, not their policies.
const mockModules = {
  '@/api/auth': 'export const getUserInfoApi = () => globalThis.dialogApi.readUserInfo(); export const loginApi = async () => ({}); export const logoutApi = async () => {};',
  '@/api/role': ['roleOptionsApi', 'getUserRolesApi', 'saveUserRolesApi', 'getRoleMenusApi', 'saveRoleMenusApi'].map(name => `export const ${name} = (...args) => globalThis.dialogApi.${name}(...args);`).join('\n'),
  '@/api/menu': 'export const menuGrantTreeApi = () => globalThis.dialogApi.grantTree(); export const menuTreeApi = async () => []; export const createMenuApi = async () => {}; export const updateMenuApi = async () => {}; export const deleteMenuApi = async () => {};',
  'vue-router': 'export const useRouter = () => globalThis.dialogRouter;',
  'vue-sonner': 'export const toast = { error: message => globalThis.dialogMessages.push(message), success: message => globalThis.dialogMessages.push(message) };',
  '@/i18n': 'export const t = key => key; export const hasMessage = () => false; export const i18n = { global: { locale: { value: "zh-CN" } } };',
}
registerHooks({
  resolve(specifier, context, nextResolve) {
    if (mockModules[specifier]) return { url: `data:text/javascript,${encodeURIComponent(mockModules[specifier])}`, shortCircuit: true }
    if (specifier === 'naive-ui') return { url: new URL('./naive-ui.mock.mjs', import.meta.url).href, shortCircuit: true }
    if (specifier.startsWith('@/')) return nextResolve(new URL(`../src/${specifier.slice(2)}.ts`, import.meta.url).href, context)
    return nextResolve(specifier, context)
  },
  load(url, context, nextLoad) {
    if (!url.endsWith('.vue')) return nextLoad(url, context)
    const { descriptor } = parse(readFileSync(new URL(url), 'utf8'), { filename: url })
    const { content } = compileScript(descriptor, {
      id: url, inlineTemplate: true, templateOptions: { compilerOptions: { hoistStatic: false } },
    })
    return { format: 'module', source: stripTypeScriptTypes(content), shortCircuit: true }
  },
})
globalThis.localStorage = { getItem: () => null, setItem() {}, removeItem() {} }
const { default: RolePermissionsDialog } = await import('../src/views/system/role/RolePermissionsDialog.vue')
const { default: UserRolesDialog } = await import('../src/views/system/user/UserRolesDialog.vue')
const { setupDirectives } = await import('../src/directives/permission.ts')

function hostNode(tag, text = '') {
  return {
    tag, text, tagName: tag.toUpperCase(), children: [], props: {}, style: {}, events: {}, parent: null,
    addEventListener(name, handler) { this.events[name] = handler },
    removeEventListener(name) { delete this.events[name] },
    showModal() { this.open = true }, close() { this.open = false },
  }
}
function remove(node) {
  if (node.parent) node.parent.children.splice(node.parent.children.indexOf(node), 1)
  node.parent = null
}
const renderer = createRenderer({
  createElement: tag => hostNode(tag),
  createText: text => hostNode('#text', text),
  createComment: text => hostNode('#comment', text),
  setText: (node, text) => { node.text = text },
  setElementText: (node, text) => { node.text = text; node.children = [] },
  parentNode: node => node.parent,
  nextSibling: node => node.parent?.children[node.parent.children.indexOf(node) + 1] ?? null,
  patchProp(node, key, _previous, value) {
    node.props[key] = value
    if (key === 'value') node._value = value
    if (!key.startsWith('on')) node[key] = value
  },
  insert(node, parent, anchor = null) {
    remove(node)
    parent.children.splice(anchor ? parent.children.indexOf(anchor) : parent.children.length, 0, node)
    node.parent = parent
  },
  remove,
})
function nodes(root, tag) {
  return [...(root.tag === tag ? [root] : []), ...root.children.flatMap(child => nodes(child, tag))]
}
async function settle() { await flushPromises(); await nextTick() }
const preventEvent = () => ({ preventDefault() {} })

// These policies are consumed by the forms, not a test-only model.
const policy = await import('../src/utils/role-management.ts')
const role = { id: 2, roleName: 'Editor', roleNameEn: 'Editor role', roleCode: 'editor', status: 1, sortOrder: 0, version: 7 }
const pageGrants = ['role:list', 'role:grant', 'user:list', 'user:assign-role']
const userInfo = (permissions = pageGrants, roles = ['editor']) => ({ loginId: 5, tokenValue: 'test-only', permissions, roles })

// menu id → permission: 3 user:list, 6 user:delete, 10 role:update, 12 role:grant
const grantTree = [{
  id: 2, parentId: 0, menuName: 'System', menuType: 1, sortOrder: 0, visible: 1, status: 1, builtin: 1,
  children: [
    {
      id: 3, parentId: 2, menuName: 'Users', menuType: 2, permission: 'user:list', sortOrder: 0, visible: 1, status: 1, builtin: 1,
      children: [
        { id: 5, parentId: 3, menuName: 'Edit users', menuType: 3, permission: 'user:update', sortOrder: 1, visible: 1, status: 1, builtin: 1 },
        { id: 6, parentId: 3, menuName: 'Delete users', menuType: 3, permission: 'user:delete', sortOrder: 2, visible: 1, status: 1, builtin: 1 },
      ],
    },
    {
      id: 8, parentId: 2, menuName: 'Roles', menuType: 2, permission: 'role:list', sortOrder: 1, visible: 1, status: 1, builtin: 1,
      children: [
        { id: 10, parentId: 8, menuName: 'Edit roles', menuType: 3, permission: 'role:update', sortOrder: 1, visible: 1, status: 1, builtin: 1 },
        { id: 12, parentId: 8, menuName: 'Grant roles', menuType: 3, permission: 'role:grant', sortOrder: 2, visible: 1, status: 1, builtin: 1 },
      ],
    },
  ],
}]

function withPublicTree() {
  const result = structuredClone(grantTree)
  result.push({
    id: 20, parentId: 0, menuName: 'Portal', menuType: 1, sortOrder: 1, visible: 1, status: 1, builtin: 0,
    children: [
      {
        id: 21, parentId: 20, menuName: 'Public reports', menuType: 2, routePath: 'reports/public', permission: 'report:public', sortOrder: 0, visible: 1, status: 1, builtin: 0, isPublic: 1,
        children: [
          { id: 22, parentId: 21, menuName: 'Export reports', menuType: 3, permission: 'report:export', sortOrder: 1, visible: 1, status: 1, builtin: 0 },
        ],
      },
    ],
  })
  return result
}

function mountDialog(t, kind = 'role', original = [6], actor = userInfo(), treeData = grantTree) {
  const reads = [], writes = [], redirects = [], messages = []
  const currentRoute = shallowRef({ fullPath: `/system/${kind}` })
  const api = {
    readUserInfo: async () => actor,
    grantTree: async () => { reads.push(['grantTree']); return treeData },
    getRoleMenusApi: async id => { reads.push(['menus', id]); return { menuIds: [...original], version: 7 } },
    saveRoleMenusApi: async (...args) => { writes.push(args) },
    roleOptionsApi: async () => { reads.push(['options']); return [role] },
    getUserRolesApi: async id => { reads.push(['roles', id]); return { roleIds: [2], version: 7 } },
    saveUserRolesApi: async (...args) => { writes.push(args) },
  }
  globalThis.dialogApi = api
  globalThis.dialogMessages = messages
  globalThis.dialogRouter = { currentRoute, replace: async path => { redirects.push(path) } }
  const target = ref(null)
  const mounted = ref(true)
  const root = hostNode('root')
  const app = renderer.createApp({
    setup: () => () => mounted.value ? h(kind === 'role' ? RolePermissionsDialog : UserRolesDialog, {
      [kind]: target.value, onClose: () => { target.value = null },
    }) : null,
  })
  app.use(createPinia())
  setupDirectives(app)
  app.mount(root)
  t.after(() => app.unmount())
  return {
    api, reads, writes, redirects, messages, target, mounted, currentRoute,
    open: async (id = 2) => { target.value = kind === 'role' ? { ...role, id } : { id, username: 'Test user' }; await settle() },
    all: tag => nodes(root, tag),
    submit: () => nodes(root, 'form')[0].props.onSubmit(preventEvent()),
    cancel: () => nodes(root, 'dialog')[0].props.onCancel(preventEvent()),
    toggle(id, checked) {
      const input = nodes(root, 'input').find(node => node.value === id)
      assert.ok(input, `rendered checkbox for menu ${id}`)
      const change = input.props.onChange ?? input.events.change
      assert.equal(typeof change, 'function', `checkbox ${id} is interactive`)
      input.checked = checked
      change({ target: input })
    },
  }
}

for (const kind of ['role', 'user']) {
  for (const invalidation of ['cancel', 'switch', 'unmount', 'route change']) {
    for (const response of ['granted', 'denied', 'failed']) {
      test(`${kind} dialog stops stale load after ${invalidation} (${response})`, async t => {
        const dialog = mountDialog(t, kind)
        let resolve, reject
        dialog.api.readUserInfo = () => new Promise((done, fail) => { resolve = done; reject = fail })
        await dialog.open()
        assert.deepEqual(dialog.reads, [], 'business reads must wait for authorization')
        if (invalidation === 'cancel') dialog.cancel()
        if (invalidation === 'switch') await dialog.open(3)
        if (invalidation === 'unmount') dialog.mounted.value = false
        if (invalidation === 'route change') dialog.currentRoute.value = { fullPath: '/elsewhere' }
        await nextTick()
        if (response === 'failed') reject(new Error('offline'))
        else resolve(userInfo(response === 'granted' ? pageGrants : []))
        await settle()
        const active = invalidation === 'switch'
        assert.deepEqual(dialog.reads, active && response === 'granted'
          ? (kind === 'role' ? [['grantTree'], ['menus', 3]] : [['options'], ['roles', 3]]) : [])
        assert.deepEqual(dialog.redirects, active && response !== 'granted' ? ['/403'] : [])
        assert.deepEqual(dialog.writes, [])
      })
    }
  }
}

test('out-of-scope original grants disable all grant controls with an explicit warning', async t => {
  const dialog = mountDialog(t)
  await dialog.open()
  assert.equal(dialog.all('fieldset')[0].props.disabled, true)
  assert.equal(dialog.all('button').find(node => node.props.type === 'submit').props.disabled, true)
  assert.equal(dialog.all('input').find(node => node.value === 6).props.disabled, true)
  assert.ok(dialog.all('p').some(node => node.props.role === 'alert' && node.text))
})

test('non-admin cannot clear out-of-scope original grants even through a direct submission', async t => {
  const dialog = mountDialog(t)
  await dialog.open()
  dialog.toggle(6, false)
  await nextTick()
  await dialog.submit()
  assert.deepEqual(dialog.writes, [])
  assert.ok(dialog.messages.includes('role.grantDenied'))
})

test('admin can clear a normal role with original permissions outside their explicit grants', async t => {
  const dialog = mountDialog(t, 'role', [6], userInfo(pageGrants, ['admin']))
  await dialog.open()
  assert.equal(dialog.all('fieldset')[0].props.disabled, false)
  assert.equal(dialog.all('button').find(node => node.props.type === 'submit').props.disabled, false)
  assert.equal(dialog.all('input').find(node => node.value === 6).props.disabled, false)
  dialog.toggle(6, false)
  await dialog.submit()
  assert.deepEqual(dialog.writes, [[2, { menuIds: [], version: 7 }]])
})

test('disabled menus cannot be selected through a forced change event', async t => {
  const dialog = mountDialog(t, 'role', [3])
  await dialog.open()
  assert.equal(dialog.all('fieldset')[0].props.disabled, false)
  dialog.toggle(6, true)
  await nextTick()
  assert.equal(dialog.all('input').find(node => node.value === 6).props.disabled, true)
  await dialog.submit()
  assert.deepEqual(dialog.writes, [[2, { menuIds: [3], version: 7 }]])
  assert.ok(!dialog.messages.includes('role.grantDenied'))
})

test('save refresh checks original grants even when the user has cleared the selection', async t => {
  const dialog = mountDialog(t, 'role', [6], userInfo([...pageGrants, 'user:delete']))
  await dialog.open()
  dialog.toggle(6, false)
  dialog.api.readUserInfo = async () => userInfo()
  await dialog.submit()
  assert.deepEqual(dialog.writes, [])
  assert.ok(dialog.messages.includes('role.grantDenied'))
  assert.equal(dialog.all('fieldset')[0].props.disabled, true)
})

test('save refresh also rejects newly selected grants revoked since opening', async t => {
  const dialog = mountDialog(t, 'role', [3], userInfo([...pageGrants, 'user:delete']))
  await dialog.open()
  dialog.toggle(6, true)
  dialog.api.readUserInfo = async () => userInfo()
  await dialog.submit()
  assert.deepEqual(dialog.writes, [])
  assert.ok(dialog.messages.includes('role.grantDenied'))
})

test('public menus render checked and disabled, and legacy public grants are dropped on save', async t => {
  const dialog = mountDialog(t, 'role', [20, 21, 22], userInfo([...pageGrants, 'report:public', 'report:export']), withPublicTree())
  await dialog.open()
  const pageInput = dialog.all('input').find(node => node.value === 21)
  assert.equal(pageInput.checked, true)
  assert.equal(pageInput.disabled, true)
  assert.equal(dialog.all('fieldset')[0].props.disabled, false)
  dialog.toggle(21, false)
  await nextTick()
  assert.equal(dialog.all('input').find(node => node.value === 21).checked, true)
  await dialog.submit()
  assert.deepEqual(dialog.writes, [[2, { menuIds: [20, 22], version: 7 }]])
  assert.ok(!dialog.messages.includes('role.grantDenied'))
})

test('legacy public-only grants do not block delegated managers who lack the public page permission', async t => {
  const dialog = mountDialog(t, 'role', [21], userInfo(['role:list', 'role:grant']), withPublicTree())
  await dialog.open()
  assert.equal(dialog.all('fieldset')[0].props.disabled, false)
  const pageInput = dialog.all('input').find(node => node.value === 21)
  assert.equal(pageInput.checked, true)
  assert.equal(pageInput.disabled, true)
  assert.equal(dialog.all('input').find(node => node.value === 22).disabled, true)
  await dialog.submit()
  assert.deepEqual(dialog.writes, [[2, { menuIds: [], version: 7 }]])
})

test('buttons under a public menu stay grantable without adding the public menu to saved grants', async t => {
  const dialog = mountDialog(t, 'role', [], userInfo([...pageGrants, 'report:export']), withPublicTree())
  await dialog.open()
  assert.equal(dialog.all('input').find(node => node.value === 21).disabled, true)
  assert.equal(dialog.all('input').find(node => node.value === 22).disabled, false)
  dialog.toggle(22, true)
  await nextTick()
  await dialog.submit()
  assert.deepEqual(dialog.writes, [[2, { menuIds: [20, 22], version: 7 }]])
})

test('system management menus ignore misconfigured public flags and remain normally grantable', async t => {
  const misconfigured = structuredClone(grantTree)
  misconfigured[0].children[0].isPublic = 1
  const dialog = mountDialog(t, 'role', [2, 3, 6], userInfo([...pageGrants, 'user:delete']), misconfigured)
  await dialog.open()
  const pageInput = dialog.all('input').find(node => node.value === 3)
  assert.equal(pageInput.checked, true)
  assert.equal(pageInput.disabled, false)
  dialog.toggle(3, false)
  await nextTick()
  await dialog.submit()
  assert.deepEqual(dialog.writes, [[2, { menuIds: [], version: 7 }]])
})

test('non-admin can clear a manageable role', async t => {
  const dialog = mountDialog(t, 'role', [3])
  await dialog.open()
  dialog.toggle(3, false)
  await dialog.submit()
  assert.deepEqual(dialog.writes, [[2, { menuIds: [], version: 7 }]])
})

for (const kind of ['role', 'user']) {
  test(`${kind} save still redirects on lost operation permission`, async t => {
    const dialog = mountDialog(t, kind, [])
    await dialog.open()
    dialog.api.readUserInfo = async () => userInfo(['role:list', 'user:list'])
    await dialog.submit()
    assert.deepEqual(dialog.writes, [])
    assert.deepEqual(dialog.redirects, ['/403'])
  })
}

test('new roles start enabled with zero sort order', () => {
  assert.equal(typeof policy.newRoleDraft, 'function', 'role draft behavior is implemented')
  assert.deepEqual(policy.newRoleDraft(), { roleName: '', roleNameEn: '', roleCode: '', status: 1, sortOrder: 0, remark: '' })
})

test('editing a role fills missing English names and remarks with empty strings', () => {
  assert.equal(typeof policy.roleDraftFrom, 'function')
  assert.deepEqual(policy.roleDraftFrom(role), {
    roleName: 'Editor', roleNameEn: 'Editor role', roleCode: 'editor', status: 1, sortOrder: 0, remark: '',
  })
  assert.deepEqual(
    policy.roleDraftFrom({ ...role, roleNameEn: null, remark: undefined }),
    { roleName: 'Editor', roleNameEn: '', roleCode: 'editor', status: 1, sortOrder: 0, remark: '' },
  )
})

test('role validation rejects missing names, invalid codes and out-of-range fields', () => {
  assert.equal(typeof policy.validateRoleDraft, 'function')
  for (const [field, value] of [
    ['roleName', '  '], ['roleName', 'n'.repeat(65)], ['roleNameEn', 'n'.repeat(65)], ['roleCode', 'Admin'],
    ['roleCode', '1admin'], ['roleCode', 'a'.repeat(65)], ['roleCode', 'a b'],
    ['sortOrder', -1], ['sortOrder', 10000], ['sortOrder', 1.5], ['sortOrder', NaN],
    ['status', 2], ['remark', 'x'.repeat(256)],
  ]) assert.ok(policy.validateRoleDraft({ ...role, [field]: value })[field], `${field}: ${value}`)
  assert.deepEqual(policy.validateRoleDraft({ ...role, roleName: 'n'.repeat(64), roleCode: 'a:_-09', sortOrder: 9999, remark: 'x'.repeat(255) }), {})
})

test('edit payload preserves version and strips uneditable and server-only fields', () => {
  assert.equal(typeof policy.rolePayload, 'function')
  assert.deepEqual(policy.rolePayload({ ...role, roleName: ' Editor ', remark: ' note ', createTime: 'today' }, role), {
    id: 2, version: 7, roleName: 'Editor', roleNameEn: 'Editor role', roleCode: 'editor', status: 1, sortOrder: 0, remark: 'note',
  })
  const admin = { ...role, id: 1, roleCode: 'admin' }
  assert.deepEqual(policy.rolePayload({ ...admin, roleCode: 'renamed', status: 0 }, admin), {
    id: 1, version: 7, roleName: 'Editor', roleNameEn: 'Editor role', roleCode: 'admin', status: 1, sortOrder: 0, remark: '',
  })
})

test('disabled roles can be removed but cannot be newly assigned', () => {
  assert.equal(typeof policy.canToggleRole, 'function')
  const disabled = { ...role, status: 0 }
  assert.equal(policy.canToggleRole(disabled, [], 5, ['admin']), false)
  assert.equal(policy.canToggleRole(disabled, [2], 5, ['admin']), true)
  assert.equal(policy.roleSelectionError([2], [], [disabled], 5, ['admin']), 'assignment.unavailable')
  assert.equal(policy.roleSelectionError([], [2], [disabled], 5, ['admin']), undefined)
  assert.equal(policy.roleSelectionError([2], [2], [disabled], 5, ['admin']), undefined)
})

test('admin role assignment and built-in account removal are protected', () => {
  assert.equal(typeof policy.canToggleRole, 'function')
  const admin = { ...role, id: 1, roleCode: 'admin' }
  assert.equal(policy.canToggleRole(admin, [], 5, ['editor']), false)
  assert.equal(policy.canToggleRole(admin, [1], 1, ['admin']), false)
  assert.equal(policy.canToggleRole(role, [1], 1, ['admin']), true)
  assert.equal(policy.roleSelectionError([], [1], [admin, role], 1, ['admin']), 'assignment.adminRequired')
  assert.equal(policy.roleSelectionError([1], [], [admin], 5, ['editor']), 'assignment.adminOnly')
  assert.equal(policy.roleSelectionError([1, 2], [1], [admin, role], 1, ['admin']), undefined)
  assert.equal(policy.roleSelectionError([99], [], [role], 5, ['admin']), 'assignment.unavailable')
})

test('create payload never sends server identifiers or optimistic version', () => {
  assert.deepEqual(policy.rolePayload({ ...role, remark: ' note ' }), {
    roleName: 'Editor', roleNameEn: 'Editor role', roleCode: 'editor', status: 1, sortOrder: 0, remark: 'note',
  })
})

test('built-in admin role cannot be edited, deleted or granted by any actor', () => {
  assert.equal(typeof policy.canManageRole, 'function')
  assert.equal(policy.canManageRole({ ...role, roleCode: 'admin' }), false)
  assert.equal(policy.canManageRole(role), true)
})

test('built-in user stays enabled and cannot be deleted', () => {
  assert.equal(typeof policy.canDeleteUser, 'function')
  assert.equal(policy.canDeleteUser({ id: 1 }), false)
  assert.equal(policy.canDeleteUser({ id: 2 }), true)
  assert.equal(policy.canDeleteUser({}), false)
  assert.equal(policy.userStatusPayload({ id: 1, status: 0 }), 1)
  assert.equal(policy.userStatusPayload({ id: 2, status: 0 }), 0)
})

test('password validation requires 6-64 characters mixing letters and digits', () => {
  assert.equal(typeof policy.passwordError, 'function')
  assert.equal(policy.passwordError('abc12', 'abc12'), 'user.passwordWeak')
  assert.equal(policy.passwordError('abcdef', 'abcdef'), 'user.passwordWeak')
  assert.equal(policy.passwordError('123456', '123456'), 'user.passwordWeak')
  assert.equal(policy.passwordError('x'.repeat(64) + '1', 'x'.repeat(64) + '1'), 'user.passwordWeak')
  assert.equal(policy.passwordError('', ''), 'user.passwordWeak')
  assert.equal(policy.passwordError('abc123', 'abc124'), 'user.passwordMismatch')
  assert.equal(policy.passwordError('abc123', 'abc123'), undefined)
  assert.equal(policy.passwordError('Passw0rd!', 'Passw0rd!'), undefined)
})

test('password strength check is reported separately from the confirmation mismatch', () => {
  assert.equal(typeof policy.passwordStrengthError, 'function')
  assert.equal(policy.passwordStrengthError('abcdef'), 'user.passwordWeak')
  assert.equal(policy.passwordStrengthError('123456'), 'user.passwordWeak')
  assert.equal(policy.passwordStrengthError('Abc123'), undefined)
})

test('password strength meter grades weak, medium and strong', () => {
  assert.equal(typeof policy.passwordStrength, 'function')
  assert.equal(policy.passwordStrength(''), undefined)
  assert.equal(policy.passwordStrength('abc12'), 'weak')
  assert.equal(policy.passwordStrength('abcdef'), 'weak')
  assert.equal(policy.passwordStrength('123456'), 'weak')
  assert.equal(policy.passwordStrength('x'.repeat(64) + '1'), 'weak')
  assert.equal(policy.passwordStrength('abc123'), 'medium')
  assert.equal(policy.passwordStrength('Abc123'), 'medium')
  assert.equal(policy.passwordStrength('abcdefgh12'), 'medium')
  assert.equal(policy.passwordStrength('Abcdefgh12'), 'strong')
  assert.equal(policy.passwordStrength('abcdefgh1!'), 'strong')
})

test('non-admin cannot grant permissions they do not own, including after revocation', () => {
  assert.equal(typeof policy.canGrantPermissions, 'function')
  assert.equal(policy.canGrantPermissions(['user:list'], ['editor'], ['user:list']), true)
  assert.equal(policy.canGrantPermissions(['user:delete'], ['editor'], ['user:list']), false)
  assert.equal(policy.canGrantPermissions(['user:list'], ['editor'], []), false)
  assert.equal(policy.canGrantPermissions([], ['editor'], []), true)
  assert.equal(policy.canGrantPermissions(['role:grant'], ['admin'], []), true)
})

test('role search matches name and code case-insensitively and keeps order', () => {
  assert.equal(typeof policy.filterRoles, 'function')
  const roles = [
    role,
    { ...role, id: 3, roleName: '审计', roleNameEn: '', roleCode: 'Audit' },
    { ...role, id: 4, roleName: 'Guest', roleNameEn: 'Guest', roleCode: 'guest' },
  ]
  assert.deepEqual(policy.filterRoles(roles, '  e ').map(item => item.id), [2, 4])
  assert.deepEqual(policy.filterRoles(roles, 'AUD').map(item => item.id), [3])
  assert.equal(policy.filterRoles(roles, '   ').length, 3)
  assert.deepEqual(policy.filterRoles(roles, 'missing'), [])
})

test('assignment grouping puts selected first, then enabled, then disabled, dropping empty groups', () => {
  assert.equal(typeof policy.groupRolesForAssignment, 'function')
  const roles = [
    { ...role, id: 1, roleName: 'Admin', roleCode: 'admin' },
    role,
    { ...role, id: 4, roleName: 'Guest', roleCode: 'guest', status: 0 },
  ]
  assert.deepEqual(policy.groupRolesForAssignment(roles, [4]).map(group => [group.key, group.roles.map(item => item.id)]), [
    ['selected', [4]],
    ['enabled', [1, 2]],
  ])
  assert.deepEqual(policy.groupRolesForAssignment(roles, [1, 2]).map(group => group.key), ['selected', 'disabled'])
  assert.deepEqual(policy.groupRolesForAssignment([], [1]), [])
})

test('admin hint shows only when the admin checkbox is actually locked', () => {
  assert.equal(typeof policy.isAdminAssignmentLocked, 'function')
  const admin = { ...role, id: 1, roleCode: 'admin' }
  assert.equal(policy.isAdminAssignmentLocked([admin, role], 1, ['admin']), true)
  assert.equal(policy.isAdminAssignmentLocked([admin, role], 5, ['editor']), true)
  assert.equal(policy.isAdminAssignmentLocked([admin, role], 5, ['admin']), false)
  assert.equal(policy.isAdminAssignmentLocked([{ ...admin, status: 0 }, role], 1, ['admin']), false)
  assert.equal(policy.isAdminAssignmentLocked([role], 1, ['admin']), false)
  assert.equal(policy.isAdminAssignmentLocked([], 1, ['admin']), false)
})
