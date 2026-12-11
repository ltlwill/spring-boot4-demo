<script setup lang="ts">
import VueOfficeDocx from '@vue-office/docx'
import '@vue-office/docx/lib/index.css'

defineProps<{ src: string }>()
const emit = defineEmits<{ rendered: []; error: [] }>()
</script>

<template>
  <div class="h-full w-full overflow-auto bg-white">
    <VueOfficeDocx
      :src="src"
      class="w-full"
      @rendered="emit('rendered')"
      @error="emit('error')"
    />
  </div>
</template>
