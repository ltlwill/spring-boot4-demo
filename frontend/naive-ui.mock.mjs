// Minimal Naive UI stand-ins for the node:test dialog contract tests, which use
// a DOM-less custom renderer. They reproduce only the semantics the dialogs rely on.
import { defineComponent, h, inject, provide } from 'vue'

const GROUP = Symbol('n-checkbox-group')

export const NModal = defineComponent({
  props: { show: Boolean },
  emits: ['update:show'],
  setup(props, { slots, emit }) {
    return () => (props.show
      ? h('dialog', { onCancel: () => emit('update:show', false) }, [slots.default?.(), slots.footer?.()])
      : null)
  },
})

export const NButton = defineComponent({
  props: { type: String, attrType: String, disabled: Boolean, loading: Boolean },
  setup(props, { slots }) {
    return () => h('button', {
      type: props.attrType ?? 'button',
      disabled: props.disabled,
    }, [slots.icon?.(), slots.default?.()])
  },
})

export const NCheckboxGroup = defineComponent({
  props: { value: { type: Array, default: () => [] }, disabled: Boolean },
  emits: ['update:value'],
  setup(props, { slots, emit }) {
    provide(GROUP, {
      get value() { return props.value },
      get disabled() { return props.disabled },
      toggle(value, checked) {
        const current = props.value ?? []
        emit('update:value', checked ? [...new Set([...current, value])] : current.filter((item) => item !== value))
      },
    })
    return () => h('div', {}, slots.default?.())
  },
})

export const NCheckbox = defineComponent({
  props: { value: null, disabled: Boolean },
  setup(props, { slots }) {
    const group = inject(GROUP, null)
    return () => h('label', {}, [
      h('input', {
        type: 'checkbox',
        value: props.value,
        checked: Boolean(group?.value?.includes(props.value)),
        disabled: props.disabled || Boolean(group?.disabled),
        onChange: (event) => group?.toggle(props.value, event.target.checked),
      }),
      slots.default?.(),
    ])
  },
})

export const NSpin = defineComponent({
  setup(_, { slots }) { return () => h('div', {}, slots.default?.()) },
})

export const NInput = defineComponent({
  props: { value: { type: String, default: '' }, placeholder: String, disabled: Boolean },
  emits: ['update:value'],
  setup(props, { slots, emit }) {
    return () => h('span', {}, [
      slots.prefix?.(),
      h('input', {
        value: props.value,
        placeholder: props.placeholder,
        disabled: props.disabled,
        onInput: (event) => emit('update:value', event.target.value),
      }),
    ])
  },
})

export const NSelect = defineComponent({
  props: { value: { type: [String, Number], default: '' }, options: { type: Array, default: () => [] }, disabled: Boolean },
  emits: ['update:value'],
  setup(props, { emit }) {
    return () => h('select', {
      value: props.value,
      disabled: props.disabled,
      onChange: (event) => emit('update:value', event.target.value),
    }, props.options.map(option => h('option', { value: option.value }, option.label)))
  },
})

export const NTag = defineComponent({
  setup(_, { slots }) { return () => h('span', {}, slots.default?.()) },
})
