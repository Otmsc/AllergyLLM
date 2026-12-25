<template>
  <section v-if="draft || writeResult || writeError" class="confirm-card">
    <!-- 待确认草稿：用户明确确认后才写入 -->
    <div v-if="draft" class="confirm-card__draft">
      <p class="confirm-card__cap mono">PENDING WRITE · 待确认记录</p>
      <div class="confirm-card__fields">
        <template v-if="draft.toolName === 'MEDICATION_DRAFT'">
          <div><dt class="mono">药品</dt><dd>{{ draft.data.drugName || '未记录' }}</dd></div>
          <div v-if="draft.data.doseDesc"><dt class="mono">剂量</dt><dd>{{ draft.data.doseDesc }}</dd></div>
          <div v-if="draft.data.frequencyDesc"><dt class="mono">频次</dt><dd>{{ draft.data.frequencyDesc }}</dd></div>
          <div v-if="draft.data.startDate"><dt class="mono">开始日期</dt><dd>{{ draft.data.startDate }}</dd></div>
          <div v-if="draft.data.medicationStatus"><dt class="mono">状态</dt><dd>{{ draft.data.medicationStatus }}</dd></div>
        </template>
        <template v-else>
          <div><dt class="mono">症状描述</dt><dd>{{ draft.data.symptomDesc || '未记录' }}</dd></div>
          <div v-if="draft.data.drugName"><dt class="mono">相关药品</dt><dd>{{ draft.data.drugName }}</dd></div>
          <div v-if="draft.data.severityCode"><dt class="mono">严重程度</dt><dd>{{ draft.data.severityCode }}</dd></div>
        </template>
      </div>
      <p class="confirm-card__hint">
        请先检查以上内容：整句回复「确认」才会写入档案；草稿保留 30 分钟；回复「取消」或「不记录」放弃；回复其他内容不会写入。
      </p>
      <div class="confirm-card__actions">
        <el-button type="primary" size="small" :loading="busy" @click="$emit('confirm')">
          确认写入
        </el-button>
        <span class="mono confirm-card__note">由后端完成归属与权限校验</span>
      </div>
    </div>

    <!-- 已写入结果 -->
    <div v-else-if="writeResult" class="confirm-card__done">
      <p class="mono confirm-card__cap">WRITE SUCCESS · 已写入</p>
      <p class="confirm-card__done-text">{{ writeResult.toolName === 'MEDICATION_WRITE' ? '用药记录' : '过敏反应记录' }}已按你的确认写入档案（待确认记录 {{ writeResult.data.pendingId }}）。可在记录页查看与修改。</p>
      <router-link class="confirm-card__link" to="/records">前往记录页</router-link>
    </div>

    <!-- 写入失败 -->
    <div v-else-if="writeError" class="confirm-card__error">
      <p class="mono confirm-card__cap">WRITE FAILED · 写入未完成</p>
      <p class="confirm-card__error-text">{{ writeError }}</p>
    </div>
  </section>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  toolCalls: { type: Array, default: () => [] },
  busy: { type: Boolean, default: false }
})

defineEmits(['confirm'])

const draft = computed(() => {
  const call = [...(props.toolCalls || [])]
    .reverse()
    .find((item) => item.status === 'SUCCESS' && ['MEDICATION_DRAFT', 'REACTION_DRAFT'].includes(item.toolName))
  if (!call) return null
  return { toolName: call.toolName, data: call.data || {} }
})

const writeResult = computed(() => {
  const call = (props.toolCalls || []).find(
    (item) => item.status === 'SUCCESS' && ['MEDICATION_WRITE', 'REACTION_WRITE'].includes(item.toolName)
  )
  if (!call) return null
  return { toolName: call.toolName, data: call.data || {} }
})

const writeError = computed(() => {
  const call = (props.toolCalls || []).find(
    (item) => ['MEDICATION_WRITE', 'REACTION_WRITE'].includes(item.toolName) && item.status !== 'SUCCESS'
  )
  return call ? call.errorMessage : null
})
</script>

<style scoped>
.confirm-card {
  margin-top: 12px;
  padding: 14px 16px;
  border: 1px solid rgba(47, 75, 63, 0.4);
  border-left-width: 4px;
  border-left-color: var(--safe);
  border-radius: 2px;
  background: #EDF4F0;
}

.confirm-card__cap {
  font-size: calc(9px * var(--fs-scale));
  letter-spacing: 0.12em;
  color: var(--safe);
}

.confirm-card__fields {
  margin-top: 10px;
  display: flex;
  flex-direction: column;
  gap: 7px;
}

.confirm-card__fields > div {
  display: flex;
  gap: 12px;
  align-items: baseline;
}

.confirm-card__fields dt {
  flex: none;
  width: 72px;
  font-size: calc(9px * var(--fs-scale));
  letter-spacing: 0.08em;
  color: var(--ink-3);
}

.confirm-card__fields dd {
  font-size: calc(12.5px * var(--fs-scale));
  color: var(--ink);
  line-height: 1.6;
  word-break: break-all;
}

.confirm-card__hint {
  margin-top: 10px;
  font-size: calc(11.5px * var(--fs-scale));
  line-height: 1.7;
  color: var(--ink-2);
}

.confirm-card__actions {
  margin-top: 12px;
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.confirm-card__note {
  font-size: calc(9px * var(--fs-scale));
  color: var(--ink-3);
}

.confirm-card__done-text {
  margin-top: 8px;
  font-size: calc(12.5px * var(--fs-scale));
  line-height: 1.75;
  color: var(--ink-2);
}

.confirm-card__link {
  display: inline-block;
  margin-top: 8px;
  font-size: calc(12px * var(--fs-scale));
  color: var(--safe);
  text-decoration: underline;
}

.confirm-card__error {
  border-left-color: var(--red) !important;
  background: var(--red-wash) !important;
}

.confirm-card__error .confirm-card__cap {
  color: var(--red-deep);
}

.confirm-card__error-text {
  margin-top: 8px;
  font-size: calc(12.5px * var(--fs-scale));
  line-height: 1.75;
  color: var(--red-deep);
}
</style>
