<template>
  <ol class="rtimeline">
    <li v-for="item in items" :key="item.reactionId" class="rtimeline__item">
      <span class="rtimeline__dot" :class="dotClass(item)" aria-hidden="true"></span>
      <div class="rtimeline__body">
        <div class="rtimeline__head">
          <span class="rtimeline__time mono">{{ formatDate(item.occurredAt) }}</span>
          <span class="tag" :class="severityClass(item)">{{ severityLabel(item) }}</span>
          <span v-if="item.recordStatus === 'CONFIRMED'" class="rtimeline__confirmed mono">医生已确认</span>
        </div>
        <p class="rtimeline__drug"><b>{{ item.drugName || '未关联药品' }}</b></p>
        <p class="rtimeline__desc">{{ item.symptomDesc || '未记录具体反应' }}</p>
        <p class="rtimeline__meta">
          <span>后续：{{ item.outcomeDesc || '未记录' }}</span>
          <span>来源：{{ sourceLabel(item) }}</span>
        </p>
        <div v-if="canEdit" class="rtimeline__ops">
          <button class="rtimeline__op" type="button" @click="$emit('edit', item)">编辑</button>
          <button class="rtimeline__op rtimeline__op--danger" type="button" @click="$emit('remove', item)">删除</button>
        </div>
      </div>
    </li>
  </ol>
</template>

<script setup>
import { formatDate, severityMeta } from '../utils/risk'

defineProps({
  items: { type: Array, default: () => [] },
  canEdit: { type: Boolean, default: false }
})

defineEmits(['edit', 'remove'])

function severityLabel(item) {
  return severityMeta(item.severityCode).label
}

function severityClass(item) {
  return {
    LOW: 'tag--safe',
    MEDIUM: 'tag--mid',
    HIGH: 'tag--high',
    UNKNOWN: 'tag--unknown'
  }[item.severityCode] || 'tag--unknown'
}

function dotClass(item) {
  return {
    LOW: 'rtimeline__dot--safe',
    MEDIUM: 'rtimeline__dot--mid',
    HIGH: 'rtimeline__dot--high'
  }[item.severityCode] || 'rtimeline__dot--unknown'
}

function sourceLabel(item) {
  return { USER: '本人', FAMILY: '家属', OTHER: '其他' }[item.reportSource] || '本人'
}
</script>

<style scoped>
.rtimeline {
  list-style: none;
  margin: 6px 0 0;
  padding: 0 0 0 4px;
}

.rtimeline__item {
  position: relative;
  padding: 0 0 18px 22px;
}

/* 竖向时间轴主线 */
.rtimeline__item::before {
  content: "";
  position: absolute;
  left: 5px;
  top: 14px;
  bottom: -2px;
  width: 1px;
  background: var(--line-2);
}

.rtimeline__item:last-child::before {
  display: none;
}

.rtimeline__dot {
  position: absolute;
  left: 0;
  top: 5px;
  width: 11px;
  height: 11px;
  border-radius: 50%;
  border: 2px solid var(--paper);
  box-shadow: 0 0 0 1px var(--line-2);
}

.rtimeline__dot--high { background: var(--red); }
.rtimeline__dot--mid { background: var(--amber); }
.rtimeline__dot--safe { background: var(--safe); }
.rtimeline__dot--unknown { background: var(--unknown); }

.rtimeline__head {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.rtimeline__time {
  font-size: calc(12px * var(--fs-scale));
  color: var(--ink-3);
}

.rtimeline__confirmed {
  font-size: calc(10px * var(--fs-scale));
  color: var(--safe);
  letter-spacing: 0.05em;
}

.rtimeline__drug {
  margin: 6px 0 0;
  font-size: calc(14px * var(--fs-scale));
  color: var(--ink);
}

.rtimeline__desc {
  margin: 4px 0 0;
  font-size: calc(13px * var(--fs-scale));
  line-height: 1.7;
  color: var(--ink-2);
}

.rtimeline__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 16px;
  margin: 4px 0 0;
  font-size: calc(12px * var(--fs-scale));
  color: var(--ink-3);
}

.rtimeline__ops {
  display: flex;
  gap: 12px;
  margin-top: 6px;
}

.rtimeline__op {
  background: none;
  border: none;
  padding: 0;
  cursor: pointer;
  font-size: calc(12px * var(--fs-scale));
  color: var(--ink-3);
  text-decoration: underline;
  text-underline-offset: 3px;
}

.rtimeline__op:hover { color: var(--ink); }
.rtimeline__op--danger:hover { color: var(--red-deep); }
</style>
