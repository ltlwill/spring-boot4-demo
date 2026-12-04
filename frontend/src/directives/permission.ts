import type { App, DirectiveBinding } from 'vue'
import { useUserStore } from '@/stores/user'

/**
 * 按钮级权限指令：无权限时直接移除元素。
 *
 * 用法：
 *   v-permission="'user:add'"
 *   v-permission="['user:add', 'user:update']"  // 需同时具备
 */
export function setupDirectives(app: App): void {
  app.directive('permission', {
    mounted(el: HTMLElement, binding: DirectiveBinding<string | string[]>) {
      const required = binding.value
      if (!required || (Array.isArray(required) && required.length === 0)) {
        return
      }
      const userStore = useUserStore()
      const list = Array.isArray(required) ? required : [required]
      const allowed = list.every((permission) => userStore.hasPermission(permission))
      if (!allowed) {
        el.parentNode?.removeChild(el)
      }
    },
  })
}
