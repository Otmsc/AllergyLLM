<template>
  <section v-if="analysis" class="sym" :class="`sym--${tone}`" aria-label="症状分析结果">
    <header class="sym__head">
      <p class="sym__cap mono">SYMPTOM · 用药后症状分析</p>
      <p class="sym__level">{{ levelText }}</p>
      <p class="sym__reason">{{ analysis.triageReason }}</p>
      <p v-if="analysis.advice?.urgency || analysis.advice?.department" class="sym__urgency">
        {{ analysis.advice?.urgency }} · 建议就诊：{{ analysis.advice?.department }}
      </p>
    </header>

    <div v-if="(analysis.suspectedDrugs || []).length || (analysis.suspectedTriggers || []).length" class="sym__block">
      <h3>可能相关的线索</h3>
      <ul class="sym__list">
        <li v-for="d in analysis.suspectedDrugs || []" :key="'d-' + d.drugName">
          <b>{{ d.drugName }}</b>
          <span class="sym__tag">{{ d.likelihood }}</span>
          <span class="sym__basis">{{ d.basis }}</span>
        </li>
        <li v-for="t in analysis.suspectedTriggers || []" :key="'a-' + t.allergenName">
          <b>{{ t.allergenName }}</b>
          <span class="sym__tag">{{ t.likelihood }}</span>
          <span class="sym__basis">{{ t.basis }}</span>
        </li>
      </ul>
    </div>

    <div v-if="(analysis.limitations || []).length" class="sym__block sym__block--gap">
      <h3>信息不足说明</h3>
      <ul class="sym__limits">
        <li v-for="(item, idx) in analysis.limitations" :key="'l-' + idx">
          <template v-if="item.missing"><b>缺少：</b>{{ item.missing }}<br /></template>
          <template v-if="item.impact"><b>影响：</b>{{ item.impact }}<br /></template>
          <template v-if="item.suggestion"><b>建议：</b>{{ item.suggestion }}</template>
        </li>
      </ul>
    </div>

    <div v-if="(analysis.advice?.selfCare || []).length" class="sym__block">
      <h3>就医与自我护理建议</h3>
      <ul class="sym__list">
        <li v-for="item in analysis.advice.selfCare" :key="item">{{ item }}</li>
      </ul>
    </div>

    <div v-if="(analysis.advice?.redFlags || []).length" class="sym__block">
      <h3>出现以下情况立即就医</h3>
      <ul class="sym__list sym__list--red">
        <li v-for="item in analysis.advice.redFlags" :key="item">{{ item }}</li>
      </ul>
    </div>

    <div v-if="(analysis.missingInfo || []).length" class="sym__block">
      <h3>建议补充的信息</h3>
      <ul class="sym__list sym__list--muted">
        <li v-for="item in analysis.missingInfo" :key="item">{{ item }}</li>
      </ul>
    </div>

    <p v-if="analysis.disclaimer" class="sym__disclaimer">{{ analysis.disclaimer }}</p>
  </section>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  analysis: { type: Object, default: null }
})

const tone = computed(() => {
  const level = props.analysis?.triageLevel
  if (level === 'EMERGENCY') return 'emergency'
  if (level === 'URGENT') return 'urgent'
  return 'routine'
})

const levelText = computed(() => {
  if (tone.value === 'emergency') return '立即就医 · 紧急'
  if (tone.value === 'urgent') return '尽快就医'
  return '可先观察，必要时门诊'
})
</script>

<style scoped>
.sym {
  margin-top: 14px;
  padding: 16px 18px;
  border: 1px solid var(--line);
  border-left: 4px solid var(--safe);
  border-radius: 4px;
  background: var(--card);
}

.sym--emergency {
  border-left-color: var(--red);
  background: var(--red-wash);
}

.sym--urgent {
  border-left-color: var(--amber);
  background: var(--amber-wash);
}

.sym--routine {
  border-left-color: var(--safe);
}

.sym__cap {
  margin: 0 0 4px;
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.14em;
  color: var(--ink-3);
}

.sym__level {
  margin: 0 0 4px;
  font-family: var(--f-display);
  font-size: calc(20px * var(--fs-scale));
  font-weight: 700;
}

.sym--emergency .sym__level {
  color: var(--red-deep);
}

.sym__reason {
  margin: 0 0 4px;
  color: var(--ink-2);
}

.sym__urgency {
  margin: 0;
  font-weight: 600;
}

.sym__block {
  margin-top: 14px;
}

.sym__block h3 {
  margin: 0 0 6px;
  font-size: calc(14px * var(--fs-scale));
  color: var(--ink);
}

.sym__block--gap {
  padding: 10px 12px;
  border-radius: 4px;
  background: var(--amber-wash);
  border: 1px dashed var(--amber);
}

.sym__list,
.sym__limits {
  margin: 0;
  padding-left: 20px;
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: calc(13px * var(--fs-scale));
}

.sym__list--red li {
  color: var(--red-deep);
  font-weight: 600;
}

.sym__list--muted li {
  color: var(--ink-3);
}

.sym__limits li {
  line-height: 1.6;
}

.sym__tag {
  display: inline-block;
  margin-left: 8px;
  padding: 1px 8px;
  border-radius: 999px;
  border: 1px solid var(--line-2);
  font-size: calc(11px * var(--fs-scale));
  color: var(--ink-2);
}

.sym__basis {
  display: block;
  color: var(--ink-3);
  font-size: calc(12px * var(--fs-scale));
}

.sym__disclaimer {
  margin: 14px 0 0;
  padding-top: 10px;
  border-top: 1px dashed var(--line);
  color: var(--ink-3);
  font-size: calc(12px * var(--fs-scale));
  line-height: 1.6;
}
</style>
