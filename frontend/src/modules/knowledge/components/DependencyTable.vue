<script setup lang="ts">
import type { DependencyView } from '../api';
import { formatConfidence, formatEvidence, formatStatus } from '../display';

defineProps<{ dependencies: DependencyView[] }>();
</script>

<template>
  <section class="dependency-table" data-testid="dependency-table">
    <h2>知识依赖列表</h2>
    <p v-if="dependencies.length === 0">暂无依赖关系</p>
    <table v-else>
      <thead>
        <tr>
          <th>前置知识点</th>
          <th>后置知识点</th>
          <th>类型</th>
          <th>状态</th>
          <th>来源层级</th>
          <th>置信度</th>
          <th>判定依据</th>
          <th>证据</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="dependency in dependencies" :key="dependency.id" :data-dependency-id="dependency.id">
          <td>{{ dependency.prerequisitePointRef }}</td>
          <td>{{ dependency.dependentPointRef }}</td>
          <td>{{ dependency.kind }}</td>
          <td>
            <span class="badge" :class="dependency.status">{{ formatStatus(dependency.status) }}</span>
          </td>
          <td>{{ dependency.sourceLayer }}</td>
          <td data-testid="dependency-confidence">{{ formatConfidence(dependency.confidence) }}</td>
          <td data-testid="dependency-rationale">{{ dependency.rationale || '无说明' }}</td>
          <td data-testid="dependency-evidence">{{ formatEvidence(dependency.evidence) }}</td>
        </tr>
      </tbody>
    </table>
    <p class="hint">置信度与依据仅用于辅助查看，不替代用户确认；待确认依赖不约束学习顺序。</p>
  </section>
</template>

<style scoped>
.dependency-table {
  background: #fff;
  padding: 1rem;
  border-radius: 6px;
  overflow-x: auto;
}
table {
  border-collapse: collapse;
  width: 100%;
  font-size: 0.88rem;
}
th,
td {
  border-bottom: 1px solid #e2e8f0;
  padding: 0.45rem;
  text-align: left;
  vertical-align: top;
}
.badge {
  padding: 0.1rem 0.45rem;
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
