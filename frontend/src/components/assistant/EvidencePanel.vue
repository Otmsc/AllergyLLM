<template>
  <section v-if="items.length" class="evidence">
    <el-collapse v-model="openIndexes" class="evidence__collapse">
      <el-collapse-item v-for="(item, index) in items" :key="index" :name="index">
        <template #title>
          <span class="evidence__title">
            <span class="evidence__tag mono">{{ typeLabel(item.type) }}</span>
            <span class="evidence__main">
              <b>{{ item.title || '未命名来源' }}</b>
              <small>{{ item.sourceName || '未记录来源' }}</small>
            </span>
            <span class="evidence__status mono" :class="statusClass(item)">
              {{ statusLabel(item) }}
            </span>
          </span>
        </template>
        <div class="evidence__body">
          <dl class="evidence__meta">
            <div>
              <dt class="mono">来源类型</dt>
              <dd>{{ item.sourceType || '未记录' }}</dd>
            </div>
            <div>
              <dt class="mono">审核状态</dt>
              <dd>{{ item.reviewStatus || (item.formal ? 'APPROVED' : '未审核') }}</dd>
            </div>
            <div v-if="item.url">
              <dt class="mono">链接</dt>
              <dd><a :href="item.url" target="_blank" rel="noopener noreferrer">查看原文</a></dd>
            </div>
          </dl>
          <p v-if="item.snippet" class="evidence__snippet">{{ item.snippet }}</p>
          <p v-else class="evidence__snippet evidence__snippet--empty">该证据未提供内容片段。</p>
        </div>
      </el-collapse-item>
    </el-collapse>
  </section>
</template>

<script setup>
import { computed, ref } from 'vue'

const props = defineProps({
  evidence: { type: Array, default: () => [] }
})

const openIndexes = ref([])

const items = computed(() =>
  (props.evidence || []).filter((item) => item && (item.title || item.sourceName))
)

function typeLabel(type) {
  if (type === 'RULE') return '规则'
  if (type === 'EXTERNAL') return '外部'
  return '文档'
}

function statusLabel(item) {
  if (item.formal) return '已审核'
  if (item.reviewStatus === 'UNVERIFIED') return '未审核'
  return item.reviewStatus || '待审核'
}

function statusClass(item) {
  if (item.formal) return 'is-formal'
  return item.reviewStatus === 'UNVERIFIED' ? 'is-unverified' : 'is-pending'
}
</script>

<style scoped>
.evidence {
  margin-top: 12px;
  border: 1px solid var(--line);
  border-radius: 2px;
  background: var(--card);
}

.evidence__collapse {
  --el-collapse-border-color: var(--line);
  --el-collapse-header-bg-color: transparent;
  --el-collapse-content-bg-color: transparent;
  border: 0;
}

.evidence__collapse :deep(.el-collapse-item__header) {
  height: auto;
  padding: 8px 12px;
  line-height: 1.5;
}

.evidence__collapse :deep(.el-collapse-item__content) {
  padding: 4px 12px 12px;
}

.evidence__title {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  width: 100%;
}

.evidence__tag {
  flex: none;
  padding: 1px 6px;
  border: 1px solid var(--line-2);
  border-radius: 2px;
  font-size: calc(9px * var(--fs-scale));
  color: var(--ink-3);
}

.evidence__main {
  display: flex;
  flex-direction: column;
  gap: 1px;
  min-width: 0;
  flex: 1;
}

.evidence__main b {
  font-size: calc(12px * var(--fs-scale));
  color: var(--ink);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.evidence__main small {
  font-size: calc(10.5px * var(--fs-scale));
  color: var(--ink-3);
}

.evidence__status {
  flex: none;
  font-size: calc(9px * var(--fs-scale));
  letter-spacing: 0.06em;
  padding: 1px 6px;
  border-radius: 2px;
}

.evidence__status.is-formal {
  color: var(--safe);
  background: #EDF4F0;
  border: 1px solid rgba(47, 75, 63, 0.35);
}

.evidence__status.is-pending {
  color: #7C4E0C;
  background: var(--amber-wash);
  border: 1px solid rgba(169, 111, 22, 0.35);
}

.evidence__status.is-unverified {
  color: #8A3B12;
  background: #FBEEE4;
  border: 1px solid rgba(138, 59, 18, 0.35);
}

.evidence__body {
  border-left: 2px solid var(--line);
  padding-left: 12px;
}

.evidence__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 24px;
}

.evidence__meta dt {
  font-size: calc(9px * var(--fs-scale));
  letter-spacing: 0.08em;
  color: var(--ink-3);
}

.evidence__meta dd {
  margin-top: 2px;
  font-size: calc(11.5px * var(--fs-scale));
  color: var(--ink-2);
}

.evidence__meta a {
  color: var(--safe);
  text-decoration: underline;
}

.evidence__snippet {
  margin-top: 8px;
  font-size: calc(12px * var(--fs-scale));
  line-height: 1.75;
  color: var(--ink-2);
  white-space: pre-wrap;
}

.evidence__snippet--empty {
  color: var(--ink-3);
  font-style: italic;
}
</style>
