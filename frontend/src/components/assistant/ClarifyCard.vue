<template>
  <section class="clarify" :aria-label="label">
    <header class="clarify__head">
      <p class="clarify__cap mono">CLARIFY · 第 {{ clarify.round }} / {{ clarify.maxRounds }} 轮</p>
      <p class="clarify__intro">{{ clarify.intro }}</p>
      <p class="clarify__hint">每题都可以选「不知道 / 说不清」，也可以直接「跳过，直接分析」。</p>
    </header>

    <div v-for="q in clarify.questions" :key="q.id" class="clarify__q">
      <p class="clarify__qtext">
        <b>{{ q.text }}</b>
        <span v-if="q.multi" class="clarify__multi mono">可多选</span>
      </p>
      <div class="clarify__opts" role="group" :aria-label="q.text">
        <button
          v-for="o in q.options"
          :key="o.id"
          class="clarify__opt"
          :class="{ 'is-on': isSelected(q.id, o.id), 'is-unknown': o.id === 'unknown', 'is-none': o.id === 'none' }"
          type="button"
          :disabled="disabled"
          :aria-pressed="isSelected(q.id, o.id)"
          @click="toggle(q, o)"
        >
          {{ o.label }}
        </button>
      </div>
    </div>

    <div class="clarify__acts">
      <button
        class="btn btn--primary btn--sm"
        type="button"
        :disabled="disabled || !answers.length"
        @click="submit"
      >
        提交并继续分析
      </button>
      <button class="link-quiet" type="button" :disabled="disabled" @click="$emit('skip')">
        跳过，直接分析
      </button>
    </div>
  </section>
</template>

<script setup>
import { computed, reactive } from 'vue'

const props = defineProps({
  clarify: { type: Object, required: true },
  disabled: { type: Boolean, default: false }
})
const emit = defineEmits(['submit', 'skip'])

const selected = reactive({})

const label = computed(
  () => `症状追问 第 ${props.clarify.round} / ${props.clarify.maxRounds} 轮`
)

function isSelected(questionId, optionId) {
  return (selected[questionId] || []).includes(optionId)
}

function toggle(question, option) {
  if (props.disabled) return
  const current = selected[question.id] || []
  // DEC-107：「不知道」「没有 / 以上都没有」与具体选项互斥
  const isSpecial = option.id === 'unknown' || option.id === 'none'
  if (question.multi) {
    if (current.includes(option.id)) {
      selected[question.id] = current.filter((id) => id !== option.id)
    } else if (isSpecial) {
      selected[question.id] = [option.id]
    } else {
      selected[question.id] = [...current.filter((id) => id !== 'unknown' && id !== 'none'), option.id]
    }
  } else {
    selected[question.id] = current.includes(option.id) ? [] : [option.id]
  }
}

const answers = computed(() => {
  const list = []
  for (const q of props.clarify.questions || []) {
    const picked = selected[q.id] || []
    for (const optionId of picked) {
      list.push({ questionId: q.id, optionId })
    }
  }
  return list
})

function submit() {
  if (!answers.value.length) return
  emit('submit', answers.value)
}
</script>

<style scoped>
.clarify {
  margin-top: 14px;
  padding: 16px 18px;
  border: 1px solid var(--line-2);
  border-left: 3px solid var(--red);
  border-radius: 4px;
  background: var(--card);
}

.clarify__cap {
  margin: 0 0 6px;
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.14em;
  color: var(--ink-3);
}

.clarify__intro {
  margin: 0 0 4px;
  font-weight: 600;
  color: var(--ink);
}

.clarify__hint {
  margin: 0 0 12px;
  color: var(--ink-3);
  font-size: calc(12px * var(--fs-scale));
}

.clarify__q {
  margin-bottom: 14px;
}

.clarify__qtext {
  margin: 0 0 8px;
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 8px;
}

.clarify__multi {
  color: var(--ink-3);
  font-size: calc(11px * var(--fs-scale));
}

.clarify__opts {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.clarify__opt {
  padding: 7px 14px;
  border: 1px solid var(--line-2);
  border-radius: 999px;
  background: var(--paper);
  color: var(--ink-2);
  font-family: var(--f-sans);
  font-size: calc(13px * var(--fs-scale));
  cursor: pointer;
  transition: all var(--dur-fast) var(--ease);
}

.clarify__opt:hover:not(:disabled) {
  border-color: var(--red);
  color: var(--red-deep);
}

.clarify__opt.is-on {
  border-color: var(--ink);
  background: var(--ink);
  color: var(--paper);
}

.clarify__opt.is-unknown {
  border-style: dashed;
}

.clarify__opt.is-none {
  background: var(--card);
  border-style: solid;
}

.clarify__opt.is-unknown.is-on {
  border-style: solid;
}

.clarify__opt:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

.clarify__acts {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  margin-top: 6px;
}
</style>
