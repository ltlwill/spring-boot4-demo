import type { Component } from 'vue'
import type { MenuExpandMode } from '../theme/index.ts'

export interface SidebarNode {
  id: number
  path?: string
  title: string
  icon?: Component
  children?: SidebarNode[]
}

export interface SidebarOption {
  key: string
  label: string
  nodeIcon?: Component
  children?: SidebarOption[]
}

export function groupKey(node: SidebarNode): string {
  return `g-${node.id}`
}

/**
 * 把侧边栏菜单树转换为 NMenu options。
 * 有子项的节点视为目录（即使带 path 也按目录渲染，与侧边栏原有行为一致）；
 * 既无路由又无子项的节点直接丢弃。
 */
export function buildSidebarOptions(nodes: SidebarNode[]): SidebarOption[] {
  const options: SidebarOption[] = []
  for (const node of nodes) {
    const children = node.children?.length ? buildSidebarOptions(node.children) : undefined
    if (children) {
      options.push({ key: groupKey(node), label: node.title, nodeIcon: node.icon, children })
    } else if (node.path) {
      options.push({ key: node.path, label: node.title, nodeIcon: node.icon })
    }
  }
  return options
}

function findGroupChain(nodes: SidebarNode[], path: string): string[] | null {
  for (const node of nodes) {
    if (node.path === path && !node.children?.length) return []
    if (node.children?.length) {
      const childChain = findGroupChain(node.children, path)
      if (childChain) return [groupKey(node), ...childChain]
    }
  }
  return null
}

/** 当前路由路径所在分支的目录 key 链（用于自动展开） */
export function expandedKeysForPath(nodes: SidebarNode[], path: string): string[] {
  return findGroupChain(nodes, path) ?? []
}

function collectGroupKeys(nodes: SidebarNode[], keys: string[] = []): string[] {
  for (const node of nodes) {
    if (node.children?.length) {
      keys.push(groupKey(node))
      collectGroupKeys(node.children, keys)
    }
  }
  return keys
}

/**
 * 计算菜单应展开的目录 key：
 * keep 保留已展开的有效目录并补充当前路由分支，collapse 仅保留当前路由分支。
 */
export function resolveExpandedKeys(
  mode: MenuExpandMode,
  nodes: SidebarNode[],
  currentKeys: string[],
  path: string,
): string[] {
  const branchKeys = expandedKeysForPath(nodes, path)
  if (mode === 'collapse') return branchKeys
  const valid = new Set(collectGroupKeys(nodes))
  const merged: string[] = []
  for (const key of currentKeys) {
    if (valid.has(key) && !merged.includes(key)) merged.push(key)
  }
  for (const key of branchKeys) {
    if (!merged.includes(key)) merged.push(key)
  }
  return merged
}
