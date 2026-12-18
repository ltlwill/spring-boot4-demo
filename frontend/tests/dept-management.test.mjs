import assert from 'node:assert/strict'
import { test } from 'node:test'

const policy = await import('../src/utils/dept-management.ts')

const tree = [
  {
    id: 1, parentId: 0, deptCode: 'HQ', deptName: '总部', deptNameEn: 'HQ', sortOrder: 1, status: 1, version: 0,
    children: [
      {
        id: 2, parentId: 1, deptCode: 'DEV', deptName: '研发', deptNameEn: 'R&D', sortOrder: 2, status: 1, version: 2,
        children: [
          {
            id: 3, parentId: 2, deptCode: 'TEAM', deptName: '团队', deptNameEn: 'Team', sortOrder: 1, status: 0, version: 1,
            children: [
              { id: 6, parentId: 3, deptCode: 'SUB', deptName: '子组', sortOrder: 1, status: 1, version: 0 },
            ],
          },
        ],
      },
      { id: 4, parentId: 1, deptCode: 'OPS', deptName: '运维', sortOrder: 1, status: 1, version: 0 },
    ],
  },
  { id: 5, parentId: 0, deptCode: 'BR', deptName: '分支', sortOrder: 0, status: 1, version: 0 },
]

test('drafts and payloads trim input and preserve version on update', () => {
  assert.deepEqual(policy.newDeptDraft(), {
    parentId: 0, deptCode: '', deptName: '', deptNameEn: '', sortOrder: 0, status: 1, remark: '',
  })
  assert.equal(policy.newDeptDraft(7).parentId, 7)
  const dept = {
    id: 2, parentId: 1, deptCode: 'DEV', deptName: '研发', deptNameEn: null, sortOrder: 3, status: 1, remark: null, version: 4,
  }
  assert.deepEqual(policy.deptDraftFrom(dept), {
    parentId: 1, deptCode: 'DEV', deptName: '研发', deptNameEn: '', sortOrder: 3, status: 1, remark: '',
  })
  const draft = { ...policy.deptDraftFrom(dept), deptCode: ' dev ', deptName: ' 研发 ', deptNameEn: ' R&D ', remark: ' 备注 ' }
  assert.deepEqual(policy.deptPayload(draft), {
    parentId: 1, deptCode: 'dev', deptName: '研发', deptNameEn: 'R&D', sortOrder: 3, status: 1, remark: '备注',
  })
  assert.deepEqual(policy.deptPayload(draft, dept), {
    id: 2, version: 4, parentId: 1, deptCode: 'dev', deptName: '研发', deptNameEn: 'R&D', sortOrder: 3, status: 1, remark: '备注',
  })
  assert.equal(policy.deptPayload({ ...draft, parentId: 0, status: 0 }).status, 1)
  assert.equal(policy.deptPayload({ ...draft, status: 0 }).status, 0)
})

test('validation covers codes, names, sort, status, remark and uniqueness ignoring case', () => {
  const base = {
    ...policy.newDeptDraft(1), deptCode: 'TEAM_A-1', deptName: ' 团队 ', deptNameEn: 'Team', sortOrder: 9999,
  }
  assert.deepEqual(policy.validateDeptDraft(base, tree), {})
  assert.deepEqual(policy.validateDeptDraft(base), {})
  for (const [field, value, key] of [
    ['deptCode', '', 'dept.codeInvalid'],
    ['deptCode', ' bad', 'dept.codeInvalid'],
    ['deptCode', '-bad', 'dept.codeInvalid'],
    ['deptCode', 'a b', 'dept.codeInvalid'],
    ['deptCode', 'x'.repeat(65), 'dept.codeInvalid'],
    ['deptCode', '部门', 'dept.codeInvalid'],
    ['deptName', ' ', 'dept.nameInvalid'],
    ['deptName', 'n'.repeat(65), 'dept.nameInvalid'],
    ['deptNameEn', 'n'.repeat(65), 'dept.nameEnInvalid'],
    ['sortOrder', -1, 'dept.sortInvalid'],
    ['sortOrder', 1.5, 'dept.sortInvalid'],
    ['sortOrder', 10000, 'dept.sortInvalid'],
    ['status', 2, 'dept.statusInvalid'],
    ['remark', 'r'.repeat(256), 'dept.remarkInvalid'],
    ['parentId', -1, 'dept.parentInvalid'],
    ['parentId', 999, 'dept.parentInvalid'],
  ]) {
    assert.equal(policy.validateDeptDraft({ ...base, [field]: value }, tree)[field], key, `${field}: ${value}`)
  }
  assert.equal(policy.validateDeptDraft({ ...base, deptCode: 'hq' }, tree).deptCode, 'dept.codeExists')
  assert.equal(policy.validateDeptDraft({ ...base, deptCode: 'Dev' }, tree).deptCode, 'dept.codeExists')
  assert.equal(policy.validateDeptDraft({ ...base, deptCode: 'hq' }, tree, { id: 1, parentId: 0 }).deptCode, undefined)
  assert.equal(policy.validateDeptDraft({ ...base, deptName: 'n'.repeat(64), deptCode: 'A'.repeat(64) }, tree).deptCode, undefined)
})

test('validation enforces parent enablement, cycle protection and root protections', () => {
  const base = { ...policy.newDeptDraft(2), deptCode: 'NEW', deptName: '新部门' }
  assert.equal(policy.validateDeptDraft({ ...base, parentId: 3 }, tree).parentId, 'dept.parentDisabled')
  assert.equal(policy.validateDeptDraft({ ...base, parentId: 3 }, tree, { id: 6, parentId: 3 }).parentId, undefined)
  assert.equal(policy.validateDeptDraft({ ...base, parentId: 2 }, tree, { id: 2, parentId: 1 }).parentId, 'dept.parentCycle')
  assert.equal(policy.validateDeptDraft({ ...base, parentId: 3 }, tree, { id: 2, parentId: 1 }).parentId, 'dept.parentCycle')
  assert.equal(policy.validateDeptDraft({ ...base, parentId: 1 }, tree, { id: 1, parentId: 0 }).parentId, 'dept.parentCycle')
  assert.equal(policy.validateDeptDraft({ ...base, parentId: 0, status: 0 }, tree).status, 'dept.rootDisableForbidden')
  assert.equal(policy.validateDeptDraft({ ...base, parentId: 2, status: 0 }, tree).status, undefined)
  assert.equal(policy.validateDeptDraft({ ...base, status: 0 }, tree, { id: 4, parentId: 1 }).status, undefined)
  assert.equal(policy.validateDeptDraft({ ...base, parentId: 6 }, tree).parentId, undefined)
})

test('buildDeptTree assembles flat options and normalizes existing trees without mutating input', () => {
  const flat = [
    { id: 3, parentId: 2, deptCode: 'TEAM', deptName: '团队', sortOrder: 1, status: 1, children: null },
    { id: 1, parentId: 0, deptCode: 'HQ', deptName: '总部', sortOrder: 1, status: 1 },
    { id: 4, parentId: 1, deptCode: 'OPS', deptName: '运维', sortOrder: 1, status: 1 },
    { id: 2, parentId: 1, deptCode: 'DEV', deptName: '研发', sortOrder: 2, status: 1 },
    { id: 5, parentId: 0, deptCode: 'BR', deptName: '分支', sortOrder: 0, status: 1 },
  ]
  const built = policy.buildDeptTree(flat)
  assert.deepEqual(built.map(node => node.id), [5, 1])
  assert.deepEqual(built[1].children.map(node => node.id), [4, 2])
  assert.deepEqual(built[1].children[1].children.map(node => node.id), [3])
  assert.equal(built[1].children[1].children[0].children, undefined)
  assert.equal(flat[0].children, null)

  const nested = structuredClone(tree)
  const normalized = policy.buildDeptTree(nested)
  assert.deepEqual(normalized.map(node => node.id), [5, 1])
  assert.deepEqual(normalized[1].children.map(node => node.id), [4, 2])
  assert.deepEqual(normalized[1].children[1].children.map(node => node.id), [3])
  assert.deepEqual(normalized[1].children[1].children[0].children.map(node => node.id), [6])
  assert.equal(normalized[1].children[0].children, undefined)
})

test('parent options exclude the edited subtree and disable disabled departments', () => {
  const options = policy.buildDeptParentOptions(tree, 2)
  assert.deepEqual(options.map(option => option.value), [5, 1])
  assert.deepEqual(options[1].children.map(option => option.value), [4])
  assert.equal(options[1].children[0].disabled, undefined)
  assert.deepEqual(policy.buildDeptParentOptions(tree, 1).map(option => option.value), [5])
  const all = policy.buildDeptParentOptions(tree, null)
  const dev = all[1].children.find(option => option.value === 2)
  const team = dev.children.find(option => option.value === 3)
  assert.equal(team.disabled, true)
  assert.equal(team.children[0].disabled, undefined)
  assert.deepEqual(policy.buildDeptParentOptions(tree, 5).map(option => option.value), [1])
})

test('user select options disable disabled departments except the currently assigned one', () => {
  const current = policy.buildDeptSelectOptions(tree, 3)
  const find = (options, value) => {
    for (const option of options) {
      if (option.value === value) return option
      const hit = find(option.children ?? [], value)
      if (hit) return hit
    }
  }
  assert.deepEqual(current.map(option => option.value), [5, 1])
  assert.equal(find(current, 3).disabled, undefined)
  assert.equal(find(current, 6).disabled, undefined)
  assert.equal(policy.buildDeptSelectOptions(tree, null).length, 2)
  assert.equal(find(policy.buildDeptSelectOptions(tree, null), 3).disabled, true)
  const filter = policy.buildDeptFilterOptions(tree)
  assert.equal(find(filter, 3).disabled, undefined)
  assert.equal(find(filter, 6).disabled, undefined)
})

test('deletion guard protects roots and departments with children', () => {
  const hq = tree[0]
  const dev = hq.children[0]
  const team = dev.children[0]
  const ops = hq.children[1]
  assert.equal(policy.isRootDept(hq), true)
  assert.equal(policy.isRootDept(ops), false)
  assert.equal(policy.canDeleteDept(hq), false)
  assert.equal(policy.canDeleteDept(dev), false)
  assert.equal(policy.canDeleteDept(team), false)
  assert.equal(policy.canDeleteDept(ops), true)
  assert.equal(policy.canDeleteDept({ ...ops, children: [] }), true)
  assert.equal(policy.findDept(tree, 6).deptName, '子组')
  assert.equal(policy.findDept(tree, 404), undefined)
})

test('department display names follow locale with Chinese fallback', () => {
  const find = (options, value) => {
    for (const option of options) {
      if (option.value === value) return option
      const hit = find(option.children ?? [], value)
      if (hit) return hit
    }
  }
  assert.equal(policy.deptDisplayName(tree[0], 'zh-CN'), '总部')
  assert.equal(policy.deptDisplayName(tree[0], 'en-US'), 'HQ')
  assert.equal(policy.deptDisplayName(tree[0].children[1], 'en-US'), '运维')
  assert.equal(policy.deptDisplayName({ ...tree[0], deptNameEn: '  ' }, 'en-US'), '总部')
  assert.equal(find(policy.buildDeptSelectOptions(tree, null, 'en-US'), 2).label, 'R&D')
  assert.equal(find(policy.buildDeptSelectOptions(tree, null, 'en-US'), 4).label, '运维')
  assert.equal(find(policy.buildDeptFilterOptions(tree, 'en-US'), 1).label, 'HQ')
  assert.equal(find(policy.buildDeptParentOptions(tree, null, 'en-US'), 5).label, '分支')
  assert.equal(find(policy.buildDeptSelectOptions(tree, null, 'zh-CN'), 2).label, '研发')
})
