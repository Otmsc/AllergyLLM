<template>
  <section class="stat-pie">
    <h3 class="stat-pie__title">{{ title }}</h3>
    <p v-if="subtitle" class="stat-pie__sub">{{ subtitle }}</p>
    <div v-show="hasData" ref="chartEl" class="stat-pie__chart" role="img" :aria-label="title" />
    <p v-if="!hasData" class="stat-pie__empty">暂无可展示数据</p>
  </section>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts/core'
import { PieChart } from 'echarts/charts'
import { LegendComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

echarts.use([PieChart, TooltipComponent, LegendComponent, CanvasRenderer])

const props = defineProps({
  title: { type: String, required: true },
  subtitle: { type: String, default: '' },
  // items: [{ name, value, color }]，数据必须来自真实接口，由父组件传入
  items: { type: Array, default: () => [] }
})

const chartEl = ref(null)
let chart = null

const hasData = computed(() => props.items.some((item) => Number(item.value) > 0))

function buildOption() {
  return {
    tooltip: {
      trigger: 'item',
      formatter: '{b}：{c}（{d}%）'
    },
    legend: {
      bottom: 0,
      icon: 'rect',
      itemWidth: 10,
      itemHeight: 10,
      textStyle: { color: '#4B554E', fontSize: 17 }
    },
    series: [
      {
        type: 'pie',
        radius: ['42%', '68%'],
        center: ['50%', '44%'],
        avoidLabelOverlap: true,
        itemStyle: { borderColor: '#F2EFE6', borderWidth: 2 },
        label: { color: '#191E1B', fontSize: 17, formatter: '{b}\n{c}' },
        labelLine: { length: 10, length2: 8 },
        data: props.items
          .filter((item) => Number(item.value) > 0)
          .map((item) => ({
            name: item.name,
            value: Number(item.value),
            itemStyle: { color: item.color }
          }))
      }
    ]
  }
}

function render() {
  if (!chartEl.value || !hasData.value) return
  if (!chart) {
    chart = echarts.init(chartEl.value)
  }
  chart.setOption(buildOption(), true)
  chart.resize()
}

function resize() {
  chart?.resize()
}

onMounted(() => {
  nextTick(render)
  window.addEventListener('resize', resize)
})

watch(() => props.items, () => nextTick(render), { deep: true })

onBeforeUnmount(() => {
  window.removeEventListener('resize', resize)
  chart?.dispose()
  chart = null
})
</script>

<style scoped>
.stat-pie {
  padding: 16px;
  border-right: 1px solid var(--line);
  border-bottom: 1px solid var(--line);
}

.stat-pie__title {
  font-family: var(--f-display);
  font-size: calc(1rem * var(--fs-scale));
  font-weight: 600;
}

.stat-pie__sub {
  margin-top: 4px;
  font-size: calc(11px * var(--fs-scale));
  color: var(--ink-3);
}

.stat-pie__chart {
  width: 100%;
  height: 240px;
  margin-top: 8px;
}

.stat-pie__empty {
  padding: 48px 0;
  text-align: center;
  font-size: calc(12px * var(--fs-scale));
  color: var(--ink-3);
}

@media (max-width: 767px) {
  .stat-pie {
    border-right: 0;
  }
}
</style>
