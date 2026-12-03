<template>
  <span class="dose" :class="variant">
    <svg
      v-if="shape === 'capsule'"
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      stroke-width="1.6"
      stroke-linecap="round"
    >
      <rect x="3" y="8.6" width="18" height="6.8" rx="3.4" />
      <path d="M12 8.6v6.8" />
    </svg>
    <svg
      v-else-if="shape === 'powder'"
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      stroke-width="1.6"
      stroke-linejoin="round"
    >
      <path d="M6.2 3.6h11.6l-1.4 16.8H7.6z" />
      <path d="M8.6 8.4h6.8" />
    </svg>
    <svg v-else viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6">
      <circle cx="12" cy="12" r="7.6" />
      <path d="M4.6 12h14.8" />
    </svg>
  </span>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  form: { type: String, default: '' },
  tone: { type: String, default: 'brand' }
})

// 剂型只决定图形，不做风险暗示；风险色调由 tone 单独传入
const shape = computed(() => {
  const text = props.form || ''
  if (text.includes('胶囊')) return 'capsule'
  if (text.includes('颗粒') || text.includes('散') || text.includes('袋')) return 'powder'
  return 'tablet'
})

const variant = computed(() => {
  if (props.tone === 'orange') return 'dose--orange'
  if (props.tone === 'gray') return 'dose--gray'
  return ''
})
</script>

<style scoped>
.dose {
  display: inline-grid;
  place-items: center;
  width: 34px;
  height: 34px;
  border: 1px solid var(--line-2);
  border-radius: 2px;
  background: var(--card);
  color: var(--ink-2);
}

.dose svg {
  width: 22px;
  height: 22px;
}

.dose--orange {
  border-color: rgba(169, 111, 22, 0.45);
  background: var(--amber-wash);
  color: var(--amber);
}

.dose--gray {
  border-color: var(--line-2);
  background: var(--unknown-wash);
  color: var(--unknown);
}
</style>
