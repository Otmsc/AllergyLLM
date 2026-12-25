<template>
  <section class="ritual" :class="{ 'is-reduced': reduced }" aria-label="比对过程演示：药片剖面中的成分逐项与你的过敏记录比对">
    <div
      class="ritual__stage"
      @pointerdown="startHold"
      @pointerup="endHold"
      @pointerleave="endHold"
      @pointercancel="endHold"
    >
      <span class="ritual__cap mono">成分剖面 · 模拟比对</span>

      <div class="pill">
        <span class="pill__half pill__half--top"></span>
        <span class="pill__half pill__half--bottom"></span>
        <span class="pill__seam"></span>
        <span class="pill__layer pill__layer--coat"></span>
        <span class="pill__layer pill__layer--core"></span>
      </div>

      <span class="beam"></span>

      <span v-for="index in 6" :key="index" class="grain" :class="`grain--${index}`"></span>

      <div class="target">
        <span class="target__cap mono">你的过敏记录</span>
        <strong>{{ targetName }}</strong>
        <span class="target__hint mono">{{ hits.length ? `命中 ${hits.length} 项` : '逐项比对' }}</span>
        <span class="target__pulse"></span>
      </div>
    </div>

    <div class="ritual__foot">
      <div class="ritual__caption">
        <span class="ritual__dot"></span>
        <span>{{ caption }}</span>
        <span v-if="!reduced" class="ritual__speed mono">{{ speed > 1 ? '1.5×' : '长按加速' }}</span>
        <span class="ritual__note">仅演示比对过程，不改变已生成的结论</span>
      </div>
      <button class="link-quiet" type="button" @click="finish">跳过</button>
    </div>
  </section>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'

const props = defineProps({
  hits: { type: Array, default: () => [] },
  reduced: { type: Boolean, default: false }
})
const emit = defineEmits(['done'])

const elapsed = ref(0)
const speed = ref(1)
const targetName = computed(() => props.hits[0]?.allergenName || '等待比对结果')
const caption = computed(() => {
  if (props.reduced) return '已直接呈现比对终态'
  if (elapsed.value < 600) return '读取药品与成分'
  if (elapsed.value < 1200) return '扫描成分表'
  if (elapsed.value < 1900) return '剖开药片，提取成分'
  if (elapsed.value < 2600) return '成分颗粒逐项飞向你的过敏记录'
  return '命中点已标记，结论生效'
})

let timer = null
let holdTimer = null
let done = false

function startHold() {
  if (props.reduced) return
  clearTimeout(holdTimer)
  holdTimer = setTimeout(() => {
    speed.value = 1.5
  }, 350)
}

function endHold() {
  clearTimeout(holdTimer)
  speed.value = 1
}

function tick() {
  elapsed.value += 100 * speed.value
  if (elapsed.value >= 3200) finish()
}

function finish() {
  if (done) return
  done = true
  clearInterval(timer)
  clearTimeout(holdTimer)
  emit('done')
}

onMounted(() => {
  if (props.reduced) {
    elapsed.value = 3200
    done = true
    emit('done')
    return
  }
  timer = setInterval(tick, 100)
})

onBeforeUnmount(() => {
  clearInterval(timer)
  clearTimeout(holdTimer)
})
</script>

<style scoped>
.ritual {
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-1);
  background: var(--gradient-card);
  box-shadow: var(--shadow-md);
  overflow: hidden;
}

.ritual__stage {
  position: relative;
  height: 190px;
  display: flex;
  align-items: center;
  justify-content: center;
  background-color: var(--paper-deep);
  background-image: linear-gradient(var(--rule) 1px, transparent 1px),
    linear-gradient(90deg, var(--rule) 1px, transparent 1px);
  background-size: 32px 32px;
  background-position: center;
  overflow: hidden;
}

.ritual__cap {
  position: absolute;
  top: 12px;
  left: 16px;
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.12em;
  color: var(--ink-3);
  text-transform: uppercase;
}

.pill {
  position: relative;
  width: 162px;
  height: 58px;
  animation: pillIn 600ms var(--ease) both;
}

.pill__half {
  position: absolute;
  left: 0;
  width: 162px;
  height: 29px;
  background: var(--surface);
  border: 1.5px solid var(--ink);
}

.pill__half--top {
  top: 0;
  border-radius: 29px 29px 0 0;
  transform-origin: center bottom;
  animation: splitTop 700ms var(--ease) 1200ms both;
}

.pill__half--bottom {
  bottom: 0;
  border-radius: 0 0 29px 29px;
  transform-origin: center top;
  animation: splitBottom 700ms var(--ease) 1200ms both;
}

.pill__seam {
  position: absolute;
  left: 2px;
  right: 2px;
  top: 27.5px;
  height: 1.5px;
  background: var(--ink);
}

.pill__layer {
  position: absolute;
  left: 16px;
  right: 16px;
  height: 7px;
  opacity: 0;
  animation: layerIn 500ms var(--ease) 1350ms both;
}

.pill__layer--coat {
  top: 13px;
  background: var(--pencil-soft);
  border: 1px solid var(--pencil);
}

.pill__layer--core {
  bottom: 13px;
  background: var(--brand-soft);
  border: 1px solid var(--interactive);
}

.beam {
  position: absolute;
  left: 14%;
  right: 14%;
  height: 1.5px;
  background: var(--interactive);
  opacity: 0;
  animation: beamSweep 600ms ease-in-out 600ms both;
}

.grain {
  position: absolute;
  left: 50%;
  top: 50%;
  width: 6px;
  height: 6px;
  background: var(--ink);
  opacity: 0;
  animation: grainFly 900ms cubic-bezier(0.4, 0, 0.3, 1) 1900ms both;
}

.grain--1 { --dx: 148px; --dy: -46px; animation-delay: 1900ms; }
.grain--2 { --dx: 156px; --dy: -18px; animation-delay: 2000ms; }
.grain--3 { --dx: 150px; --dy: 12px; animation-delay: 1960ms; }
.grain--4 { --dx: 138px; --dy: 40px; animation-delay: 2060ms; }
.grain--5 { --dx: 164px; --dy: 4px; animation-delay: 2120ms; }
.grain--6 { --dx: 142px; --dy: -32px; animation-delay: 2180ms; }

.target {
  position: absolute;
  right: 9%;
  top: 50%;
  transform: translateY(-50%);
  width: 156px;
  padding: 10px 12px;
  border: 1px solid var(--rule-strong);
  border-left: 3px solid var(--interactive);
  border-radius: 12px;
  background: rgba(255, 255, 255, 0.9);
  box-shadow: var(--shadow-sm);
  display: flex;
  flex-direction: column;
  gap: 3px;
  opacity: 0;
  animation: targetIn 420ms var(--ease) 2350ms both;
}

.target__cap {
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.08em;
  color: var(--ink-3);
  text-transform: uppercase;
}

.target strong {
  font-family: var(--font-display);
  font-size: calc(0.875rem * var(--fs-scale));
  font-weight: 600;
  color: var(--ink);
}

.target__hint {
  font-size: calc(10px * var(--fs-scale));
  color: var(--interactive);
}

.target__pulse {
  position: absolute;
  right: -7px;
  top: 50%;
  width: 12px;
  height: 12px;
  margin-top: -6px;
  border: 2px solid var(--risk-high);
  border-radius: 50%;
  opacity: 0;
  animation: hitPulse 600ms ease-out 2600ms 2;
}

.ritual__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  padding: 10px 16px;
  border-top: 1px solid var(--rule);
  background: var(--surface);
}

.ritual__caption {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  font-size: calc(0.75rem * var(--fs-scale));
  color: var(--ink-3);
}

.ritual__dot {
  flex: none;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--interactive);
}

.ritual__note {
  margin-left: 6px;
  font-size: calc(0.6875rem * var(--fs-scale));
  color: var(--ink-4);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.ritual__speed {
  flex: none;
  padding: 1px 6px;
  border: 1px solid var(--rule-strong);
  font-size: calc(10px * var(--fs-scale));
  color: var(--ink-3);
  user-select: none;
}

.ritual.is-reduced .pill,
.ritual.is-reduced .pill__half,
.ritual.is-reduced .pill__layer,
.ritual.is-reduced .beam,
.ritual.is-reduced .grain,
.ritual.is-reduced .target,
.ritual.is-reduced .target__pulse {
  animation: none;
}

.ritual.is-reduced .pill__half--top {
  transform: translateY(-9px);
}

.ritual.is-reduced .pill__half--bottom {
  transform: translateY(9px);
}

.ritual.is-reduced .pill__layer,
.ritual.is-reduced .target {
  opacity: 1;
}

.ritual.is-reduced .beam,
.ritual.is-reduced .grain {
  display: none;
}

@keyframes pillIn {
  from { opacity: 0; transform: translateY(6px); }
  to { opacity: 1; transform: translateY(0); }
}

@keyframes beamSweep {
  0% { top: 24%; opacity: 0; }
  20% { opacity: 1; }
  100% { top: 76%; opacity: 1; }
}

@keyframes splitTop {
  to { transform: translateY(-14px); }
}

@keyframes splitBottom {
  to { transform: translateY(14px); }
}

@keyframes layerIn {
  from { opacity: 0; }
  to { opacity: 1; }
}

@keyframes grainFly {
  0% { opacity: 0; transform: scale(0.6); }
  18% { opacity: 1; }
  100% { opacity: 0; transform: translate(var(--dx), var(--dy)) scale(1); }
}

@keyframes targetIn {
  from { opacity: 0; transform: translateY(-50%) translateX(8px); }
  to { opacity: 1; transform: translateY(-50%) translateX(0); }
}

@keyframes hitPulse {
  0% { opacity: 0; transform: scale(0.6); }
  40% { opacity: 1; }
  100% { opacity: 0; transform: scale(2.4); }
}

@media (max-width: 760px) {
  .ritual__stage {
    height: 168px;
  }

  .target {
    right: 5%;
    width: 120px;
  }

  .grain--1, .grain--2, .grain--3, .grain--4, .grain--5, .grain--6 {
    --dx: 92px;
  }

  .ritual__note {
    display: none;
  }
}
</style>
