<template>
  <div v-if="modelValue" class="admin-modal" role="dialog" aria-modal="true">
    <div class="admin-modal__mask" @click="onMask" />
    <div class="admin-modal__panel" :style="{ maxWidth: width }">
      <header class="admin-modal__head">
        <div>
          <p class="admin-modal__eyebrow mono">{{ eyebrow }}</p>
          <h2 class="admin-modal__title">{{ title }}</h2>
        </div>
        <button class="admin-modal__close" type="button" aria-label="关闭" @click="close">×</button>
      </header>
      <div class="admin-modal__body">
        <slot />
      </div>
      <footer v-if="$slots.footer" class="admin-modal__foot">
        <slot name="footer" />
      </footer>
    </div>
  </div>
</template>

<script setup>
const props = defineProps({
  modelValue: { type: Boolean, default: false },
  title: { type: String, default: '' },
  eyebrow: { type: String, default: '' },
  width: { type: String, default: '760px' },
  closeOnMask: { type: Boolean, default: true }
})

const emit = defineEmits(['update:modelValue'])

function close() {
  emit('update:modelValue', false)
}

function onMask() {
  if (props.closeOnMask) close()
}
</script>

<style scoped>
.admin-modal {
  position: fixed;
  inset: 0;
  z-index: 130;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
}

.admin-modal__mask {
  position: absolute;
  inset: 0;
  background: rgba(25, 30, 27, 0.45);
}

.admin-modal__panel {
  position: relative;
  z-index: 1;
  display: flex;
  flex-direction: column;
  width: 100%;
  max-height: 88vh;
  background: var(--card);
  border: 1px solid var(--ink);
  border-radius: 2px;
}

.admin-modal__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  padding: 20px 22px 14px;
  border-bottom: 2px solid var(--ink);
}

.admin-modal__eyebrow {
  font-size: calc(9.5px * var(--fs-scale));
  letter-spacing: 0.14em;
  color: var(--ink-3);
  text-transform: uppercase;
}

.admin-modal__title {
  margin-top: 5px;
  font-size: calc(1.25rem * var(--fs-scale));
}

.admin-modal__close {
  flex: none;
  width: 30px;
  height: 30px;
  border: 1px solid var(--line-2);
  border-radius: 2px;
  background: transparent;
  color: var(--ink-2);
  font-size: calc(18px * var(--fs-scale));
  line-height: 1;
  cursor: pointer;
}

.admin-modal__close:hover {
  border-color: var(--ink);
  color: var(--ink);
}

.admin-modal__body {
  flex: 1;
  overflow-y: auto;
  padding: 18px 22px 22px;
}

.admin-modal__foot {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 10px;
  padding: 14px 22px 18px;
  border-top: 1px solid var(--line);
}

@media (max-width: 640px) {
  .admin-modal {
    padding: 12px;
  }

  .admin-modal__panel {
    max-height: 92vh;
  }
}
</style>
