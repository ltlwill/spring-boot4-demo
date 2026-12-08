import { createRouter, createWebHistory } from 'vue-router'
import NProgress from 'nprogress'
import 'nprogress/nprogress.css'
import { constantRoutes } from './routes'
import { syncMenuRoutes } from './menu-routes'
import { useUserStore } from '@/stores/user'
import { hasToken } from '@/utils/auth'
import { firstMenuPath, hasMenuRoute } from '@/utils/menu-management'
import { refreshAccess } from '@/utils/access'

NProgress.configure({ showSpinner: false })

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: constantRoutes,
})

const WHITE_LIST = ['/login', '/403', '/404']

router.beforeEach(async (to) => {
  NProgress.start()

  if (WHITE_LIST.includes(to.path) || to.meta.public === true) {
    return true
  }

  if (!hasToken()) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }

  const userStore = useUserStore()
  try {
    await refreshAccess(userStore)
  } catch {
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

  if (to.meta.permission && !userStore.hasPermission(to.meta.permission)) {
    return { path: '/403' }
  }

  // 首页是静态路由，同样受「菜单即权限」约束：未授权首页时落到第一个可用菜单
  if (to.name === 'Dashboard' && !hasMenuRoute(userStore.menus, 'dashboard')) {
    return { path: firstMenuPath(userStore.menus) ?? '/no-access' }
  }

  return true
})

router.afterEach(() => {
  NProgress.done()
})

export default router
