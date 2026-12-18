<script setup lang="ts">
import { onMounted, ref } from 'vue';
import WorkspaceSummaryView from '../components/WorkspaceSummary.vue';
import { getWorkspaceSummary, updateWorkspaceSections } from '../api';
import type { WorkspaceSummary } from '../api';

const summary = ref<WorkspaceSummary | null>(null);
const errorMessage = ref('');
const savingSections = ref(false);

async function load() {
  errorMessage.value = '';
  try {
    summary.value = await getWorkspaceSummary();
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '加载工作台失败';
  }
}

async function saveSections(modules: Array<{ moduleCode: string; visible: boolean; displayOrder: number }>) {
  savingSections.value = true;
  errorMessage.value = '';
  try {
    await updateWorkspaceSections(modules, '用户调整工作台模块顺序与显示');
    await load();
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '保存模块配置失败';
  } finally {
    savingSections.value = false;
  }
}

onMounted(load);
</script>

<template>
  <main class="workspace-view">
    <h1>学习工作台</h1>
    <p v-if="errorMessage" class="error" role="alert">{{ errorMessage }}</p>
    <WorkspaceSummaryView
      v-if="summary"
      :summary="summary"
      :saving-sections="savingSections"
      @save-sections="saveSections"
    />
    <p v-else-if="!errorMessage">加载中…</p>
  </main>
</template>

<style scoped>
.workspace-view {
  min-height: 60vh;
}
.error {
  color: #b91c1c;
  padding: 0 1.5rem;
}
</style>
