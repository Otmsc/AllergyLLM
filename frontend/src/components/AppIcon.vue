<template>
  <span class="ic">
    <svg
      :width="width"
      :height="height"
      :viewBox="`0 0 ${def.w} ${def.h}`"
      aria-hidden="true"
      focusable="false"
      style="display: block"
      v-html="def.d"
    />
  </span>
</template>

<script setup>
import { computed } from 'vue'
import { ICONS } from '../icons/icons'

const props = defineProps({
  name: { type: String, required: true },
  w: { type: [Number, String], default: 0 },
  h: { type: [Number, String], default: 0 }
})

const def = computed(() => ICONS[props.name] || { w: 16, h: 16, d: '' })
const width = computed(() => Number(props.w) || def.value.w)
const height = computed(() => Number(props.h) || def.value.h)
</script>
