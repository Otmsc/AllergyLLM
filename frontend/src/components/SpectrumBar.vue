<template>
  <div class="spectrum-strip__inner">
    <p class="spectrum-strip__label">
      <span>最近查看</span>
      <strong v-if="hasRecord">{{ drugName }}　·　{{ label }}</strong>
      <strong v-else>本次会话尚未查看结果</strong>
    </p>

    <div class="spectrum" role="img" :aria-label="ariaLabel">
      <span
        v-for="seg in segments"
        :key="seg.key"
        class="spectrum__seg"
        :class="[`seg--${seg.key}`, { 'is-active': seg.key === current }]"
        aria-hidden="true"
      ></span>
      <span class="spectrum__text mono">{{ currentLabel }}</span>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { session } from '../stores/session'

const segments = [
  { key: 'unknown', label: '未完成' },
  { key: 'low', label: '低' },
  { key: 'medium', label: '中' },
  { key: 'high', label: '高' }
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

const current = computed(() => LEVEL_KEY[session.spectrum?.level] || 'unknown')
const hasRecord = computed(() => Boolean(session.spectrum && session.spectrum.level))
const drugName = computed(() => session.spectrum?.drugName || '未知药品')
const label = computed(() => session.spectrum?.label || '未完成筛查')
const currentLabel = computed(
  () => segments.find((item) => item.key === current.value)?.label || '未完成'
)

const ariaLabel = computed(() => {
  if (!hasRecord.value) {
    return '最近查看：本次会话尚未查看结果。四档标尺依次为未完成、低、中、高。'
  }
  return `最近查看：${drugName.value}，结论为${label.value}。`
})
</script>

<style scoped>
.spectrum {
  display: flex;
  align-items: center;
  gap: 4px;
  flex: none;
}

.spectrum__seg {
  width: 26px;
  height: 3px;
  background: var(--line);
}

.seg--unknown {
  --seg-color: var(--unknown);
}

.seg--low {
  --seg-color: var(--amber);
}

.seg--medium {
  --seg-color: var(--amber);
}

.seg--high {
  --seg-color: var(--red);
}

.spectrum__seg.is-active {
  background: var(--seg-color);
}

.spectrum__text {
  margin-left: 6px;
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.06em;
  color: var(--ink-3);
}

@media (max-width: 767px) {
  .spectrum__seg {
    width: 18px;
  }

  .spectrum__text {
    display: none;
  }
}
</style>
