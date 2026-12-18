<script setup lang="ts">
import { onMounted, ref, watch } from 'vue';
import PendingVerificationList from './PendingVerificationList.vue';
import VerificationForm from './VerificationForm.vue';
import { listPendingVerifications, verifyInvocation } from '../api';
import type { PendingInvocationItem, VerificationRequest, VerificationResult } from '../api';

const props = defineProps<{ isOwner: boolean }>();

const items = ref<PendingInvocationItem[]>([]);
const selectedRequestId = ref<string | null>(null);
const loading = ref(false);
const submitting = ref(false);
const result = ref<VerificationResult | null>(null);
const errorMessage = ref<string | null>(null);
const listError = ref<string | null>(null);

async function loadList() {
  if (!props.isOwner) {
    items.value = [];
    return;
  }
  loading.value = true;
  listError.value = null;
  try {
    const page = await listPendingVerifications();
    items.value = page.items;
    if (selectedRequestId.value && !page.items.some((item) => item.requestId === selectedRequestId.value)) {
      selectedRequestId.value = null;
    }
  } catch (error) {
    listError.value = error instanceof Error ? error.message : '加载待核查列表失败';
  } finally {
    loading.value = false;
  }
}

function select(requestId: string) {
  selectedRequestId.value = requestId;
  result.value = null;
  errorMessage.value = null;
}

async function submit(request: VerificationRequest) {
  if (!selectedRequestId.value) {
    return;
  }
  submitting.value = true;
  errorMessage.value = null;
  try {
    result.value = await verifyInvocation(selectedRequestId.value, request);
    await loadList();
  } catch (error) {
    result.value = null;
    errorMessage.value = error instanceof Error ? error.message : '核查提交失败';
  } finally {
    submitting.value = false;
  }
}

watch(
  () => props.isOwner,
  (isOwner) => {
    if (isOwner) {
      void loadList();
    }
  }
);

onMounted(loadList);
</script>

<template>
  <div v-if="isOwner" class="verification-panel">
    <p v-if="listError" class="error" role="alert">{{ listError }}</p>
    <p v-else-if="loading">加载待核查调用…</p>
    <PendingVerificationList
      :items="items"
      :is-owner="isOwner"
      :selected-request-id="selectedRequestId"
      @select="select"
    />
    <VerificationForm
      :request-id="selectedRequestId"
      :submitting="submitting"
      :result="result"
      :error-message="errorMessage"
      @submit="submit"
    />
  </div>
  <div v-else data-testid="verification-forbidden">
    <p>人工核查入口仅对 Owner 可见。</p>
  </div>
</template>

<style scoped>
.verification-panel {
  display: grid;
  gap: 1rem;
}
.error {
  color: #b91c1c;
}
</style>
