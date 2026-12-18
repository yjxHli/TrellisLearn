<script setup lang="ts">
import { ref, watch } from 'vue';
import type { VerificationRequest, VerificationResult } from '../api';

const props = defineProps<{
  requestId: string | null;
  submitting?: boolean;
  result?: VerificationResult | null;
  errorMessage?: string | null;
}>();
const emit = defineEmits<{ (e: 'submit', request: VerificationRequest): void }>();

const outcome = ref<'A' | 'B' | 'C' | 'D'>('A');
const actualTokens = ref('');
const evidenceRef = ref('');
const reason = ref('');
const executionOutcome = ref<'' | 'succeeded' | 'failed'>('');
const localErrors = ref<string[]>([]);

watch(
  () => props.requestId,
  () => {
    localErrors.value = [];
  }
);

function validate(): VerificationRequest | null {
  const errors: string[] = [];
  if (!['A', 'B', 'C', 'D'].includes(outcome.value)) {
    errors.push('请选择核查结论 A/B/C/D');
  }
  if (!evidenceRef.value.trim()) {
    errors.push('核查证据引用 evidenceRef 必填');
  }
  if (!reason.value.trim()) {
    errors.push('核查原因 reason 必填');
  }
  const tokensText = actualTokens.value.trim();
  let tokens: number | undefined;
  if (outcome.value === 'A') {
    if (!tokensText) {
      errors.push('结论 A 必须填写可核验的实际 Token 用量 actualTokens');
    } else if (!/^\d+$/.test(tokensText)) {
      errors.push('actualTokens 必须为非负整数');
    } else {
      tokens = Number(tokensText);
    }
  } else if (tokensText) {
    errors.push('仅结论 A 允许填写 actualTokens');
  }
  let normalizedExecutionOutcome: 'succeeded' | 'failed' | undefined;
  if (executionOutcome.value) {
    if (outcome.value !== 'C') {
      errors.push('仅结论 C 允许填写执行结果证据结论');
    } else if (!['succeeded', 'failed'].includes(executionOutcome.value)) {
      errors.push('执行结果证据结论仅允许 succeeded 或 failed');
    } else {
      normalizedExecutionOutcome = executionOutcome.value;
    }
  }
  localErrors.value = errors;
  if (errors.length > 0) {
    return null;
  }
  return {
    outcome: outcome.value,
    actualTokens: tokens,
    evidenceRef: evidenceRef.value.trim(),
    reason: reason.value.trim(),
    confirmation: 'confirm',
    ...(normalizedExecutionOutcome ? { executionOutcome: normalizedExecutionOutcome } : {})
  };
}

function submit() {
  if (!props.requestId) {
    localErrors.value = ['请先在待核查列表中选择一条调用'];
    return;
  }
  const request = validate();
  if (request) {
    emit('submit', request);
  }
}
</script>

<template>
  <section class="verification-form" data-testid="verification-form">
    <h2>人工核查</h2>
    <p v-if="!requestId" class="hint">请选择待核查调用后填写核查结论。</p>
    <form @submit.prevent="submit">
      <label>
        核查结论
        <select v-model="outcome" name="outcome" data-testid="outcome-select">
          <option value="A">A. 服务商证据确认成功且用量可核验</option>
          <option value="B">B. 确认未执行或失败且无费用</option>
          <option value="C">C. 已确认执行但无法取得真实用量</option>
          <option value="D">D. 核查后仍无法确定</option>
        </select>
      </label>
      <label>
        实际 Token 用量（仅结论 A 必填）
        <input v-model="actualTokens" name="actualTokens" data-testid="actual-tokens" inputmode="numeric" />
      </label>
      <label>
        执行结果证据结论（仅结论 C 可选；不填写则保持原执行状态）
        <select
          v-model="executionOutcome"
          name="executionOutcome"
          data-testid="execution-outcome-select"
        >
          <option value="">未提供执行结果证据（保持原状态）</option>
          <option value="succeeded">succeeded（证据支持执行成功）</option>
          <option value="failed">failed（证据支持执行失败）</option>
        </select>
      </label>
      <label>
        核查证据引用（evidenceRef，必填）
        <input v-model="evidenceRef" name="evidenceRef" data-testid="evidence-ref" placeholder="服务商账单/控制台截图引用/工单号" />
      </label>
      <label>
        操作原因（reason，必填）
        <textarea v-model="reason" name="reason" data-testid="verification-reason" rows="2" />
      </label>
      <button type="submit" :disabled="submitting || !requestId" data-testid="submit-verification">
        {{ submitting ? '提交中…' : '提交核查' }}
      </button>
    </form>

    <ul v-if="localErrors.length > 0" class="errors" role="alert" data-testid="form-errors">
      <li v-for="message in localErrors" :key="message">{{ message }}</li>
    </ul>
    <p v-if="errorMessage" class="error" role="alert" data-testid="verification-error">{{ errorMessage }}</p>

    <div v-if="result" class="result" data-testid="verification-result">
      <h3>核查结果</h3>
      <p>请求 ID：{{ result.requestId }}</p>
      <p>执行状态：{{ result.status }} · 用量真实性：{{ result.usageTruthStatus }}</p>
      <p v-if="result.usageTruthStatus === 'unavailable'">
        C 结论：不写入实际用量、不释放预留、不重复结算；后续凭可核验账单追加 adjust。
      </p>
      <p v-if="result.idempotentReplay" data-testid="idempotent-replay">幂等重放：未重复结算/释放</p>
      <p>审计事件：{{ result.auditEventRef }}</p>
      <p v-if="result.usageRecordRef">用量记录：{{ result.usageRecordRef }}</p>
      <p>
        账本处理：
        {{
          result.ledgerEvents.length === 0
            ? '无新增账本事件'
            : result.ledgerEvents.map((event) => `${event.eventType}(${event.tokens})`).join('，')
        }}
      </p>
    </div>
  </section>
</template>

<style scoped>
.verification-form {
  background: #fff;
  padding: 1rem;
  border-radius: 6px;
}
form {
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
}
label {
  display: flex;
  flex-direction: column;
  gap: 0.3rem;
  font-size: 0.9rem;
}
input,
select,
textarea {
  padding: 0.45rem;
  border: 1px solid #cbd5e1;
  border-radius: 4px;
}
.errors,
.error {
  color: #b91c1c;
}
.hint {
  color: #64748b;
}
.result {
  margin-top: 1rem;
  padding: 0.75rem;
  background: #f0fdf4;
  border: 1px solid #86efac;
  border-radius: 6px;
}
</style>
