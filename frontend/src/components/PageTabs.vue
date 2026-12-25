<template>
  <div class="page-tabs" role="tablist" :aria-label="label">
    <button
      v-for="item in items"
      :key="item.key"
      class="page-tabs__btn"
      :class="{ 'is-active': item.key === modelValue }"
      type="button"
      role="tab"
      :aria-selected="item.key === modelValue"
      @click="$emit('update:modelValue', item.key)"
    >
      {{ item.label }}
    </button>
  </div>
</template>

<script setup>
defineProps({
  modelValue: { type: String, required: true },
  items: { type: Array, required: true },
  label: { type: String, default: '' }
})
defineEmits(['update:modelValue'])
</script>

<style scoped>
.page-tabs {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px;
  margin-bottom: 20px;
  border-bottom: 1px solid var(--line);
}

.page-tabs__btn {
  position: relative;
  height: 38px;
  padding: 0 16px;
  border: 0;
  background: none;
  color: var(--ink-3);
  font-family: var(--f-sans);
  font-size: calc(13.5px * var(--fs-scale));
  letter-spacing: 0.02em;
  cursor: pointer;
  transition: color var(--dur-fast) var(--ease);
}

.page-tabs__btn + .page-tabs__btn::before {
  content: "";
  position: absolute;
  top: 11px;
  bottom: 11px;
  left: 0;
  width: 1px;
  background: var(--line);
}

.page-tabs__btn:hover {
  color: var(--ink);
}

.page-tabs__btn.is-active {
  color: var(--ink);
  font-weight: 600;
}

.page-tabs__btn.is-active::after {
  content: "";
  position: absolute;
  right: 12px;
  bottom: -1px;
  left: 12px;
  height: 2px;
  background: var(--red);
}

@media (max-width: 767px) {
  .page-tabs {
    margin-bottom: 14px;
  }

  .page-tabs__btn {
    height: 36px;
    padding: 0 12px;
    font-size: calc(13px * var(--fs-scale));
  }
}
</style>
