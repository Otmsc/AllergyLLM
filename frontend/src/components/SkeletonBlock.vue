<template>
  <div class="skel" :class="`skel--${variant}`" aria-hidden="true">
    <!-- 表格行骨架：药库列表等 -->
    <template v-if="variant === 'table'">
      <div class="skel__row skel__row--head">
        <span class="skeleton__line skel__cell" style="width: 40px"></span>
        <span class="skeleton__line skel__cell"></span>
        <span class="skeleton__line skel__cell"></span>
        <span class="skeleton__line skel__cell"></span>
      </div>
      <div v-for="n in rows" :key="n" class="skel__row">
        <span class="skel__thumb"></span>
        <span class="skeleton__line skel__cell"></span>
        <span class="skeleton__line skel__cell"></span>
        <span class="skeleton__line skel__cell"></span>
      </div>
    </template>

    <!-- 详情页双栏骨架：左图右文 -->
    <template v-else-if="variant === 'detail'">
      <div class="skel__side">
        <span class="skel__photo"></span>
        <span class="skeleton__line"></span>
        <span class="skeleton__line"></span>
      </div>
      <div class="skel__main">
        <span class="skeleton__line skel__title"></span>
        <span v-for="n in rows" :key="n" class="skeleton__line"></span>
      </div>
    </template>

    <!-- 对话气泡骨架：历史消息加载 -->
    <template v-else-if="variant === 'chat'">
      <div v-for="n in rows" :key="n" class="skel__bubble" :class="{ 'skel__bubble--user': n % 2 === 1 }">
        <span class="skeleton__line"></span>
        <span class="skeleton__line"></span>
      </div>
    </template>

    <!-- 默认：纯文本行 -->
    <div v-else class="skeleton">
      <span v-for="n in rows" :key="n" class="skeleton__line"></span>
    </div>
  </div>
</template>

<script setup>
defineProps({
  variant: {
    type: String,
    default: 'lines',
    validator: (value) => ['lines', 'table', 'detail', 'chat'].includes(value)
  },
  rows: { type: Number, default: 3 }
})
</script>

<style scoped>
.skel {
  padding: 8px 0;
}

/* 全局 shimmer 线条原用于 div，这里 span 需要块级显示 */
.skel .skeleton__line {
  display: block;
}

.skel__row .skel__cell {
  width: 100%;
}

/* 表格变体 */
.skel__row {
  display: grid;
  grid-template-columns: 56px minmax(0, 2fr) minmax(0, 1fr) minmax(0, 1.4fr);
  gap: 16px;
  align-items: center;
  padding: 10px 8px;
  border-bottom: 1px solid var(--line);
}

.skel__row--head {
  grid-template-columns: 56px minmax(0, 2fr) minmax(0, 1fr) minmax(0, 1.4fr);
  border-bottom: 1px solid var(--line-2);
}

.skel__row--head .skel__cell {
  height: 9px;
}

.skel__thumb {
  width: 44px;
  height: 32px;
  border-radius: 1px;
  background: linear-gradient(90deg, var(--paper-2), var(--paper), var(--paper-2));
  background-size: 240px 100%;
  animation: ledgerShimmer 1.4s linear infinite;
}

/* 详情变体 */
.skel--detail {
  display: grid;
  grid-template-columns: 300px minmax(0, 1fr);
  gap: 34px;
  align-items: start;
}

.skel__side,
.skel__main {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.skel__photo {
  width: 100%;
  aspect-ratio: 4 / 3;
  border-radius: 2px;
  background: linear-gradient(90deg, var(--paper-2), var(--paper), var(--paper-2));
  background-size: 240px 100%;
  animation: ledgerShimmer 1.4s linear infinite;
}

.skel__title {
  height: 22px;
  width: 55%;
}

/* 对话变体 */
.skel__bubble {
  display: flex;
  flex-direction: column;
  gap: 10px;
  max-width: 72%;
  padding: 14px 16px;
  margin-bottom: 14px;
  border: 1px solid var(--line);
  border-radius: 2px;
}

.skel__bubble--user {
  margin-left: auto;
  max-width: 52%;
}

@media (max-width: 860px) {
  .skel--detail {
    grid-template-columns: 1fr;
    gap: 22px;
  }

  .skel__side {
    max-width: 320px;
  }

  .skel__row {
    grid-template-columns: 56px minmax(0, 2fr) minmax(0, 1fr);
  }

  .skel__row .skel__cell:last-child {
    display: none;
  }
}
</style>
