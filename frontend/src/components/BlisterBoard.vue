<template>
  <div class="blister-board">
    <div
      v-if="actives.length"
      :key="`a-${runKey}`"
      ref="activesEl"
      class="blister blister--actives"
      :class="{ 'is-anim': animate }"
      :style="fitStyle(actives.length, 178, 540)"
      role="list"
      aria-label="有效成分"
    >
      <div
        v-for="(cell, index) in actives"
        :key="`${cell.name}-${index}`"
        class="cell cell--active"
        :class="stateClass(cell)"
        :style="timing(index)"
        role="listitem"
      >
        <div class="cell__body">
          <span class="pill" aria-hidden="true"></span>
          <span class="cell__nm">{{ cell.name }}</span>
        </div>
      </div>
    </div>

    <div
      v-if="excipients.length"
      :key="`e-${runKey}`"
      ref="excipientsEl"
      class="blister blister--excip"
      :class="{ 'is-anim': animate }"
      :style="excipStyle"
      role="list"
      aria-label="辅料"
    >
      <div v-if="excipientGap" class="gapcell" role="listitem">
        <b>{{ excipients[0].name }}</b>
        <span>知识库中该字段为空 · 未录入即无法比对</span>
        <em>筛查中止于「不可判定」</em>
      </div>
      <template v-else>
        <div
          v-for="(cell, index) in excipients"
          :key="`${cell.name}-${index}`"
          class="cell cell--excip"
          :class="stateClass(cell)"
          :style="timing(index + actives.length)"
          role="listitem"
        >
          <div class="cell__body">
            <span class="pill" aria-hidden="true"></span>
            <span class="cell__nm">{{ cell.name }}</span>
          </div>
        </div>
      </template>
    </div>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'

const props = defineProps({
  cells: { type: Array, default: () => [] },
  animate: { type: Boolean, default: true }
})

const activesEl = ref(null)
const excipientsEl = ref(null)
const narrow = ref(window.innerWidth < 700)

const actives = computed(() => props.cells.filter((cell) => cell.kind === 'active'))
const excipients = computed(() => props.cells.filter((cell) => cell.kind !== 'active'))
const excipientGap = computed(
  () => excipients.value.length === 1 && excipients.value[0].state === 'unknown'
)

const runKey = computed(() => props.cells.map((cell) => `${cell.kind}:${cell.name}:${cell.state}`).join('|'))

const excipStyle = computed(() =>
  excipientGap.value
    ? { maxWidth: '100%', gridTemplateColumns: '1fr' }
    : fitStyle(excipients.value.length, 116, 700)
)

function fitStyle(count, cellWidth, maxWidth) {
  if (!count) return {}
  const columns = narrow.value ? Math.min(3, count) : count
  return {
    maxWidth: `${Math.min(count * cellWidth, maxWidth)}px`,
    gridTemplateColumns: `repeat(${columns}, minmax(0, 1fr))`
  }
}

function stateClass(cell) {
  if (!cell.state || cell.state === 'miss') return ''
  return `cell--${cell.state}`
}

function timing(index) {
  const enter = 70 + index * 55
  return {
    '--cell-delay': `${enter}ms`,
    '--punch-delay': `${enter + 240}ms`
  }
}

let resizeTimer = null
function onResize() {
  clearTimeout(resizeTimer)
  resizeTimer = setTimeout(() => {
    narrow.value = window.innerWidth < 700
  }, 160)
}

onMounted(() => window.addEventListener('resize', onResize))
onBeforeUnmount(() => {
  clearTimeout(resizeTimer)
  window.removeEventListener('resize', onResize)
})
</script>

<style scoped>
.blister-board {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.blister {
  display: grid;
  gap: 7px;
  padding: 12px;
  border: 1px solid var(--line-2);
  border-radius: 5px;
  background:
    linear-gradient(135deg, rgba(255, 255, 255, 0.55), rgba(255, 255, 255, 0) 46%),
    repeating-linear-gradient(90deg, rgba(0, 0, 0, 0.03) 0 1px, transparent 1px 4px),
    var(--paper-2);
  box-shadow: inset 0 0 0 5px rgba(255, 255, 255, 0.4), 0 1px 0 rgba(0, 0, 0, 0.06);
}

.cell {
  position: relative;
  min-height: 112px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: flex-start;
  padding: 14px 5px 9px;
  background: linear-gradient(
    158deg,
    #FBFCF9 0%,
    #E7EBE4 16%,
    #C4CBC3 34%,
    #F4F6F1 47%,
    #B7BEB6 68%,
    #DCE1DA 86%,
    #C2C9C1 100%
  );
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.98), inset 1px 0 0 rgba(255, 255, 255, 0.55),
    inset 0 -1px 0 rgba(0, 0, 0, 0.18), 0 1px 1px rgba(0, 0, 0, 0.06);
  border-radius: 3px;
}

.cell::after {
  content: "";
  position: absolute;
  left: 15%;
  right: 15%;
  top: 58%;
  height: 14%;
  border-radius: 50%;
  background: radial-gradient(
    ellipse at center,
    rgba(52, 60, 54, 0.26),
    rgba(52, 60, 54, 0.05) 62%,
    transparent 76%
  );
  pointer-events: none;
  z-index: 0;
}

.cell__body {
  position: relative;
  z-index: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  width: 100%;
}

/* 入场与冲压：分两个元素，避免 punch 覆盖 cellIn 的 opacity 收尾 */
.blister.is-anim .cell {
  opacity: 0;
  transform: translateY(6px);
  animation: cellIn 0.5s var(--ease) forwards;
  animation-delay: var(--cell-delay, 70ms);
}

.blister.is-anim .cell--hit .cell__body,
.blister.is-anim .cell--cross .cell__body {
  animation: punch 0.42s var(--ease) both;
  animation-delay: var(--punch-delay, 310ms);
}

@keyframes cellIn {
  to {
    opacity: 1;
    transform: none;
  }
}

@keyframes punch {
  0% {
    transform: scale(1);
  }
  45% {
    transform: scale(0.962);
  }
  100% {
    transform: scale(1);
  }
}

.pill {
  position: relative;
  width: 58%;
  aspect-ratio: 1 / 1;
  border-radius: 50%;
  background: radial-gradient(circle at 34% 28%, #fff 0%, #F2F4EF 26%, #D8DED6 58%, #AFB7AE 100%);
  box-shadow: 0 0 0 1px rgba(96, 106, 98, 0.18), 0 2px 3px rgba(0, 0, 0, 0.2),
    inset 0 -2px 4px rgba(0, 0, 0, 0.12), inset 0 2px 3px rgba(255, 255, 255, 0.9);
}

.cell--excip .pill {
  width: 42%;
  opacity: 0.88;
}

.cell__nm {
  font-size: calc(9.5px * var(--fs-scale));
  line-height: 1.35;
  text-align: center;
  color: var(--ink-2);
  padding: 0 1px;
  overflow-wrap: anywhere;
}

.cell--excip .cell__nm {
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.02em;
}

/* 命中：药片被戳破 */
.cell--hit {
  background: linear-gradient(150deg, #F6E2DD 0%, #E4C4BC 40%, #F3DCD6 60%, #C9A79F 100%);
}

.cell--hit .pill {
  background: radial-gradient(circle at 38% 30%, #E98A78 0%, #C9463A 40%, #9C2B21 78%, #6F1A13 100%);
  box-shadow: 0 0 0 1px rgba(255, 255, 255, 0.5), inset 0 -2px 5px rgba(0, 0, 0, 0.35),
    inset 0 2px 4px rgba(255, 255, 255, 0.35);
}

.cell--hit .pill::after {
  content: "";
  position: absolute;
  inset: 0;
  border-radius: 50%;
  background:
    linear-gradient(38deg, transparent 46%, rgba(255, 255, 255, 0.85) 48%, transparent 50%),
    linear-gradient(-52deg, transparent 44%, rgba(255, 255, 255, 0.7) 46%, transparent 49%);
  mix-blend-mode: screen;
}

.cell--hit .cell__nm {
  color: var(--red-deep);
  font-weight: 600;
}

.cell--hit::before {
  content: "命中";
  position: absolute;
  top: 0;
  right: 0;
  font-family: var(--f-mono);
  font-size: calc(8px * var(--fs-scale));
  letter-spacing: 0.1em;
  padding: 1px 5px;
  background: var(--red);
  color: #fff;
}

.cell--cross {
  background: linear-gradient(150deg, #F7EFE0 0%, #E4D2B2 42%, #F6ECD9 60%, #C9B48D 100%);
}

.cell--cross .pill {
  background: radial-gradient(circle at 34% 28%, #fff 0%, #F6EBD4 30%, #E3C99B 62%, #B99354 100%);
}

.cell--cross::before {
  content: "交叉";
  position: absolute;
  top: 0;
  right: 0;
  font-family: var(--f-mono);
  font-size: calc(8px * var(--fs-scale));
  letter-spacing: 0.1em;
  padding: 1px 5px;
  background: var(--amber);
  color: #fff;
}

.cell--cross .cell__nm {
  color: #7C4E0C;
  font-weight: 600;
}

/* 未录入：斜纹空格 + 空环 */
.cell--unknown {
  background: repeating-linear-gradient(45deg, #EAE7DD 0 6px, #E3DFD3 6px 12px);
  box-shadow: inset 0 0 0 1px var(--line-2);
}

.cell--unknown .pill {
  background: none;
  box-shadow: inset 0 0 0 1.5px var(--unknown);
  opacity: 0.5;
}

.cell--unknown .cell__nm {
  color: var(--unknown);
}

.cell--unknown::before {
  content: "未录入";
  position: absolute;
  top: 0;
  right: 0;
  font-family: var(--f-mono);
  font-size: calc(8px * var(--fs-scale));
  letter-spacing: 0.06em;
  padding: 1px 4px;
  background: var(--unknown);
  color: #fff;
}

/* 辅料整组缺失：整行留白，不画假药片 */
.gapcell {
  grid-column: 1 / -1;
  display: flex;
  align-items: baseline;
  gap: 16px;
  flex-wrap: wrap;
  padding: 16px 18px;
  border: 1px dashed var(--line-2);
  background: repeating-linear-gradient(45deg, #EDEAE0 0 7px, #E6E2D6 7px 14px);
}

.gapcell b {
  font-size: calc(13.5px * var(--fs-scale));
  letter-spacing: 0.03em;
}

.gapcell span {
  font-family: var(--f-mono);
  font-size: calc(10.5px * var(--fs-scale));
  color: var(--ink-3);
  letter-spacing: 0.02em;
}

.gapcell em {
  margin-left: auto;
  font-style: normal;
  font-size: calc(12px * var(--fs-scale));
  color: var(--red);
  font-weight: 600;
}

@media (max-width: 560px) {
  .cell {
    min-height: 96px;
    padding: 10px 3px 7px;
  }

  .cell__nm {
    font-size: calc(9px * var(--fs-scale));
  }
}

@media (prefers-reduced-motion: reduce) {
  .blister.is-anim .cell {
    opacity: 1;
    transform: none;
    animation: none;
  }

  .blister.is-anim .cell__body {
    animation: none;
  }
}
</style>
