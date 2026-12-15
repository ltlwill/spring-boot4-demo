import assert from 'node:assert/strict'
import { test } from 'node:test'

const { sidebarMenuOverrides, sidebarMenuStyleVars } = await import('../src/theme/sidebar.ts')

const PRESETS = ['#f43098', '#8b5cf6', '#3b82f6', '#10b981', '#f59e0b', '#06b6d4', '#ef4444']
const PINK = '#f43098'
const BLUE = '#3b82f6'

function channels(hex) {
  return [1, 3, 5].map((index) => Number.parseInt(hex.slice(index, index + 2), 16))
}

function luminance(hex) {
  const linear = channels(hex).map((value) => {
    const channel = value / 255
    return channel <= 0.03928 ? channel / 12.92 : ((channel + 0.055) / 1.055) ** 2.4
  })
  return linear[0] * 0.2126 + linear[1] * 0.7152 + linear[2] * 0.0722
}

function contrast(foreground, background) {
  const first = luminance(foreground)
  const second = luminance(background)
  return (Math.max(first, second) + 0.05) / (Math.min(first, second) + 0.05)
}

function alphaOf(color) {
  const match = /^rgba\(\d+, \d+, \d+, ([\d.]+)\)$/.exec(color)
  assert.ok(match, `expected rgba colour, got ${color}`)
  return Number(match[1])
}

test('default accent matches the brand pink', () => {
  assert.deepEqual(sidebarMenuOverrides('light'), sidebarMenuOverrides('light', PINK))
})

test('light sidebar accent states keep readable contrast for every preset', () => {
  for (const accent of PRESETS) {
    const theme = sidebarMenuOverrides('light', accent)
    const activeContrast = contrast(theme.itemTextColorActive, theme.itemColorActive)
    const hoverContrast = contrast(theme.itemTextColorHover, theme.itemColorHover)
    assert.ok(activeContrast >= 4.5, `${accent} active contrast ${activeContrast.toFixed(2)}`)
    assert.ok(hoverContrast >= 4.5, `${accent} hover contrast ${hoverContrast.toFixed(2)}`)
  }
})

test('light sidebar selected, hover and parent highlights follow the accent', () => {
  const pink = sidebarMenuOverrides('light', PINK)
  const blue = sidebarMenuOverrides('light', BLUE)

  assert.equal(pink.itemTextColor, 'rgba(24, 24, 27, 0.7)')
  assert.equal(pink.itemIconColor, 'rgba(24, 24, 27, 0.7)')
  assert.notEqual(pink.itemTextColorActive, '#18181b')
  assert.notEqual(pink.itemTextColorActive, blue.itemTextColorActive)
  assert.equal(pink.itemTextColorActive, pink.itemTextColorActiveHover)
  assert.equal(pink.itemTextColorActive, pink.itemTextColorChildActive)
  assert.equal(pink.itemTextColorActive, pink.itemTextColorChildActiveHover)
  assert.equal(pink.itemIconColorActive, pink.itemTextColorActive)
  assert.equal(pink.itemIconColorChildActive, pink.itemTextColorActive)
  assert.equal(pink.arrowColorActive, pink.itemTextColorActive)
  assert.equal(pink.arrowColorChildActive, pink.itemTextColorActive)
  assert.equal(pink.itemTextColorHover, pink.itemIconColorHover)
  assert.equal(pink.itemTextColorHover, pink.arrowColorHover)
  assert.notEqual(pink.itemTextColorHover, pink.itemTextColor)
  assert.notEqual(pink.itemTextColorHover, blue.itemTextColorHover)

  assert.notEqual(pink.itemColorActive, '#eeeeee')
  assert.notEqual(pink.itemColorActive, blue.itemColorActive)
  assert.notEqual(pink.itemColorHover, '#f8f8f8')
  assert.notEqual(pink.itemColorHover, blue.itemColorHover)
  assert.equal(pink.itemHeight, '34px')

  const pinkVars = sidebarMenuStyleVars('light', PINK)
  const blueVars = sidebarMenuStyleVars('light', BLUE)
  assert.equal(pinkVars['--sidebar-active-indicator'], PINK)
  assert.notEqual(pinkVars['--sidebar-active-bg'], pink.itemColorActive)
  assert.notEqual(pinkVars['--sidebar-active-bg'], blueVars['--sidebar-active-bg'])
})

test('dark sidebars tint hover and active states with accent alpha', () => {
  const expectedText = {
    neutral: 'rgba(228, 228, 231, 0.7)',
    panel: 'rgba(236, 249, 255, 0.7)',
  }
  for (const variant of ['neutral', 'panel']) {
    const pink = sidebarMenuOverrides(variant, PINK)
    const blue = sidebarMenuOverrides(variant, BLUE)

    assert.equal(pink.itemTextColor, expectedText[variant])
    assert.equal(pink.itemIconColor, expectedText[variant])
    assert.notEqual(pink.itemTextColorActive, blue.itemTextColorActive)
    assert.notEqual(pink.itemTextColorActive, pink.itemTextColor)
    assert.equal(pink.itemTextColorActive, pink.itemTextColorChildActive)
    assert.equal(pink.itemIconColorActive, pink.itemTextColorActive)
    assert.equal(pink.arrowColorActive, pink.itemTextColorActive)
    assert.equal(pink.itemTextColorHover, pink.itemTextColorActive)
    assert.match(pink.itemColorHover, /^rgba\(244, 48, 152, /)
    assert.match(pink.itemColorActive, /^rgba\(244, 48, 152, /)
    assert.notEqual(pink.itemColorHover, blue.itemColorHover)
    assert.equal(pink.itemHeight, '34px')

    const pinkVars = sidebarMenuStyleVars(variant, PINK)
    const blueVars = sidebarMenuStyleVars(variant, BLUE)
    assert.equal(pinkVars['--sidebar-active-indicator'], PINK)
    assert.notEqual(pinkVars['--sidebar-active-bg'], blueVars['--sidebar-active-bg'])
    assert.ok(alphaOf(pinkVars['--sidebar-active-bg']) < alphaOf(pink.itemColorActive))
  }
})

test('primary sidebar keeps its solid accent styling', () => {
  const pink = sidebarMenuOverrides('primary', PINK)
  assert.equal(pink.itemTextColorActive, '#ffffff')
  assert.equal(pink.itemColorActive, 'rgba(255, 255, 255, 0.16)')
  const vars = sidebarMenuStyleVars('primary', PINK)
  assert.equal(vars['--sidebar-active-bg'], pink.itemColorActive)
  assert.equal(vars['--sidebar-active-indicator'], 'transparent')
})
