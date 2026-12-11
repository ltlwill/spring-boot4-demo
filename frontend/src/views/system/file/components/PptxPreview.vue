<script setup lang="ts">
import VueOfficePptx from '@vue-office/pptx'

defineProps<{ src: string }>()
const emit = defineEmits<{ rendered: []; error: [] }>()
</script>

<template>
  <div class="h-full w-full overflow-auto bg-white">
    <VueOfficePptx
      :src="src"
      class="w-full"
      @rendered="emit('rendered')"
      @error="emit('error')"
    />
  </div>
</template>
