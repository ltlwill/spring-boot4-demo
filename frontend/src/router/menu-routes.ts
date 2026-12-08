import type { Router } from 'vue-router'
import type { SysMenu } from '@/api/menu'
import { hasMessage } from '@/i18n'
import type { MessageKey } from '@/i18n'
import { flattenMenus } from '@/utils/menu-management'
import { namedPageModule } from '@/utils/page-cache'
import { pageModuleMap } from './page-modules'
import type { PageLoader } from './page-modules'

/** 固定静态注册的页面，不参与动态注册 */
const STATIC_PAGE_PATHS = new Set(['dashboard', 'login', '403'])

let addedNames: string[] = []
let currentSignature = ''

function routeMenus(menus: SysMenu[]): SysMenu[] {
  return flattenMenus(menus)
    .filter(menu => (menu.menuType === 2 || menu.menuType === 4) && Boolean(menu.routePath))
    .sort((left, right) => left.id - right.id)
}

function signatureOf(menus: SysMenu[]): string {
  return routeMenus(menus)
    .map(menu => [menu.id, menu.menuType, menu.routePath, menu.permission ?? '', menu.i18nKey ?? '', menu.menuName, menu.menuNameEn ?? ''].join(':'))
    .join('|')
}

function titleMeta(menu: SysMenu): { titleKey?: MessageKey; title?: string; titleEn?: string } {
  const meta: { titleKey?: MessageKey; title?: string; titleEn?: string } = {}
  if (menu.i18nKey && hasMessage(menu.i18nKey)) meta.titleKey = menu.i18nKey as MessageKey
  else meta.title = menu.menuName
  if (menu.menuNameEn) meta.titleEn = menu.menuNameEn
  return meta
}

/**
 * 按当前用户的菜单树重建动态路由。
 * 返回 true 表示路由有变化，调用方需要重新解析当前地址。
 */
export function syncMenuRoutes(router: Router, menus: SysMenu[]): boolean {
  const nextSignature = signatureOf(menus)
  if (nextSignature === currentSignature) return false
  for (const name of addedNames) {
    if (router.hasRoute(name)) router.removeRoute(name)
  }
  addedNames = []
  for (const menu of routeMenus(menus)) {
    const name = `menu-${menu.id}`
    if (menu.menuType === 2) {
      const routePath = menu.routePath as string
      if (STATIC_PAGE_PATHS.has(routePath)) continue
      const loader = pageModuleMap.get(routePath)
      const component: PageLoader = loader
        ? (namedPageModule(routePath, loader as unknown as () => Promise<{ default?: { name?: string } }>) as unknown as PageLoader)
        : () => import('@/views/error/PageNotReady.vue')
      router.addRoute('Root', {
        path: routePath,
        name,
        component,
        meta: {
          ...titleMeta(menu),
          icon: menu.icon ?? undefined,
          permission: menu.permission ?? undefined,
        },
      })
      addedNames.push(name)
      continue
    }
    router.addRoute('Root', {
      path: `ext/${menu.id}`,
      name,
      component: () => import('@/views/external/ExternalPage.vue'),
      meta: {
        ...titleMeta(menu),
        icon: menu.icon ?? undefined,
        permission: menu.permission ?? undefined,
        iframeUrl: menu.routePath as string,
      },
    })
    addedNames.push(name)
  }
  currentSignature = nextSignature
  return true
}
