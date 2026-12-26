<template>
  <div ref="container" class="knowledge-graph" role="img" aria-label="可交互的非遗美食文化知识图谱">
    <div v-if="!nodes.length" class="graph-empty">图谱数据加载中…</div>
  </div>
</template>

<script setup lang="ts">
import { init, use, type EChartsType } from 'echarts/core'
import { GraphChart } from 'echarts/charts'
import { LegendComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import type { GraphEdge, GraphNode } from '../api/intelligenceApi'

use([GraphChart, LegendComponent, TooltipComponent, CanvasRenderer])

const props = defineProps<{ nodes: GraphNode[]; edges: GraphEdge[] }>()
const emit = defineEmits<{ selectFood: [foodId: number, foodName: string] }>()
const container = ref<HTMLDivElement>()
let chart: EChartsType | undefined
let resizeObserver: ResizeObserver | undefined

const categories = [
  { name: '美食', color: '#a54135' },
  { name: '地域', color: '#24665e' },
  { name: '风味', color: '#b68535' },
  { name: '非遗级别', color: '#735486' },
  { name: '食材', color: '#66824d' },
  { name: '工艺', color: '#607b8b' }
]
const typeCategory: Record<GraphNode['type'], number> = {
  food: 0, region: 1, taste: 2, heritage: 3, ingredient: 4, process: 5
}

const render = async () => {
  await nextTick()
  if (!container.value || !props.nodes.length) return
  chart ??= init(container.value)
  chart.setOption({
    animationDuration: 650,
    animationEasingUpdate: 'quinticInOut',
    color: categories.map(category => category.color),
    legend: {
      bottom: 4,
      itemWidth: 9,
      itemHeight: 9,
      textStyle: { color: '#66736f', fontSize: 11 },
      data: categories.map(category => category.name)
    },
    tooltip: {
      backgroundColor: 'rgba(24, 48, 44, .94)',
      borderWidth: 0,
      textStyle: { color: '#fff' },
      formatter: (params: { dataType?: string; data?: { label?: string; description?: string; relation?: string } }) => {
        if (params.dataType === 'edge') return params.data?.relation ?? ''
        return `<strong>${params.data?.label ?? ''}</strong><br/>${params.data?.description ?? ''}`
      }
    },
    series: [{
      type: 'graph',
      layout: 'force',
      top: 12,
      bottom: 48,
      left: 12,
      right: 12,
      roam: true,
      draggable: true,
      categories: categories.map(category => ({ name: category.name })),
      force: { repulsion: 250, edgeLength: [68, 138], gravity: 0.08, friction: 0.18 },
      label: { show: true, position: 'bottom', distance: 5, fontSize: 11, color: '#293c37', formatter: '{b}' },
      edgeLabel: { show: false },
      emphasis: { focus: 'adjacency', lineStyle: { width: 3 } },
      lineStyle: { color: '#b7b6a9', width: 1.1, curveness: 0.12, opacity: 0.72 },
      data: props.nodes.map(node => ({
        id: node.id,
        name: node.label,
        label: node.label,
        description: node.description,
        category: typeCategory[node.type],
        foodId: node.foodId,
        symbolSize: node.type === 'food' ? 40 : Math.max(18, node.weight * 2.25),
        itemStyle: node.type === 'food'
          ? { borderColor: '#f8f4e9', borderWidth: 3, shadowBlur: 12, shadowColor: 'rgba(98, 42, 34, .24)' }
          : { borderColor: '#f8f4e9', borderWidth: 2 }
      })),
      links: props.edges.map(edge => ({
        source: edge.source,
        target: edge.target,
        relation: edge.label,
        value: edge.relation
      }))
    }]
  }, true)
  chart.off('click')
  chart.on('click', params => {
    const data = params.data as { foodId?: number; label?: string }
    if (params.dataType === 'node' && data.foodId) emit('selectFood', data.foodId, data.label ?? '这道美食')
  })
}

watch(() => [props.nodes, props.edges], render, { deep: true })
onMounted(() => {
  void render()
  if (container.value) {
    resizeObserver = new ResizeObserver(() => chart?.resize())
    resizeObserver.observe(container.value)
  }
})
onBeforeUnmount(() => {
  resizeObserver?.disconnect()
  chart?.dispose()
})
</script>

<style scoped>
.knowledge-graph {
  position: relative;
  width: 100%;
  height: 520px;
  min-height: 360px;
}

.graph-empty {
  height: 100%;
  display: grid;
  place-items: center;
  color: #7d8984;
  font-size: 14px;
}

@media (max-width: 640px) {
  .knowledge-graph { height: 420px; }
}
</style>
