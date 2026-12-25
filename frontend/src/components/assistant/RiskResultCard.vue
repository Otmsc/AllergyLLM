<template>
  <section v-if="view" class="risk-card sheet" :class="'risk-card--' + tone">
    <header class="risk-card__head">
      <div class="risk-card__titles">
        <p class="risk-card__cap mono">RISK SCREENING · 规则引擎结果</p>
        <h3 class="risk-card__drug">{{ view.drugName || '未记录药品' }}</h3>
        <p v-if="time" class="risk-card__time mono">{{ time }}</p>
      </div>
      <span class="risk-card__badge mono" :class="'risk-card__badge--' + tone">
        {{ stateLabel }}
      </span>
    </header>

    <div class="risk-card__line">
      <span class="mono risk-card__key">风险等级</span>
      <span class="risk-card__level" :class="'risk-card__level--' + tone">
        {{ levelLabel }}（{{ view.riskLevel || 'UNKNOWN' }}）
      </span>
      <span v-if="view.matchedCount != null" class="mono risk-card__key">命中 {{ view.matchedCount }} 条</span>
    </div>

    <p class="risk-card__summary">{{ view.resultSummary || view.riskStateText || '—' }}</p>

    <div v-if="view.hits && view.hits.length" class="risk-card__hits">
      <p class="mono risk-card__key">命中成分 · 关联过敏原</p>
      <ul>
        <li v-for="(hit, index) in view.hits" :key="index" class="risk-card__hit">
          <div class="risk-card__pair">
            <b>{{ hit.ingredientName || '未记录成分' }}</b>
            <span class="risk-card__arrow mono" aria-hidden="true">→</span>
            <b>{{ hit.allergenName || '未记录过敏原' }}</b>
            <span class="risk-card__tag mono">{{ matchTypeLabel(hit.matchType) }}</span>
          </div>
          <p v-if="hit.matchBasis" class="risk-card__basis">依据：{{ hit.matchBasis }}</p>
          <p v-if="hit.sourceTitle" class="risk-card__basis mono">来源：{{ hit.sourceTitle }}</p>
        </li>
      </ul>
    </div>

    <p v-if="view.unknownInfo" class="risk-card__unknown">
      <b>需要进一步核实：</b>{{ view.unknownInfo }}
    </p>

    <p class="risk-card__next">
      {{ view.nextStep || '建议咨询医生或药师后再用药。' }}
    </p>
  </section>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  details: { type: Object, default: null },
  result: { type: Object, default: null },
  time: { type: String, default: '' }
})

const TONE_MAP = {
  CONFIRMED_MATCH: 'high',
  NEEDS_VERIFICATION: 'medium',
  NO_KNOWN_MATCH: 'safe',
  INSUFFICIENT_INFO: 'unknown'
}

const STATE_LABELS = {
  CONFIRMED_MATCH: '已发现明确匹配',
  NEEDS_VERIFICATION: '需进一步核实',
  NO_KNOWN_MATCH: '未发现已知匹配',
  INSUFFICIENT_INFO: '信息不足'
}

const LEVEL_LABELS = {
  HIGH: '高风险',
  MEDIUM: '中风险',
  LOW: '低风险',
  UNKNOWN: '未知风险'
}

const view = computed(() => {
  const details = props.details
  if (details) return details
  if (props.result) {
    // 仅有 RiskResultView（老消息）时的降级展示
    return {
      drugName: props.result.drugName,
      riskLevel: props.result.riskLevel,
      resultSummary: props.result.resultSummary,
      matchedCount: props.result.matchedCount,
      riskState: props.result.matchStatus === 'MATCHED' ? 'CONFIRMED_MATCH'
        : props.result.matchStatus === 'NOT_FOUND' || props.result.matchStatus === 'NO_KNOWN_MATCH'
          ? 'NO_KNOWN_MATCH' : 'INSUFFICIENT_INFO',
      riskStateText: props.result.resultSummary,
      hits: []
    }
  }
  return null
})

const tone = computed(() => TONE_MAP[view.value?.riskState] || 'unknown')

const stateLabel = computed(() => {
  if (!view.value) return ''
  if (view.value.riskState === 'NO_KNOWN_MATCH') {
    return STATE_LABELS.NO_KNOWN_MATCH + '（≠安全）'
  }
  return STATE_LABELS[view.value.riskState] || view.value.riskState || ''
})

const levelLabel = computed(() => LEVEL_LABELS[view.value?.riskLevel] || '未知')

function matchTypeLabel(type) {
  if (type === 'DIRECT') return '直接对应'
  if (type === 'CROSS_REACTIVITY') return '交叉反应'
  return type || '已审核规则'
}
</script>

<style scoped>
.risk-card {
  margin-top: 12px;
  padding: 14px 16px;
  border: 1px solid var(--line);
  border-left-width: 4px;
  border-radius: 2px;
  background: var(--card);
}

.risk-card--high { border-left-color: var(--red); background: var(--red-wash); }
.risk-card--medium { border-left-color: var(--amber); background: var(--amber-wash); }
.risk-card--safe { border-left-color: var(--safe); background: #EDF4F0; }
.risk-card--unknown { border-left-color: var(--unknown); background: var(--unknown-wash); }

.risk-card__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.risk-card__cap {
  font-size: calc(9px * var(--fs-scale));
  letter-spacing: 0.12em;
  color: var(--ink-3);
}

.risk-card__drug {
  margin-top: 4px;
  font-family: var(--f-display);
  font-size: calc(18px * var(--fs-scale));
  color: var(--ink);
}

.risk-card__time {
  margin-top: 3px;
  font-size: calc(9.5px * var(--fs-scale));
  color: var(--ink-3);
}

.risk-card__badge {
  flex: none;
  padding: 4px 8px;
  border: 1px solid currentColor;
  border-radius: 2px;
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.06em;
  white-space: nowrap;
}

.risk-card__badge--high { color: var(--red-deep); }
.risk-card__badge--medium { color: #7C4E0C; }
.risk-card__badge--safe { color: var(--safe); }
.risk-card__badge--unknown { color: var(--ink-3); }

.risk-card__line {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-top: 12px;
  padding-top: 10px;
  border-top: 1px dashed var(--line);
}

.risk-card__key {
  font-size: calc(9.5px * var(--fs-scale));
  letter-spacing: 0.08em;
  color: var(--ink-3);
}

.risk-card__level {
  font-size: calc(13px * var(--fs-scale));
  font-weight: 600;
}

.risk-card__level--high { color: var(--red-deep); }
.risk-card__level--medium { color: #7C4E0C; }
.risk-card__level--safe { color: var(--safe); }
.risk-card__level--unknown { color: var(--ink-3); }

.risk-card__summary {
  margin-top: 8px;
  font-size: calc(12.5px * var(--fs-scale));
  line-height: 1.75;
  color: var(--ink-2);
}

.risk-card__hits {
  margin-top: 10px;
}

.risk-card__hits ul {
  margin-top: 6px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.risk-card__hit {
  padding: 9px 11px;
  border: 1px solid var(--line);
  border-radius: 2px;
  background: var(--paper);
}

.risk-card__pair {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  font-size: calc(13px * var(--fs-scale));
}

.risk-card__pair b {
  color: var(--ink);
}

.risk-card__arrow {
  color: var(--ink-3);
}

.risk-card__tag {
  padding: 1px 6px;
  border: 1px solid var(--line-2);
  border-radius: 2px;
  font-size: calc(9px * var(--fs-scale));
  color: var(--ink-3);
}

.risk-card__basis {
  margin-top: 5px;
  font-size: calc(11px * var(--fs-scale));
  line-height: 1.6;
  color: var(--ink-3);
}

.risk-card__unknown {
  margin-top: 10px;
  padding: 8px 10px;
  border-left: 2px solid var(--amber);
  background: var(--amber-wash);
  font-size: calc(11.5px * var(--fs-scale));
  line-height: 1.7;
  color: #7C4E0C;
}

.risk-card__next {
  margin-top: 10px;
  font-size: calc(12.5px * var(--fs-scale));
  line-height: 1.75;
  color: var(--ink-2);
}

.risk-card__note {
  margin-top: 10px;
  padding-top: 8px;
  border-top: 1px dashed var(--line);
  font-size: calc(9px * var(--fs-scale));
  letter-spacing: 0.06em;
  color: var(--ink-3);
}
</style>
