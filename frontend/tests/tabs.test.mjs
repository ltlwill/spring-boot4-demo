import assert from 'node:assert/strict'
import { test } from 'node:test'
import { createPinia, setActivePinia } from 'pinia'

const { useTabsStore } = await import('../src/stores/tabs.ts')

function newStore() {
  setActivePinia(createPinia())
  return useTabsStore()
}

test('tabs open once per path and refresh the title key', () => {
  const store = newStore()
  store.open({ path: '/dashboard', titleKey: 'menu.dashboard', fixed: true })
  store.open({ path: '/system/user', titleKey: 'menu.users' })
  store.open({ path: '/system/user', titleKey: 'menu.dashboard' })
  assert.deepEqual(store.tabs.map(tab => tab.path), ['/dashboard', '/system/user'])
  assert.equal(store.tabs[1].titleKey, 'menu.dashboard')
  assert.equal(store.tabs[0].fixed, true)
  assert.equal(store.tabs[1].fixed, false)
})

test('closing removes normal tabs but keeps the fixed dashboard tab', () => {
  const store = newStore()
  store.open({ path: '/dashboard', titleKey: 'menu.dashboard', fixed: true })
  store.open({ path: '/system/user', titleKey: 'menu.users' })
  store.open({ path: '/system/role', titleKey: 'menu.roles' })
  store.close('/dashboard')
  store.close('/system/user')
  assert.deepEqual(store.tabs.map(tab => tab.path), ['/dashboard', '/system/role'])
  store.close('/system/role')
  assert.deepEqual(store.tabs.map(tab => tab.path), ['/dashboard'])
})

test('reset clears every tab so a new session starts without stale pages', () => {
  const store = newStore()
  store.open({ path: '/dashboard', titleKey: 'menu.dashboard', fixed: true })
  store.open({ path: '/system/user', titleKey: 'menu.users' })
  store.reset()
  assert.deepEqual(store.tabs, [])
})

const dashboard = { path: '/dashboard', titleKey: 'menu.dashboard', fixed: true }
const user = { path: '/system/user', titleKey: 'menu.users' }
const role = { path: '/system/role', titleKey: 'menu.roles' }
const menu = { path: '/system/menu', titleKey: 'menu.menus' }

function openAll() {
  const store = newStore()
  for (const tab of [dashboard, user, role, menu]) store.open(tab)
  return store
}

test('closing tabs to the right keeps the anchor and everything before it', () => {
  const store = openAll()
  store.closeRight('/system/user')
  assert.deepEqual(store.tabs.map(tab => tab.path), ['/dashboard', '/system/user'])
  store.closeRight('/not-open')
  assert.deepEqual(store.tabs.map(tab => tab.path), ['/dashboard', '/system/user'])
})

test('closing tabs to the left keeps the anchor, what follows it and fixed tabs', () => {
  const store = openAll()
  store.closeLeft('/system/role')
  assert.deepEqual(store.tabs.map(tab => tab.path), ['/dashboard', '/system/role', '/system/menu'])
  store.closeLeft('/dashboard')
  assert.deepEqual(store.tabs.map(tab => tab.path), ['/dashboard', '/system/role', '/system/menu'])
})

test('closing other tabs keeps the anchor tab and fixed tabs', () => {
  const store = openAll()
  store.closeOthers('/system/role')
  assert.deepEqual(store.tabs.map(tab => tab.path), ['/dashboard', '/system/role'])
})

test('closing all tabs only keeps fixed tabs', () => {
  const store = openAll()
  store.closeAll()
  assert.deepEqual(store.tabs.map(tab => tab.path), ['/dashboard'])
  store.closeAll()
  assert.deepEqual(store.tabs.map(tab => tab.path), ['/dashboard'])
})
