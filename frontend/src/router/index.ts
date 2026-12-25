import { createRouter, createWebHistory } from 'vue-router'
import NProgress from 'nprogress'
import 'nprogress/nprogress.css'
import { constantRoutes } from './routes'
import { syncMenuRoutes } from './menu-routes'
import { useUserStore } from '@/stores/user'
import { hasToken } from '@/utils/auth'
import { refreshAccess, resolveAccessRedirect } from '@/utils/access'
import { isAuthFlowAbort, markAppReady } from '@/utils/auth-recovery'
import { STORAGE_KEYS } from '@/utils/storage'

NProgress.configure({ showSpinner: false })

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: constantRoutes,
})

const WHITE_LIST = ['/login', '/403', '/404']

function readLastAllowedPath(): string {
  if (typeof sessionStorage === 'undefined') return ''
  try {
    return sessionStorage.getItem(STORAGE_KEYS.lastRoutePath) ?? ''
  } catch {
    return ''
  }
}

function rememberAllowedPath(path: string): void {
  if (typeof sessionStorage === 'undefined') return
  try {
    sessionStorage.setItem(STORAGE_KEYS.lastRoutePath, path)
  } catch {
    // Storage can be unavailable in privacy mode; route refresh still works without it.
  }
}

function forgetAllowedPath(): void {
  if (typeof sessionStorage === 'undefined') return
  try {
    sessionStorage.removeItem(STORAGE_KEYS.lastRoutePath)
  } catch {
    // Ignore unavailable storage.
  }
}

router.beforeEach(async (to) => {
  NProgress.start()

  if (WHITE_LIST.includes(to.path) || to.meta.public === true) {
    return true
  }

  if (!hasToken()) {
    forgetAllowedPath()
    return { path: '/login', query: { redirect: to.fullPath } }
  }

  const userStore = useUserStore()
  try {
    await refreshAccess(userStore)
  } catch (error) {
    // 取消重新登录或即将跳转登录页时中止本次导航，保留当前页面及未提交内容
    if (isAuthFlowAbort(error)) return false
    if (!hasToken()) {
      userStore.reset()
      return { path: '/login', query: { redirect: to.fullPath } }
    }
    // A network error must not log a valid session out or cause a redirect loop.
    return { path: '/403' }
  }

  // 动态路由按菜单树重建后，当前地址需要重新解析一次（首屏深链、菜单增删后）
  if (syncMenuRoutes(router, userStore.menus)) {
    return { path: to.fullPath, replace: true }
  }

  const redirect = resolveAccessRedirect({
    path: to.path,
    name: to.name,
    meta: to.meta,
    menus: userStore.menus,
    hasPermission: permission => userStore.hasPermission(permission),
    lastAllowedPath: readLastAllowedPath(),
  })
  if (redirect) {
    return { path: redirect, replace: true }
  }
  if (to.name !== 'NotFound' && to.path !== '/no-access') {
    rememberAllowedPath(to.path)
  }
  return true
})

router.afterEach(() => {
  markAppReady()
  NProgress.done()
})

export default router
