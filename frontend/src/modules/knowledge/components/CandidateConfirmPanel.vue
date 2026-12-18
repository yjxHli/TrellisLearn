<script setup lang="ts">
import { reactive } from 'vue';
import type { DependencyView } from '../api';
import { formatConfidence, formatEvidence } from '../display';

const props = defineProps<{ candidates: DependencyView[] }>();
const emit = defineEmits<{ (e: 'decide', payload: { id: string; decision: 'confirm' | 'reject'; reason: string }): void }>();

const reasons = reactive<Record<string, string>>({});

function decide(dependency: DependencyView, decision: 'confirm' | 'reject') {
  const reason = (reasons[dependency.id] || '').trim() || (decision === 'confirm' ? '用户确认依赖' : '用户拒绝依赖');
  emit('decide', { id: dependency.id, decision, reason });
}

function valueFor(dependencyId: string): string {
  return reasons[dependencyId] || '';
}

function updateReason(dependencyId: string, value: string) {
  reasons[dependencyId] = value;
}

function pendingCandidates(): DependencyView[] {
  return props.candidates.filter((item) => item.status === 'pending');
}
</script>

<template>
  <section class="candidate-panel" data-testid="candidate-confirm-panel">
    <h2>待确认依赖候选</h2>
    <p v-if="pendingCandidates().length === 0">暂无待确认依赖候选</p>
    <ul v-else>
      <li
        v-for="dependency in pendingCandidates()"
        :key="dependency.id"
        :data-candidate-id="dependency.id"
        :data-source-layer="dependency.sourceLayer"
      >
        <div class="line">
          <strong>{{ dependency.sourceLayer }}</strong>
          <span class="badge pending">待确认</span>
          <span>置信度：{{ formatConfidence(dependency.confidence) }}</span>
          <span>{{ dependency.prerequisitePointRef }} → {{ dependency.dependentPointRef }}</span>
          <span>{{ dependency.kind }}</span>
        </div>
        <p class="rationale">依据：{{ dependency.rationale || '无说明' }}</p>
        <p class="evidence">证据：{{ formatEvidence(dependency.evidence) }}</p>
        <p v-if="dependency.pendingReason" class="hint">待确认原因：{{ dependency.pendingReason }}</p>
        <div class="actions">
          <input
            :value="valueFor(dependency.id)"
            placeholder="裁决原因"
            :data-reason-input="dependency.id"
            @input="updateReason(dependency.id, ($event.target as HTMLInputElement).value)"
          />
          <button type="button" :data-confirm="dependency.id" @click="decide(dependency, 'confirm')">确认依赖</button>
          <button type="button" :data-reject="dependency.id" @click="decide(dependency, 'reject')">拒绝依赖</button>
        </div>
      </li>
    </ul>
    <p class="hint">高/低置信度均不改变待确认状态，必须由用户确认后才生效。</p>
  </section>
</template>

<style scoped>
.candidate-panel {
  background: #fff;
  padding: 1rem;
  border-radius: 6px;
}
ul {
  list-style: none;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
}
li {
  border: 1px solid #e2e8f0;
  border-radius: 6px;
  padding: 0.75rem;
}
.line {
  display: flex;
  flex-wrap: wrap;
  gap: 0.6rem;
  align-items: center;
  margin-bottom: 0.35rem;
}
.badge.pending {
  background: #fef3c7;
  padding: 0.1rem 0.45rem;
  border-radius: 999px;
}
.hint {
  color: #64748b;
  font-size: 0.82rem;
}
.actions {
  display: flex;
  gap: 0.5rem;
  margin-top: 0.5rem;
}
</style>
