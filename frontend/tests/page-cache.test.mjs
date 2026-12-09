import assert from 'node:assert/strict'
import { test } from 'node:test'

const policy = await import('../src/utils/page-cache.ts')

test('cache names are unique per route path, not per index.vue filename', () => {
  assert.equal(typeof policy.pageCacheName, 'function')
  assert.equal(policy.pageCacheName('dashboard'), 'page-dashboard')
  assert.equal(policy.pageCacheName('system/user'), 'page-system-user')
  assert.equal(policy.pageCacheName('/system/user'), 'page-system-user')
  assert.notEqual(policy.pageCacheName('system/user'), policy.pageCacheName('system/role'))
})

test('only routes backed by a registered page module are cacheable', () => {
  assert.equal(typeof policy.cacheNameOfPath, 'function')
  const known = ['dashboard', 'system/user', 'system/role']
  assert.equal(policy.cacheNameOfPath('/system/user', known), 'page-system-user')
  assert.equal(policy.cacheNameOfPath('/dashboard', known), 'page-dashboard')
  assert.equal(policy.cacheNameOfPath('/ext/5', known), undefined)
  assert.equal(policy.cacheNameOfPath('/404-x', known), undefined)
})

test('named loader stamps the component name and keeps the module contract', async () => {
  assert.equal(typeof policy.namedPageModule, 'function')
  const component = {}
  const loader = async () => ({ default: component })
  const named = policy.namedPageModule('system/user', loader)
  const mod = await named()
  assert.equal(mod.default, component)
  assert.equal(component.name, 'page-system-user')

  const second = {}
  const direct = policy.namedPageModule('dashboard', async () => second)
  const resolved = await direct()
  assert.equal(resolved, second)
  assert.equal(second.name, 'page-dashboard')
})
