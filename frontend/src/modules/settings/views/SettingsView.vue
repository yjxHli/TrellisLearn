<script setup lang="ts">
import { onMounted } from 'vue';
import VerificationPanel from '../components/VerificationPanel.vue';
import { useAuthStore } from '@/stores/auth';

const auth = useAuthStore();

onMounted(async () => {
  if (!auth.loaded) {
    await auth.loadCurrent();
  }
});
</script>

<template>
  <main class="settings-view">
    <h1>系统配置</h1>
    <p class="hint">系统配置为独立设置入口，不计入六个一级业务入口。</p>
    <VerificationPanel v-if="auth.loaded" :is-owner="auth.isOwner" />
  </main>
</template>

<style scoped>
.settings-view {
  padding: 1.5rem;
  display: flex;
  flex-direction: column;
  gap: 1rem;
}
.hint {
  color: #64748b;
}
</style>
