<template>
  <section class="ai-stats" aria-label="AI 质量统计与审计">
    <div class="ai-stats__head">
      <span class="ai-stats__cap mono">AI 质量统计</span>
      <div class="ai-stats__actions">
        <span v-if="policy" class="ai-stats__policy">
          审计数据保留 {{ policy.retentionDays }} 天 ·
          自动清理{{ policy.cleanupEnabled ? '已开启' : '已关闭' }}
        </span>
        <select
          v-model.number="statsDays"
          class="input ai-stats__days"
          data-test="stats-days"
          aria-label="统计窗口"
          @change="loadStats"
        >
          <option :value="7">近 7 天</option>
          <option :value="30">近 30 天</option>
          <option :value="90">近 90 天</option>
        </select>
        <button class="btn btn--ghost btn--sm" type="button" :disabled="cleaning" @click="cleanup">
          {{ cleaning ? '清理中…' : '清理过期数据' }}
        </button>
      </div>
    </div>
    <div v-if="statsLoading" class="admin-note">统计加载中…</div>
    <template v-else-if="stats">
      <div class="ai-stats__grid">
        <div class="ai-stats__item">
          <span class="ai-stats__value">{{ percent(stats.tools.successRate) }}</span>
          <span class="ai-stats__label">工具成功率（{{ stats.tools.success }}/{{ stats.tools.success + stats.tools.failed }}，拒绝 {{ stats.tools.denied }}）</span>
        </div>
        <div class="ai-stats__item">
          <span class="ai-stats__value">{{ percent(stats.completion.completionRate) }}</span>
          <span class="ai-stats__label">任务完成率（{{ stats.completion.completed }}/{{ stats.completion.conversations }} 会话）</span>
        </div>
        <div class="ai-stats__item">
          <span class="ai-stats__value">{{ stats.llm.calls }}</span>
          <span class="ai-stats__label">LLM 调用 · {{ stats.llm.totalTokens }} tokens</span>
        </div>
        <div class="ai-stats__item">
          <span class="ai-stats__value">{{ stats.llm.p95ElapsedMs != null ? `${stats.llm.p95ElapsedMs}ms` : '—' }}</span>
          <span class="ai-stats__label">响应 P95（P50 {{ stats.llm.p50ElapsedMs != null ? `${stats.llm.p50ElapsedMs}ms` : '—' }}）</span>
        </div>
        <div class="ai-stats__item">
          <span class="ai-stats__value">{{ stats.llm.p95FirstTokenMs != null ? `${stats.llm.p95FirstTokenMs}ms` : '—' }}</span>
          <span class="ai-stats__label">流式首 token P95</span>
        </div>
        <div class="ai-stats__item">
          <span class="ai-stats__value">¥{{ stats.llm.estimatedCostYuan }}</span>
          <span class="ai-stats__label">成本估算（按配置单价，非实扣）</span>
        </div>
      </div>
      <div v-if="stats.tools.perTool?.length" class="ai-stats__tools">
        <span v-for="item in stats.tools.perTool" :key="item.toolName" class="ai-stats__tool mono">
          {{ toolLabel(item.toolName) }} {{ item.success }}/{{ item.total }} · {{ Math.round(item.avgDurationMs) }}ms
        </span>
      </div>
    </template>
  </section>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminCleanupAiAudit, adminGetAiAuditPolicy, adminGetAiStats } from '../api'
import { toolLabel } from '../utils/aiAudit'

const stats = ref(null)
const statsLoading = ref(true)
const statsDays = ref(7)
const policy = ref(null)
const cleaning = ref(false)

function percent(value) {
  return `${((value ?? 0) * 100).toFixed(1)}%`
}

async function loadStats() {
  statsLoading.value = true
  try {
    stats.value = await adminGetAiStats(statsDays.value)
  } catch {
    stats.value = null
  } finally {
    statsLoading.value = false
  }
}

async function loadPolicy() {
  try {
    policy.value = await adminGetAiAuditPolicy()
  } catch {
    policy.value = null
  }
}

async function cleanup() {
  const days = policy.value?.retentionDays ?? 90
  try {
    await ElMessageBox.confirm(
      `将永久删除超过 ${days} 天的会话、消息与工具调用日志，近期数据不受影响。是否继续？`,
      '清理过期审计数据',
      { type: 'warning', confirmButtonText: '清理', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  cleaning.value = true
  try {
    const result = await adminCleanupAiAudit()
    ElMessage.success(
      `清理完成：会话 ${result?.conversations ?? 0} 条、消息 ${result?.messages ?? 0} 条、工具日志 ${result?.toolLogs ?? 0} 条`
    )
    await loadStats()
  } catch {
    /* 错误提示由请求拦截器统一处理 */
  } finally {
    cleaning.value = false
  }
}

onMounted(() => {
  loadPolicy()
  loadStats()
})
</script>

<style scoped>
.ai-stats {
  margin: 16px 0;
  padding: 12px 0;
  border-top: 1px solid var(--line-2);
  border-bottom: 1px solid var(--line-2);
}

.ai-stats__head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.ai-stats__cap {
  font-size: calc(9.5px * var(--fs-scale));
  letter-spacing: 0.08em;
  color: var(--ink-3);
}

.ai-stats__actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.ai-stats__policy {
  font-size: calc(11px * var(--fs-scale));
  color: var(--ink-3);
}

.ai-stats__days {
  width: 110px;
  padding: 4px 8px;
  font-size: calc(11.5px * var(--fs-scale));
}

.ai-stats__grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 10px 16px;
  margin-top: 10px;
}

.ai-stats__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.ai-stats__value {
  font-size: calc(17px * var(--fs-scale));
  font-weight: 600;
  color: var(--ink);
}

.ai-stats__label {
  font-size: calc(10px * var(--fs-scale));
  line-height: 1.5;
  color: var(--ink-3);
  word-break: break-word;
}

.ai-stats__tools {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 14px;
  margin-top: 10px;
}

.ai-stats__tool {
  font-size: calc(10px * var(--fs-scale));
  color: var(--ink-2);
}
</style>
