import { createRouter, createWebHistory } from 'vue-router'
import NProgress from 'nprogress'
import 'nprogress/nprogress.css'
import { constantRoutes } from './routes'
import { useUserStore } from '@/stores/user'
import { hasToken } from '@/utils/auth'

NProgress.configure({ showSpinner: false })

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: constantRoutes,
})

const WHITE_LIST = ['/login', '/403', '/404']

router.beforeEach(async (to) => {
  NProgress.start()

  const isPublic = WHITE_LIST.includes(to.path) || to.meta.public === true
  if (isPublic) {
    return true
  }

  if (!hasToken()) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }

  const userStore = useUserStore()
  // 刷新页面后内存中的权限为空，需重新拉取用户信息
  if (userStore.permissions.length === 0) {
    try {
      await userStore.fetchInfo()
    } catch {
      userStore.reset()
      return { path: '/login', query: { redirect: to.fullPath } }
    }
  }

  if (to.meta.permission && !userStore.hasPermission(to.meta.permission)) {
    return { path: '/403' }
  }

  return true
})

router.afterEach((to) => {
  const base = import.meta.env.VITE_APP_TITLE || '管理后台'
  document.title = to.meta.title ? `${to.meta.title} - ${base}` : base
  NProgress.done()
})

export default router
