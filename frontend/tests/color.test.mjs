import assert from 'node:assert/strict'
import { test } from 'node:test'

const { isHexColor, mixHex, readableContent, withAlpha } = await import('../src/theme/color.ts')

test('hex colours are validated strictly', () => {
  assert.equal(isHexColor('#f43098'), true)
  assert.equal(isHexColor('#F43098'), true)
  assert.equal(isHexColor('f43098'), false)
  assert.equal(isHexColor('#f4309'), false)
  assert.equal(isHexColor('#gggggg'), false)
  assert.equal(isHexColor(''), false)
})

test('mixing black and white half way yields grey', () => {
  assert.equal(mixHex('#000000', '#ffffff', 0.5), '#808080')
  assert.equal(mixHex('#f43098', '#ffffff', 0), '#f43098')
  assert.equal(mixHex('#f43098', '#ffffff', 1), '#ffffff')
})

test('content colour picks white text on dark accents and dark text on light accents', () => {
  assert.equal(readableContent('#f43098'), '#ffffff')
  assert.equal(readableContent('#000000'), '#ffffff')
  assert.equal(readableContent('#f59e0b'), '#18181b')
  assert.equal(readableContent('#ffffff'), '#18181b')
})

test('alpha colours render as rgba strings', () => {
  assert.equal(withAlpha('#f43098', 0.5), 'rgba(244, 48, 152, 0.5)')
  assert.equal(withAlpha('#000000', 0.08), 'rgba(0, 0, 0, 0.08)')
})
