<script setup lang="ts">
import { onMounted, ref } from 'vue';
import DependencyGraphView from '../components/DependencyGraphView.vue';
import { getGraph, listBranches } from '../api';
import type { BranchView, GraphView } from '../api';

const branches = ref<BranchView[]>([]);
const graph = ref<GraphView | null>(null);
const selectedBranch = ref('');
const errorMessage = ref('');

async function load() {
  errorMessage.value = '';
  try {
    graph.value = await getGraph(selectedBranch.value || undefined);
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '加载图谱失败';
  }
}

async function loadBranches() {
  try {
    branches.value = await listBranches();
  } catch {
    branches.value = [];
  }
}

async function changeBranch() {
  await load();
}

onMounted(async () => {
  await loadBranches();
  await load();
});
</script>

<template>
  <main class="graph-page">
    <h1>知识图谱</h1>
    <div class="filters">
      <label>
        分支筛选
        <select v-model="selectedBranch" @change="changeBranch">
          <option value="">全部分支</option>
          <option v-for="branch in branches" :key="branch.id" :value="branch.id">{{ branch.branchName }}</option>
        </select>
      </label>
    </div>
    <p v-if="errorMessage" class="error" role="alert">{{ errorMessage }}</p>
    <DependencyGraphView v-if="graph" :graph="graph" />
    <p v-else-if="!errorMessage">加载中…</p>
  </main>
</template>

<style scoped>
.graph-page {
  padding: 1.5rem;
}
.filters {
  margin-bottom: 1rem;
}
.error {
  color: #b91c1c;
}
</style>
