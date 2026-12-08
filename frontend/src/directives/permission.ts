import { ref } from 'vue'
import type { App, DirectiveBinding, Ref } from 'vue'
import { useUserStore } from '@/stores/user'
import { bindPermissionVisibility } from '@/utils/access'

/** Reactive, reversible button authorization. Arrays require every permission. */
export function setupDirectives(app: App): void {
  const bindings = new WeakMap<HTMLElement, { required: Ref<string | string[]>; stop: () => void }>()
  app.directive('permission', {
    mounted(el: HTMLElement, binding: DirectiveBinding<string | string[]>) {
      const required = ref(binding.value)
      const store = useUserStore()
      const stop = bindPermissionVisibility(el, () => required.value, permission => store.hasPermission(permission))
      bindings.set(el, { required, stop })
    },
    updated(el: HTMLElement, binding: DirectiveBinding<string | string[]>) {
      const state = bindings.get(el)
      if (state) state.required.value = binding.value
    },
    beforeUnmount(el: HTMLElement) {
      bindings.get(el)?.stop()
      bindings.delete(el)
    },
  })
}
