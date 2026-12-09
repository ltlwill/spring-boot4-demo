import assert from 'node:assert/strict'
import { test } from 'node:test'
import { registerHooks } from 'node:module'
import { createPinia, setActivePinia } from 'pinia'

// Keep only the transport boundary fake; caching, batching and validation stay real.
const apiMock = `
export const loadDictOptionsApi = codes => {
  globalThis.dictRequests.push([...codes])
  return globalThis.dictRespond([...codes])
}
`
registerHooks({
  resolve(specifier, context, nextResolve) {
    if (specifier === '@/api/dict') {
      return { url: `data:text/javascript,${encodeURIComponent(apiMock)}`, shortCircuit: true }
    }
    if (specifier.startsWith('@/')) return nextResolve(new URL(`../src/${specifier.slice(2)}.ts`, import.meta.url).href, context)
    return nextResolve(specifier, context)
  },
})

globalThis.dictRequests = []
globalThis.dictRespond = async () => ({})

const policy = await import('../src/utils/dict.ts')
const { useDictStore } = await import('../src/stores/dict.ts')

const option = { label: '启用', labelEn: 'Enabled', value: '1', tagType: 'success' }

function newStore() {
  setActivePinia(createPinia())
  return useDictStore()
}

const tick = () => new Promise(resolve => setImmediate(resolve))

function resetRequests() {
  globalThis.dictRequests.length = 0
}

function echoOptions(codes) {
  return Object.fromEntries(codes.map(code => [code, [{ label: code, value: '1', tagType: 'success' }]]))
}

test('dict codes follow the backend lowercase identifier pattern', () => {
  for (const code of ['a', 'common_status', 'status1', 'a'.repeat(64)]) {
    assert.equal(policy.isValidDictCode(code), true, code)
  }
  for (const code of ['', 'Status', '1status', '_status', 'a-b', 'a b', 'a'.repeat(65), '状态']) {
    assert.equal(policy.isValidDictCode(code), false, code)
  }
  assert.equal(policy.validateDictCode('Bad'), 'dict.codeInvalid')
  assert.equal(policy.validateDictCode('common_status'), undefined)
})

test('dict item values allow letters, digits, underscores, dots and hyphens', () => {
  for (const value of ['1', 'a', 'A9', 'user.name', 'a-b_c', '0'.repeat(64)]) {
    assert.equal(policy.isValidItemValue(value), true, value)
  }
  for (const value of ['', '.abc', '-abc', '_abc', 'a b', 'a/b', 'a'.repeat(65), '中文']) {
    assert.equal(policy.isValidItemValue(value), false, value)
  }
  assert.equal(policy.validateItemValue('bad/value'), 'dict.valueInvalid')
  assert.equal(policy.validateItemValue('user.type-1'), undefined)
})

test('normalizing codes trims, drops blanks and removes duplicates in order', () => {
  assert.deepEqual(policy.normalizeDictCodes([' common_status ', '', '  ', 'common_status', 'user_type']), ['common_status', 'user_type'])
  assert.deepEqual(policy.normalizeDictCodes([]), [])
  assert.deepEqual(policy.normalizeDictCodes(['   ']), [])
})

test('labels follow the locale and fall back to the Chinese label', () => {
  assert.equal(policy.resolveDictLabel(option, 'zh-CN'), '启用')
  assert.equal(policy.resolveDictLabel(option, 'en-US'), 'Enabled')
  assert.equal(policy.resolveDictLabel({ ...option, labelEn: '' }, 'en-US'), '启用')
  assert.equal(policy.resolveDictLabel({ ...option, labelEn: '  ' }, 'en-US'), '启用')
  assert.equal(policy.resolveDictLabel({ ...option, labelEn: null }, 'en-US'), '启用')
})

test('unknown tag types fall back to default', () => {
  for (const type of ['default', 'success', 'warning', 'error', 'info']) {
    assert.equal(policy.resolveTagType(type), type)
  }
  for (const type of ['primary', '', null, undefined]) {
    assert.equal(policy.resolveTagType(type), 'default', String(type))
  }
})

test('dictionary drafts validate ranges and serialize without server-owned fields', () => {
  assert.deepEqual(policy.newDictTypeDraft(), {
    dictCode: '', dictName: '', dictNameEn: '', status: 1, sortOrder: 0, remark: '',
  })
  for (const [field, value, key] of [
    ['dictName', '  ', 'dict.nameInvalid'],
    ['dictName', 'n'.repeat(65), 'dict.nameInvalid'],
    ['dictNameEn', 'n'.repeat(65), 'dict.nameEnInvalid'],
    ['dictCode', 'Bad', 'dict.codeInvalid'],
    ['sortOrder', -1, 'dict.sortInvalid'],
    ['sortOrder', 10000, 'dict.sortInvalid'],
    ['sortOrder', 1.5, 'dict.sortInvalid'],
    ['status', 2, 'dict.statusInvalid'],
    ['remark', 'x'.repeat(256), 'dict.remarkInvalid'],
  ]) assert.equal(policy.validateDictTypeDraft({ ...policy.newDictTypeDraft(), dictName: 'Status', dictCode: 'common_status', [field]: value })[field], key)
  assert.deepEqual(policy.validateDictTypeDraft({ ...policy.newDictTypeDraft(), dictCode: 'common_status', dictName: 'Status', dictNameEn: 'Status', remark: 'note' }), {})
  assert.deepEqual(policy.dictTypePayload({ dictCode: 'common_status', dictName: ' 通用状态 ', dictNameEn: ' Common status ', status: 1, sortOrder: 2, remark: ' note ' }), {
    dictCode: 'common_status', dictName: '通用状态', dictNameEn: 'Common status', status: 1, sortOrder: 2, remark: 'note',
  })
  assert.deepEqual(policy.dictTypePayload(
    { dictCode: 'renamed', dictName: '通用状态', dictNameEn: '', status: 0, sortOrder: 2, remark: '' },
    { id: 7, dictCode: 'common_status', dictName: 'Status', status: 1, sortOrder: 0 },
  ), {
    id: 7, dictCode: 'common_status', dictName: '通用状态', dictNameEn: '', status: 0, sortOrder: 2, remark: '',
  })

  assert.deepEqual(policy.newDictItemDraft(), {
    itemValue: '', itemLabel: '', itemLabelEn: '', tagType: '', status: 1, sortOrder: 0,
  })
  for (const [field, value, key] of [
    ['itemLabel', '  ', 'dict.labelInvalid'],
    ['itemLabel', 'n'.repeat(65), 'dict.labelInvalid'],
    ['itemLabelEn', 'n'.repeat(65), 'dict.labelEnInvalid'],
    ['itemValue', 'bad/value', 'dict.valueInvalid'],
    ['tagType', 'primary', 'dict.tagTypeInvalid'],
    ['sortOrder', 10000, 'dict.sortInvalid'],
    ['status', -1, 'dict.statusInvalid'],
  ]) assert.equal(policy.validateDictItemDraft({ ...policy.newDictItemDraft(), itemValue: '1', itemLabel: '启用', [field]: value })[field], key)
  assert.deepEqual(policy.validateDictItemDraft({ ...policy.newDictItemDraft(), itemValue: '1', itemLabel: '启用', itemLabelEn: 'Enabled', tagType: 'success' }), {})
  assert.deepEqual(policy.dictItemPayload({ itemValue: ' 1 ', itemLabel: ' 启用 ', itemLabelEn: ' Enabled ', tagType: '', status: 1, sortOrder: 1 }), {
    itemValue: '1', itemLabel: '启用', itemLabelEn: 'Enabled', tagType: '', status: 1, sortOrder: 1,
  })
  assert.deepEqual(policy.dictItemPayload(
    { itemValue: '0', itemLabel: '禁用', itemLabelEn: '', tagType: 'default', status: 1, sortOrder: 2 },
    { id: 9, dictId: 7, itemValue: '0', itemLabel: '禁用', status: 1, sortOrder: 1 },
  ), {
    id: 9, itemValue: '0', itemLabel: '禁用', itemLabelEn: '', tagType: 'default', status: 1, sortOrder: 2,
  })
})

test('dictionary store caches per code and shares concurrent requests', async () => {
  resetRequests()
  const store = newStore()
  let release
  globalThis.dictRespond = () => new Promise((resolve) => { release = resolve })
  const first = store.ensure(['common_status'])
  const second = store.ensure([' common_status ', 'common_status'])
  await tick()
  assert.equal(globalThis.dictRequests.length, 1, 'concurrent requests for one code are deduplicated')
  release({ common_status: [option] })
  await Promise.all([first, second])
  assert.deepEqual(store.optionsOf('common_status'), [option])
  await store.ensure(['common_status'])
  assert.equal(globalThis.dictRequests.length, 1, 'cached codes are not requested again')
})

test('failed loads are not cached and can be retried', async () => {
  resetRequests()
  const store = newStore()
  globalThis.dictRespond = async () => { throw new Error('offline') }
  await assert.rejects(store.ensure(['user_type']), /offline/)
  assert.deepEqual(store.optionsOf('user_type'), [])
  globalThis.dictRespond = async codes => Object.fromEntries(codes.map(code => [code, [option]]))
  await store.ensure(['user_type'])
  assert.equal(globalThis.dictRequests.length, 2)
  assert.deepEqual(store.optionsOf('user_type'), [option])
})

test('invalidation drops one code while reset clears the whole session cache', async () => {
  resetRequests()
  const store = newStore()
  globalThis.dictRespond = echoOptions
  await store.ensure(['common_status', 'user_type'])
  store.invalidate(['common_status'])
  assert.deepEqual(store.optionsOf('common_status'), [])
  assert.equal(store.optionsOf('user_type').length, 1)
  await store.ensure(['common_status'])
  assert.equal(globalThis.dictRequests.length, 2)
  store.reset()
  assert.deepEqual(store.optionsOf('user_type'), [])
  await store.ensure(['user_type'])
  assert.equal(globalThis.dictRequests.length, 3)
})

test('more than twenty codes are split into backend-sized batches', async () => {
  resetRequests()
  const store = newStore()
  globalThis.dictRespond = echoOptions
  const codes = Array.from({ length: 45 }, (_, index) => `code_${index}`)
  await store.ensure(codes)
  assert.deepEqual(globalThis.dictRequests.map(batch => batch.length), [20, 20, 5])
  assert.equal(store.optionsOf('code_44').length, 1)
})

test('responses started before invalidation never repopulate the cache', async () => {
  resetRequests()
  const store = newStore()
  let release
  globalThis.dictRespond = () => new Promise((resolve) => { release = resolve })
  const pending = store.ensure(['common_status'])
  await tick()
  store.invalidate(['common_status'])
  release({ common_status: [option] })
  await pending
  assert.deepEqual(store.optionsOf('common_status'), [])
})

test('invalidating one code keeps unrelated in-flight results', async () => {
  resetRequests()
  const store = newStore()
  let release
  globalThis.dictRespond = () => new Promise((resolve) => { release = resolve })
  const pending = store.ensure(['common_status', 'user_type'])
  await tick()
  store.invalidate(['common_status'])
  release({ common_status: [option], user_type: [option] })
  await pending
  assert.deepEqual(store.optionsOf('common_status'), [])
  assert.deepEqual(store.optionsOf('user_type'), [option])
})
