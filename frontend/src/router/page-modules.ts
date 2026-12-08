import type { RouteRecordRaw } from 'vue-router'

export type PageLoader = NonNullable<Extract<RouteRecordRaw, { component?: unknown }>['component']>

/** 登录页是固定公开路由，不作为菜单页面 */
const NON_MENU_PATHS = new Set(['login'])

const modules = import.meta.glob('/src/views/**/index.vue')

export const pageModuleMap = new Map<string, PageLoader>(
  Object.entries(modules)
    .map(([file, loader]) => [
      file.replace(/^\/src\/views\//, '').replace(/\/index\.vue$/, ''),
      loader as unknown as PageLoader,
    ] as const)
    .filter(([path]) => !NON_MENU_PATHS.has(path)),
)

export const pagePaths = [...pageModuleMap.keys()].sort()
