<template>
  <div v-if="modelValue" class="evdr" role="dialog" aria-modal="true" aria-label="证据与分析">
    <div class="evdr__mask" @click="close" />
    <aside class="evdr__panel">
      <header class="evdr__head">
        <div>
          <p class="evdr__eyebrow mono">EVIDENCE &amp; ANALYSIS · 证据与分析</p>
          <h2 class="evdr__title">{{ bundle?.title || '证据与分析' }}</h2>
          <p v-if="bundle?.subtitle" class="evdr__sub">{{ bundle.subtitle }}</p>
        </div>
        <button class="evdr__close" type="button" aria-label="关闭" @click="close">×</button>
      </header>

      <div v-if="!bundle" class="evdr__empty">正在整理证据…</div>

      <div v-else class="evdr__body">
        <section class="evdr-card evdr-card--main">
          <p class="evdr__cap mono">结论如何产生</p>
          <div class="evdr__conclusion">
            <span v-if="bundle.riskLevel" class="tag" :class="riskTagClass">{{ riskText(bundle.riskLevel) }}</span>
            <strong>{{ bundle.conclusionTitle }}</strong>
          </div>
          <p v-if="bundle.summary" class="evdr__summary">{{ bundle.summary }}</p>
          <p class="evdr__byline mono">{{ bundle.generatedBy }}<template v-if="bundle.createdAt"> · {{ formatTime(bundle.createdAt) }}</template></p>
        </section>

        <section v-if="bundle.inputs && bundle.inputs.length" class="evdr-card">
          <p class="evdr__cap mono">判定输入</p>
          <dl class="evdr__inputs">
            <div v-for="item in bundle.inputs" :key="item.label">
              <dt>{{ item.label }}</dt>
              <dd>{{ item.value || '—' }}</dd>
            </div>
          </dl>
        </section>

        <section class="evdr-card">
          <p class="evdr__cap mono">判定链 · 命中规则与来源</p>
          <div v-if="!bundle.items || !bundle.items.length" class="evdr__empty-inline">
            本次没有命中已审核规则。未命中不代表确认安全，请核实药品成分与过敏史。
          </div>
          <article v-for="(it, idx) in bundle.items" :key="idx" class="evdr-item" :class="{ 'is-focus': focusIndex === idx }">
            <header class="evdr-item__head">
              <span class="mono evdr-item__no">#{{ idx + 1 }}</span>
              <span class="evdr-item__chain">
                <b>{{ it.ingredientName || '未记录成分' }}</b>
                <span class="mono evdr-item__arrow">→</span>
                <b>{{ it.allergenName || '未记录过敏原' }}</b>
              </span>
              <span class="tag" :class="riskTagClass(it.riskLevel)">{{ riskText(it.riskLevel) }}</span>
            </header>
            <div class="evdr-item__tags">
              <span class="tag tag--unknown">{{ matchText(it.matchType) }}</span>
              <span class="tag" :class="it.evidenceLevel ? 'tag--ok' : 'tag--off'">{{ evidenceLevelText(it.evidenceLevel) }}</span>
              <span v-if="it.source?.verifiedStatus" class="tag" :class="verifiedTagClass(it.source.verifiedStatus)">{{ sourceVerifiedText(it.source.verifiedStatus) }}</span>
              <span v-if="it.allergyRecord" class="evdr-item__meta mono">档案过敏记录：{{ it.allergyRecord }}</span>
            </div>
            <dl class="evdr-item__fields">
              <div>
                <dt>匹配依据</dt>
                <dd>{{ it.matchBasis || '规则库未提供文字依据' }}</dd>
              </div>
              <div v-if="it.reason && it.reason !== it.matchBasis">
                <dt>判定说明</dt>
                <dd>{{ it.reason }}</dd>
              </div>
              <div v-if="it.source">
                <dt>来源文档</dt>
                <dd>
                  <b>{{ it.source.name || it.source.documentTitle || '未记录来源' }}</b>
                  <span class="evdr-item__meta">
                    <template v-if="it.source.type"> · {{ it.source.type }}</template>
                    <template v-if="it.source.publisher"> · {{ it.source.publisher }}</template>
                    <template v-if="it.source.documentTitle && it.source.documentTitle !== it.source.name"> · {{ it.source.documentTitle }}</template>
                    <template v-if="it.source.documentNo"> · {{ it.source.documentNo }}</template>
                    <template v-if="it.source.revisionDate"> · 修订 {{ it.source.revisionDate }}</template>
                  </span>
                  <a v-if="it.source.url" class="evdr__link" :href="it.source.url" target="_blank" rel="noopener noreferrer">查看来源链接 ↗</a>
                </dd>
              </div>
              <div v-if="it.source?.reviewStatus || it.source?.reviewedByName || it.source?.reviewedAt">
                <dt>审核记录</dt>
                <dd>
                  {{ it.source.reviewStatus || '—' }}
                  <template v-if="it.source.reviewedByName"> · 审核人 {{ it.source.reviewedByName }}</template>
                  <template v-if="it.source.reviewedAt"> · {{ formatTime(it.source.reviewedAt) }}</template>
                </dd>
              </div>
              <div v-if="it.evidenceQuote">
                <dt>原文摘录</dt>
                <dd class="evdr-quote">“{{ it.evidenceQuote }}”</dd>
              </div>
              <div v-if="it.evidenceLocator">
                <dt>原文定位</dt>
                <dd class="mono">{{ it.evidenceLocator }}</dd>
              </div>
            </dl>
          </article>
        </section>

        <section v-if="bundle.gaps && bundle.gaps.length" class="evdr-card evdr-card--warn">
          <p class="evdr__cap mono">数据与证据缺口（如实提示）</p>
          <ul class="evdr-gaps">
            <li v-for="(gap, idx) in bundle.gaps" :key="idx">
              <span class="tag" :class="gapTagClass(gap.severity)">{{ gap.severity || 'LOW' }}</span>
              <span>{{ gap.message || gap }}</span>
            </li>
          </ul>
        </section>

        <section v-if="bundle.ai" class="evdr-card">
          <p class="evdr__cap mono">AI 分析与调用轨迹（AI 不参与风险等级判定）</p>
          <dl class="evdr__inputs">
            <div>
              <dt>回答来源</dt>
              <dd>{{ bundle.ai.answerSource || '—' }}</dd>
            </div>
            <div v-if="bundle.ai.unknownInfo">
              <dt>需进一步核实</dt>
              <dd>{{ bundle.ai.unknownInfo }}</dd>
            </div>
            <div v-if="bundle.ai.nextStep">
              <dt>建议下一步</dt>
              <dd>{{ bundle.ai.nextStep }}</dd>
            </div>
          </dl>
          <template v-if="bundle.ai.toolCalls && bundle.ai.toolCalls.length">
            <p class="evdr__subcap mono">工具调用</p>
            <ul class="evdr-tools">
              <li v-for="(call, idx) in bundle.ai.toolCalls" :key="idx">
                <b class="mono">{{ call.name }}</b>
                <span v-if="call.status" class="tag tag--off">{{ call.status }}</span>
                <span v-if="call.durationMs != null" class="evdr-item__meta mono">{{ call.durationMs }}ms</span>
                <p v-if="call.summary" class="evdr-tools__sum">{{ call.summary }}</p>
                <pre v-if="call.args" class="evdr-tools__args mono">{{ prettyJson(call.args) }}</pre>
              </li>
            </ul>
          </template>
          <template v-if="bundle.ai.evidence && bundle.ai.evidence.length">
            <p class="evdr__subcap mono">检索证据</p>
            <ul class="evdr-evidences">
              <li v-for="(ev, idx) in bundle.ai.evidence" :key="idx">
                <b>{{ ev.title || '未命名来源' }}</b>
                <span class="evdr-item__meta"> · {{ ev.sourceName || '未记录来源' }}{{ ev.sourceType ? ' · ' + ev.sourceType : '' }}{{ ev.formal ? ' · 已核验' : ' · 待核实' }}</span>
                <p v-if="ev.snippet" class="evdr-item__meta">{{ ev.snippet }}</p>
                <a v-if="ev.url" class="evdr__link" :href="ev.url" target="_blank" rel="noopener noreferrer">查看来源 ↗</a>
              </li>
            </ul>
          </template>
          <p v-if="!bundle.ai.toolCalls?.length && !bundle.ai.evidence?.length" class="evdr__empty-inline">
            本条回答为通用说明或降级模板，未检索到可展示的知识库/规则证据。
          </p>
        </section>

        <p class="evdr__disclaimer">{{ bundle.disclaimer || '本页面仅展示判定依据，不构成诊断或处方。' }}</p>
      </div>
    </aside>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import {
  evidenceLevelText, matchText, riskText, sourceVerifiedText
} from '../utils/evidence'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  bundle: { type: Object, default: null },
  focusRelationId: { type: [Number, String], default: null }
})
const emit = defineEmits(['update:modelValue'])

const focusIndex = computed(() => {
  if (props.focusRelationId == null || !props.bundle?.items) return -1
  return props.bundle.items.findIndex((it) => String(it.relationId) === String(props.focusRelationId))
})

function close() {
  emit('update:modelValue', false)
}

function riskTagClass(level) {
  if (level === 'HIGH') return 'tag--high'
  if (level === 'MEDIUM' || level === 'LOW') return 'tag--mid'
  return 'tag--unknown'
}

function verifiedTagClass(status) {
  if (status === 'VERIFIED') return 'tag--ok'
  if (status === 'REJECTED') return 'tag--rejected'
  return 'tag--off'
}

function gapTagClass(severity) {
  if (severity === 'HIGH') return 'tag--high'
  if (severity === 'MEDIUM') return 'tag--mid'
  return 'tag--off'
}

function formatTime(value) {
  return String(value || '').replace('T', ' ').slice(0, 16)
}

function prettyJson(value) {
  try {
    const data = typeof value === 'string' ? JSON.parse(value) : value
    return JSON.stringify(data, null, 2)
  } catch {
    return String(value)
  }
}
</script>

<style scoped>
.evdr {
  position: fixed;
  inset: 0;
  z-index: 180;
  display: flex;
  justify-content: flex-end;
}

.evdr__mask {
  position: absolute;
  inset: 0;
  background: rgba(25, 30, 27, 0.45);
}

.evdr__panel {
  position: relative;
  z-index: 1;
  display: flex;
  flex-direction: column;
  width: min(680px, 96vw);
  height: 100%;
  background: var(--paper);
  border-left: 1px solid var(--ink);
}

.evdr__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  padding: 20px 24px 16px;
  border-bottom: 2px solid var(--ink);
  background: var(--card);
}

.evdr__eyebrow {
  margin: 0 0 6px;
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.14em;
  color: var(--ink-3);
}

.evdr__title {
  margin: 0;
  font-family: var(--f-display);
  font-size: calc(22px * var(--fs-scale));
}

.evdr__sub {
  margin: 6px 0 0;
  font-size: calc(12px * var(--fs-scale));
  color: var(--ink-2);
}

.evdr__close {
  flex: none;
  width: 40px;
  height: 40px;
  border: 1px solid var(--line-2);
  border-radius: 2px;
  background: var(--card);
  color: var(--ink);
  font-size: calc(22px * var(--fs-scale));
  line-height: 1;
  cursor: pointer;
}

.evdr__close:hover {
  border-color: var(--ink);
  background: var(--paper-2);
}

.evdr__body {
  flex: 1;
  overflow-y: auto;
  padding: 18px 24px 32px;
  display: grid;
  gap: 14px;
  align-content: start;
}

.evdr__empty {
  padding: 40px 24px;
  text-align: center;
  color: var(--ink-3);
}

.evdr-card {
  padding: 16px 18px;
  border: 1px solid var(--line);
  border-radius: 2px;
  background: var(--card);
}

.evdr-card--main {
  border-color: var(--ink);
}

.evdr-card--warn {
  border-color: #D8B98A;
  background: var(--amber-wash);
}

.evdr__cap {
  margin: 0 0 10px;
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.12em;
  color: var(--ink-3);
}

.evdr__conclusion {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  font-family: var(--f-display);
  font-size: calc(19px * var(--fs-scale));
}

.evdr__summary {
  margin: 10px 0 0;
  font-size: calc(13.5px * var(--fs-scale));
  line-height: 1.7;
  color: var(--ink-2);
  white-space: pre-wrap;
}

.evdr__byline {
  margin: 10px 0 0;
  font-size: calc(10px * var(--fs-scale));
  color: var(--ink-3);
}

.evdr__inputs {
  display: grid;
  gap: 8px;
  margin: 0;
}

.evdr__inputs > div {
  display: grid;
  grid-template-columns: 8.5em minmax(0, 1fr);
  gap: 10px;
  align-items: baseline;
}

.evdr__inputs dt {
  font-size: calc(11px * var(--fs-scale));
  color: var(--ink-3);
}

.evdr__inputs dd {
  margin: 0;
  font-size: calc(12.5px * var(--fs-scale));
  line-height: 1.65;
  color: var(--ink);
  overflow-wrap: anywhere;
}

.evdr__empty-inline {
  font-size: calc(12.5px * var(--fs-scale));
  line-height: 1.7;
  color: var(--ink-3);
}

.evdr-item {
  padding: 14px 12px;
  border: 1px solid var(--line-2);
  border-radius: 2px;
  background: var(--paper);
  margin-top: 10px;
}

.evdr-item:first-of-type {
  margin-top: 0;
}

.evdr-item.is-focus {
  border-color: var(--red);
  box-shadow: inset 3px 0 0 var(--red);
}

.evdr-item__head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.evdr-item__no {
  font-size: calc(10.5px * var(--fs-scale));
  color: var(--ink-3);
}

.evdr-item__chain {
  display: inline-flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  flex: 1;
  min-width: 0;
  font-size: calc(14px * var(--fs-scale));
  overflow-wrap: anywhere;
}

.evdr-item__arrow {
  color: var(--red);
}

.evdr-item__tags {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-top: 8px;
}

.evdr-item__meta {
  font-size: calc(11px * var(--fs-scale));
  color: var(--ink-3);
  overflow-wrap: anywhere;
}

.evdr-item__fields {
  margin: 10px 0 0;
  display: grid;
  gap: 8px;
}

.evdr-item__fields > div {
  display: grid;
  gap: 2px;
}

.evdr-item__fields dt {
  font-family: var(--f-mono);
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.06em;
  color: var(--ink-3);
}

.evdr-item__fields dd {
  margin: 0;
  font-size: calc(12.5px * var(--fs-scale));
  line-height: 1.65;
  color: var(--ink-2);
  overflow-wrap: anywhere;
}

.evdr-quote {
  padding: 8px 10px;
  border-left: 3px solid var(--red);
  background: var(--paper-2);
  color: var(--ink) !important;
}

.evdr__link {
  display: inline-block;
  margin-left: 6px;
  color: var(--red);
  font-size: calc(11px * var(--fs-scale));
  text-decoration: underline;
}

.evdr-gaps {
  display: grid;
  gap: 8px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.evdr-gaps li {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  font-size: calc(12.5px * var(--fs-scale));
  line-height: 1.6;
  color: var(--ink);
}

.evdr__subcap {
  margin: 14px 0 6px;
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.1em;
  color: var(--ink-3);
}

.evdr-tools,
.evdr-evidences {
  display: grid;
  gap: 8px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.evdr-tools li,
.evdr-evidences li {
  padding: 10px 12px;
  border: 1px dashed var(--line-2);
  background: var(--paper);
  font-size: calc(12px * var(--fs-scale));
  line-height: 1.6;
}

.evdr-tools__sum {
  margin: 6px 0 0;
  color: var(--ink-2);
}

.evdr-tools__args {
  margin: 6px 0 0;
  max-height: 120px;
  overflow: auto;
  font-size: calc(10.5px * var(--fs-scale));
  color: var(--ink-3);
  white-space: pre-wrap;
  word-break: break-all;
}

.evdr__disclaimer {
  margin: 4px 0 0;
  font-size: calc(11px * var(--fs-scale));
  line-height: 1.7;
  color: var(--ink-3);
}
</style>
