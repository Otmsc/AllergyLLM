<template>
  <div class="reg" :aria-label="ariaLabel">
    <div class="reg__group">
      <span v-for="item in items" :key="item.label" class="reg__item">
        <span class="reg__k">{{ item.label }}</span>
        <span class="reg__v">{{ item.value }}</span>
      </span>
    </div>
    <span v-if="aside" class="reg__item">
      <span class="reg__k">{{ asideLabel }}</span>
      <span class="reg__v">{{ aside }}</span>
    </span>
  </div>
</template>

<script setup>
defineProps({
  items: { type: Array, default: () => [] },
  asideLabel: { type: String, default: '' },
  aside: { type: String, default: '' }
})

const ariaLabel = '登记信息'
</script>
