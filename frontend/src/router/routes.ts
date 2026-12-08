import type { RouteRecordRaw } from 'vue-router'
import type { MessageKey } from '@/i18n'
import { namedPageModule } from '@/utils/page-cache'

declare module 'vue-router' {
  interface RouteMeta {
    titleKey?: MessageKey
    /** 无国际化键的菜单直接用名称作为标题 */
    title?: string
    /** 无国际化键的菜单在英文界面显示的标题 */
    titleEn?: string
    icon?: string
    /** 是否免登录访问 */
    public?: boolean
    /** 访问该路由所需的权限码，如 user:list */
    permission?: string
    /** 是否在侧边菜单中隐藏 */
    hidden?: boolean
    /** 外链菜单在页内 iframe 打开的地址 */
    iframeUrl?: string
  }
}

export const constantRoutes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/login/index.vue'),
    meta: { titleKey: 'menu.login', public: true, hidden: true },
  },
  {
    path: '/',
    name: 'Root',
    component: () => import('@/layout/index.vue'),
    redirect: '/dashboard',
    children: [
      {
        path: 'dashboard',
        name: 'Dashboard',
        component: namedPageModule('dashboard', () => import('@/views/dashboard/index.vue')),
        meta: { titleKey: 'menu.dashboard', icon: 'home' },
      },
    ],
  },
  {
    path: '/403',
    name: 'Forbidden',
    component: () => import('@/views/error/403.vue'),
    meta: { titleKey: 'menu.forbidden', public: true, hidden: true },
  },
  {
    // 账号未分配任何菜单权限时的友好提示页（需登录态，以便刷新权限或退出）
    path: '/no-access',
    name: 'NoAccess',
    component: () => import('@/views/error/NoAccess.vue'),
    meta: { titleKey: 'error.noAccessTitle', hidden: true },
  },
  {
    path: '/:pathMatch(.*)*',
    name: 'NotFound',
    component: () => import('@/views/error/404.vue'),
    meta: { titleKey: 'menu.notFound', hidden: true },
  },
]
