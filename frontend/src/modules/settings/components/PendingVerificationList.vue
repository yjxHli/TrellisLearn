<script setup lang="ts">
import type { PendingInvocationItem } from '../api';

defineProps<{
  items: PendingInvocationItem[];
  isOwner: boolean;
  selectedRequestId?: string | null;
}>();
const emit = defineEmits<{ (e: 'select', requestId: string): void }>();
</script>

<template>
  <section v-if="isOwner" class="pending-list" data-testid="pending-verification-list">
    <h2>待核查调用</h2>
    <p v-if="items.length === 0" data-testid="pending-empty">暂无待核查调用</p>
    <ul v-else>
      <li
        v-for="item in items"
        :key="item.requestId"
        :class="{ selected: selectedRequestId === item.requestId }"
        :data-request-id="item.requestId"
      >
        <div class="row">
          <span>调用 ID：{{ item.callId }}</span>
          <span>请求 ID：{{ item.requestId }}</span>
          <span>状态：{{ item.status }}</span>
          <span>用量真实性：{{ item.usageTruthStatus }}</span>
          <span>失败分类：{{ item.failureCategory || '—' }}</span>
        </div>
        <div class="row sub">
          <span>业务任务：{{ item.aiTaskRef }}</span>
          <span>用途：{{ item.purposeCode }}</span>
          <span>模型：{{ item.modelDisplayName }}</span>
        </div>
        <div class="row sub">
          <span>预留合计：{{ item.reservedTokensTotal }} tokens</span>
          <span>
            账本：{{ item.ledgerEvents.map((event) => `${event.eventType}:${event.reservedTokens}`).join('，') || '—' }}
          </span>
        </div>
        <button type="button" class="btn" @click="emit('select', item.requestId)">选择核查</button>
      </li>
    </ul>
  </section>
</template>

<style scoped>
.pending-list {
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
li.selected {
  border-color: #2563eb;
  background: #eff6ff;
}
.row {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  margin-bottom: 0.35rem;
}
.sub {
  color: #475569;
  font-size: 0.85rem;
}
</style>
