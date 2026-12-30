import assert from 'node:assert/strict'
import { test } from 'node:test'

const { buildSidebarOptions, expandedKeysForPath, resolveExpandedKeys } = await import('../src/utils/sidebar-menu.ts')

const leaf = (id, path, title = path) => ({ id, path, title })
const group = (id, title, children) => ({ id, title, children })

const nodes = [
  leaf(1, '/dashboard', '首页'),
  group(2, '系统管理', [leaf(21, '/system/user', '用户管理'), leaf(22, '/system/dict', '数据字典')]),
  leaf(3, '/ext/9', '外部链接'),
  group(4, '测试', [
    leaf(41, '/test/a', '测试A'),
    group(42, '二级目录', [leaf(421, '/deep/page', '深层页面')]),
  ]),
  { id: 5, title: '无路由无子项' },
  group(6, '空目录', []),
]

test('sidebar options map pages and groups to unique keys', () => {
  const options = buildSidebarOptions(nodes)
  assert.deepEqual(options.map(option => option.key), ['/dashboard', 'g-2', '/ext/9', 'g-4'])
  assert.deepEqual(options[1].children.map(option => option.key), ['/system/user', '/system/dict'])
  assert.equal(options[3].children[1].key, 'g-42')
  assert.equal(options[3].children[1].children[0].key, '/deep/page')
})

test('sidebar options keep labels and icons and skip unusable nodes', () => {
  const icon = () => null
  const options = buildSidebarOptions([
    { id: 7, path: '/icon-page', title: '带图标', icon },
    group(8, '带图标目录', [leaf(81, '/icon-child', '子页')]),
    { id: 9, title: '无路由无子项' },
    group(10, '空目录', []),
  ])
  assert.deepEqual(options.map(option => option.key), ['/icon-page', 'g-8'])
  assert.equal(options[0].label, '带图标')
  assert.equal(options[0].nodeIcon, icon)
  assert.equal(options[1].nodeIcon, undefined)
  assert.equal(options[1].children[0].label, '子页')
})

test('expanded keys contain the group chain of the active path only', () => {
  assert.deepEqual(expandedKeysForPath(nodes, '/deep/page'), ['g-4', 'g-42'])
  assert.deepEqual(expandedKeysForPath(nodes, '/system/user'), ['g-2'])
  assert.deepEqual(expandedKeysForPath(nodes, '/dashboard'), [])
  assert.deepEqual(expandedKeysForPath(nodes, '/ext/9'), [])
  assert.deepEqual(expandedKeysForPath(nodes, '/missing'), [])
  assert.deepEqual(expandedKeysForPath([], '/dashboard'), [])
})

test('keep mode merges the active branch without dropping opened groups', () => {
  assert.deepEqual(
    resolveExpandedKeys('keep', nodes, ['g-2', 'g-4', 'g-999', '/system/user', 'g-2'], '/deep/page'),
    ['g-2', 'g-4', 'g-42'],
  )
  assert.deepEqual(resolveExpandedKeys('keep', nodes, ['g-2', 'g-4'], '/dashboard'), ['g-2', 'g-4'])
  assert.deepEqual(resolveExpandedKeys('keep', nodes, [], '/system/user'), ['g-2'])
})

test('collapse mode keeps only the active branch and drops stale groups', () => {
  assert.deepEqual(
    resolveExpandedKeys('collapse', nodes, ['g-2', 'g-4', 'g-999'], '/deep/page'),
    ['g-4', 'g-42'],
  )
  assert.deepEqual(resolveExpandedKeys('collapse', nodes, ['g-2', 'g-4'], '/dashboard'), [])
})
