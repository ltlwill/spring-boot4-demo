<script setup lang="ts">
import VueOfficeExcel from '@vue-office/excel'
import '@vue-office/excel/lib/index.css'

defineProps<{ src: string }>()
const emit = defineEmits<{ rendered: []; error: [] }>()

const options = { minColLength: 0, minRowLength: 0 }
</script>

<template>
  <div class="h-full w-full overflow-auto bg-white">
    <VueOfficeExcel
      :src="src"
      :options="options"
      class="w-full"
      @rendered="emit('rendered')"
      @error="emit('error')"
    />
  </div>
</template>
