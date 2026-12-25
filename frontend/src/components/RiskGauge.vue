<template>
  <div class="gauge" role="img" :aria-label="ariaLabel">
    <div class="gauge__scale">
      <div
        v-for="seg in segments"
        :key="seg.key"
        class="gauge__cell"
        :class="[`cell--${seg.key}`, { 'is-active': seg.key === current }]"
      >
        <span class="gauge__pointer" aria-hidden="true"></span>
        <span class="gauge__label">{{ seg.label }}</span>
        <span class="gauge__glyph" aria-hidden="true" v-html="seg.glyph"></span>
        <span class="gauge__bar" aria-hidden="true"></span>
      </div>
    </div>
    <p v-if="note" class="gauge__note">{{ note }}</p>
  </div>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  level: { type: String, default: 'UNKNOWN' },
  note: { type: String, default: '' }
})

const segments = [
  {
    key: 'unknown',
    label: '未完成',
    glyph:
      '<svg viewBox="0 0 16 16" fill="none"><circle cx="8" cy="8" r="6" stroke="currentColor" stroke-width="1.6" stroke-dasharray="2.6 2.2"/></svg>'
  },
  {
    key: 'low',
    label: '低',
    glyph:
      '<svg viewBox="0 0 16 16" fill="none"><path d="M8 2.2 13.8 8 8 13.8 2.2 8Z" stroke="currentColor" stroke-width="1.6" stroke-linejoin="round"/></svg>'
  },
  {
    key: 'medium',
    label: '中',
    glyph:
      '<svg viewBox="0 0 16 16" fill="none"><path d="M8 2.6 14 13.4H2Z" stroke="currentColor" stroke-width="1.6" stroke-linejoin="round"/></svg>'
  },
  {
    key: 'high',
    label: '高',
    glyph:
      '<svg viewBox="0 0 16 16"><path d="M5 1.4h6l3.6 3.6v6L12.6 14.6H5L1.4 11V5Z" fill="currentColor"/></svg>'
  }
]

const LEVEL_KEY = {
  HIGH: 'high',
  MEDIUM: 'medium',
  LOW: 'low',
  UNKNOWN: 'unknown',
  red: 'high',
  orange: 'medium',
  yellow: 'low',
  gray: 'unknown'
}

const current = computed(() => LEVEL_KEY[props.level] || 'unknown')

const ariaLabel = computed(() => {
  const name = segments.find((item) => item.key === current.value)?.label || '未完成'
  return `四档风险标尺：当前档位为${name}。依次为未完成、低、中、高。`
})
</script>

<style scoped>
.gauge {
  width: 100%;
}

.gauge__scale {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 8px;
}

.gauge__cell {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  color: var(--ink-4);
}

.gauge__pointer {
  width: 0;
  height: 0;
  border-left: 4px solid transparent;
  border-right: 4px solid transparent;
  border-top: 5px solid currentColor;
  opacity: 0;
  min-height: 5px;
}

.gauge__label {
  font-family: var(--font-mono);
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.06em;
  line-height: 1.3;
  color: var(--ink-3);
}

.gauge__glyph {
  display: grid;
  place-items: center;
  width: 16px;
  height: 16px;
}

.gauge__glyph :deep(svg) {
  width: 16px;
  height: 16px;
  display: block;
}

.gauge__bar {
  width: 100%;
  height: 6px;
  border-radius: var(--radius-pill);
  background: var(--rule);
}

.gauge__cell.is-active .gauge__pointer {
  opacity: 1;
}

.gauge__cell.is-active .gauge__label {
  color: currentColor;
  font-weight: 600;
}

.gauge__cell.is-active .gauge__bar {
  background: currentColor;
}

.cell--unknown {
  color: var(--risk-unknown);
}

.cell--low {
  color: var(--risk-low);
}

.cell--medium {
  color: var(--risk-medium);
}

.cell--high {
  color: var(--risk-high);
}

.gauge__note {
  margin-top: 8px;
  font-family: var(--font-mono);
  font-size: calc(11px * var(--fs-scale));
  letter-spacing: 0.02em;
  color: var(--ink-3);
}

@media (max-width: 479px) {
  .gauge__scale {
    gap: 5px;
  }

  .gauge__note {
    font-size: calc(10px * var(--fs-scale));
  }
}
</style>
