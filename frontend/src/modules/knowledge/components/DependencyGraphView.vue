<script setup lang="ts">
import { computed } from 'vue';
import type { GraphNode, GraphView } from '../api';
import { formatConfidence, formatEvidence, formatStatus } from '../display';

const props = defineProps<{ graph: GraphView }>();

const nodeTitle = computed<Record<string, string>>(() => {
  const map: Record<string, string> = {};
  for (const node of props.graph.nodes) {
    map[node.id] = node.title;
  }
  return map;
});

function titleOf(nodeRef: string): string {
  return nodeTitle.value[nodeRef] || nodeRef;
}

function nodes(): GraphNode[] {
  return props.graph.nodes;
}
</script>

<template>
  <section class="graph-view" data-testid="dependency-graph">
    <h2>知识图谱</h2>
    <p v-if="graph.truncated" class="hint">{{ graph.truncationHint || '图谱节点过多，已按局部展示' }}</p>
    <div class="nodes">
      <h3>节点</h3>
      <p v-if="nodes().length === 0">暂无已归类知识点节点（缓冲区条目不进入主图谱）</p>
      <ul>
        <li v-for="node in nodes()" :key="`${node.type}-${node.id}`" :data-node-id="node.id">
          {{ node.title }} <span class="hint">（{{ node.type }}）</span>
        </li>
      </ul>
    </div>
    <div class="edges">
      <h3>依赖边</h3>
      <p v-if="graph.edges.length === 0">暂无依赖边</p>
      <ul>
        <li v-for="edge in graph.edges" :key="edge.id" :data-edge-id="edge.id">
          <div class="line">
            <span>{{ titleOf(edge.prerequisitePointRef) }} → {{ titleOf(edge.dependentPointRef) }}</span>
            <span>{{ edge.kind }}</span>
            <span class="badge" :class="edge.status">{{ formatStatus(edge.status) }}</span>
            <span>来源层级：{{ edge.sourceLayer }}</span>
            <span data-testid="graph-edge-confidence">置信度：{{ formatConfidence(edge.confidence) }}</span>
          </div>
          <div class="line sub">
            <span data-testid="graph-edge-rationale">依据：{{ edge.rationale || '无说明' }}</span>
            <span data-testid="graph-edge-evidence">证据：{{ formatEvidence(edge.evidence) }}</span>
          </div>
        </li>
      </ul>
    </div>
  </section>
</template>

<style scoped>
.graph-view {
  background: #fff;
  padding: 1rem;
  border-radius: 6px;
}
ul {
  list-style: none;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 0.5rem;
}
li {
  border: 1px solid #e2e8f0;
  border-radius: 6px;
  padding: 0.5rem 0.75rem;
}
.line {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
}
.sub {
  color: #475569;
  font-size: 0.85rem;
  margin-top: 0.25rem;
}
.badge {
  padding: 0.05rem 0.45rem;
  border-radius: 999px;
  background: #e2e8f0;
}
.badge.pending {
  background: #fef3c7;
}
.badge.active {
  background: #dcfce7;
}
.hint {
  color: #64748b;
  font-size: 0.82rem;
}
</style>
