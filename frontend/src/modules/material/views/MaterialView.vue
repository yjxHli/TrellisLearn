<script setup lang="ts">
import { onMounted, ref } from 'vue';
import {
  decideDuplicateDecision,
  getTask,
  listFiles,
  selectReuploadTarget,
  uploadFiles,
  uploadReupload
} from '../api';
import type { DuplicateDecisionResult, FileDetail, ReuploadResponse, TaskDetail } from '../api';

const files = ref<FileDetail[]>([]);
const tasks = ref<TaskDetail[]>([]);
const selectedFiles = ref<File[]>([]);
const instruction = ref('');
const errorMessage = ref('');
const notice = ref('');
const uploading = ref(false);
const reuploadFile = ref<File | null>(null);
const reuploadResult = ref<ReuploadResponse | null>(null);
const reuploadTarget = ref('');
const duplicateTargets = ref<Record<string, string>>({});
const lastDecision = ref<DuplicateDecisionResult | null>(null);

async function loadFiles() {
  try {
    files.value = await listFiles();
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '加载资料列表失败';
  }
}

function onFileChange(event: Event) {
  const input = event.target as HTMLInputElement;
  selectedFiles.value = input.files ? Array.from(input.files) : [];
}

async function submitUpload() {
  errorMessage.value = '';
  notice.value = '';
  if (selectedFiles.value.length === 0) {
    errorMessage.value = '请选择 PNG 或 Markdown 文件';
    return;
  }
  uploading.value = true;
  try {
    const result = await uploadFiles(selectedFiles.value, instruction.value);
    notice.value = result.duplicate ? '重复文件已返回既有任务' : `已上传 ${result.files.length} 个文件`;
    for (const task of result.tasks) {
      await refreshTask(task.taskId);
    }
    await loadFiles();
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '上传失败';
  } finally {
    uploading.value = false;
  }
}

async function refreshTask(taskId: string) {
  try {
    const detail = await getTask(taskId);
    const index = tasks.value.findIndex((item) => item.taskId === taskId);
    if (index >= 0) {
      tasks.value[index] = detail;
    } else {
      tasks.value.unshift(detail);
    }
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '刷新任务状态失败';
  }
}

async function refreshAllTasks() {
  for (const task of [...tasks.value]) {
    await refreshTask(task.taskId);
  }
}

function onReuploadFileChange(event: Event) {
  const input = event.target as HTMLInputElement;
  reuploadFile.value = input.files && input.files.length > 0 ? input.files.item(0) : null;
}

async function submitReupload() {
  errorMessage.value = '';
  notice.value = '';
  reuploadResult.value = null;
  if (!reuploadFile.value) {
    errorMessage.value = '请选择导出的 Markdown 或 PNG 文件重新上传';
    return;
  }
  uploading.value = true;
  try {
    const result = await uploadReupload(reuploadFile.value);
    reuploadResult.value = result;
    notice.value = result.requiresTargetSelection
      ? '匹配不确定：请选择目标条目后再分析（选择前不修改已有知识）'
      : '已匹配原条目并进入分析队列';
    if (!result.requiresTargetSelection) {
      await refreshTask(result.analysisTaskRef);
    }
    await loadFiles();
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '重新上传失败';
  } finally {
    uploading.value = false;
  }
}

async function confirmReuploadTarget() {
  errorMessage.value = '';
  notice.value = '';
  if (!reuploadResult.value || !reuploadTarget.value.trim()) {
    errorMessage.value = '请选择目标条目';
    return;
  }
  try {
    const result = await selectReuploadTarget(
      reuploadResult.value.reuploadId,
      reuploadTarget.value.trim(),
      '用户选择重新上传目标条目'
    );
    reuploadResult.value = result;
    notice.value = '已绑定目标条目并加入分析队列';
    await refreshTask(result.analysisTaskRef);
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '选择目标条目失败';
  }
}

async function onDuplicateDecision(task: TaskDetail, decision: 'merge' | 'new' | 'cancel') {
  errorMessage.value = '';
  notice.value = '';
  const target = duplicateTargets.value[task.taskId];
  if (decision === 'merge' && !target) {
    errorMessage.value = '合并到已有条目必须选择目标条目';
    return;
  }
  try {
    const result = await decideDuplicateDecision(task.taskId, decision, target, `用户选择重复内容裁决：${decision}`);
    lastDecision.value = result;
    notice.value = result.message;
    await refreshTask(task.taskId);
    await loadFiles();
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '重复内容裁决失败';
  }
}

onMounted(loadFiles);
</script>

<template>
  <main class="material-view">
    <h1>资料中心</h1>
    <p v-if="errorMessage" class="error" role="alert">{{ errorMessage }}</p>
    <p v-if="notice" class="notice" role="status">{{ notice }}</p>
    <p v-if="lastDecision" class="hint" data-testid="duplicate-decision-result">
      裁决结果：{{ lastDecision.decision }} · {{ lastDecision.taskStatus }}
      <template v-if="lastDecision.entryRef"> · 条目 {{ lastDecision.entryRef }}</template>
      <template v-if="lastDecision.idempotentReplay"> · 幂等重放</template>
    </p>

    <section class="card">
      <h2>上传资料</h2>
      <p class="hint">支持 PNG 与 Markdown；分析为后台异步任务。</p>
      <div class="form-row">
        <input type="file" name="files" multiple accept=".png,.md,image/png,text/markdown" data-testid="material-files" @change="onFileChange" />
        <input v-model="instruction" placeholder="可选：自定义分析指令" data-testid="material-instruction" />
        <button type="button" :disabled="uploading" data-testid="material-upload" @click="submitUpload">
          {{ uploading ? '上传中…' : '上传并分析' }}
        </button>
      </div>
    </section>

    <section class="card" data-testid="reupload-section">
      <h2>重新上传修正（导出快照不回写）</h2>
      <p class="hint">导出文件仅为快照；外部修改必须通过重新上传进入系统，匹配不确定时需先选择目标条目。</p>
      <div class="form-row">
        <input
          type="file"
          name="reuploadFiles"
          accept=".png,.md,image/png,text/markdown"
          data-testid="reupload-file"
          @change="onReuploadFileChange"
        />
        <button type="button" :disabled="uploading" data-testid="submit-reupload" @click="submitReupload">
          {{ uploading ? '上传中…' : '重新上传' }}
        </button>
      </div>
      <div v-if="reuploadResult" data-testid="reupload-result">
        <p>
          匹配状态：<strong>{{ reuploadResult.matchStatus }}</strong>
          · 是否需选择目标：{{ reuploadResult.requiresTargetSelection ? '是' : '否' }}
        </p>
        <p v-if="reuploadResult.matchedEntryRef">已匹配条目：{{ reuploadResult.matchedEntryRef }}</p>
        <ul v-if="reuploadResult.candidateEntries.length > 0" data-testid="reupload-candidates">
          <li v-for="candidate in reuploadResult.candidateEntries" :key="candidate.entryRef">
            {{ candidate.entryTitle }}（{{ candidate.entryRef }}，{{ candidate.matchReason }}）
          </li>
        </ul>
        <div v-if="reuploadResult.requiresTargetSelection" class="form-row">
          <input
            v-model="reuploadTarget"
            placeholder="输入或选择目标条目 ID"
            data-testid="reupload-target-input"
          />
          <button type="button" data-testid="confirm-reupload-target" @click="confirmReuploadTarget">
            选择目标条目
          </button>
        </div>
      </div>
    </section>

    <section class="card">
      <h2>分析任务</h2>
      <button type="button" data-testid="refresh-tasks" @click="refreshAllTasks">刷新任务状态</button>
      <p v-if="tasks.length === 0" class="hint">本次会话尚未上传任务</p>
      <ul>
        <li v-for="task in tasks" :key="task.taskId" :data-task-id="task.taskId">
          <div>
            <strong>{{ task.originalName }}</strong>
            <span class="badge" :data-task-status="task.taskId">{{ task.taskStatus }}</span>
            <span class="badge">{{ task.processingStage }}</span>
            <span v-if="task.failureCategory" class="error">失败分类：{{ task.failureCategory }}</span>
          </div>
          <div v-if="task.failureReason" class="hint">{{ task.failureReason }}</div>
          <div v-if="task.aiTask" class="hint">
            模型调用：{{ task.aiTask.invocations.map((inv) => `${inv.requestId}(${inv.status})`).join('，') }}
          </div>
          <div
            v-if="task.processingStage === 'duplicate_decision_pending'"
            class="duplicate-decision"
            :data-duplicate-task="task.taskId"
          >
            <p>检测到与已有条目高度重复；选择前不会修改任何知识数据，请选择三选项之一：</p>
            <ul v-if="task.duplicateDecisionDetail?.candidates?.length">
              <li
                v-for="candidate in task.duplicateDecisionDetail.candidates"
                :key="candidate.entryRef"
                :data-candidate-entry="candidate.entryRef"
              >
                {{ candidate.entryTitle }}（{{ candidate.entryRef }}，{{ candidate.matchReason }}
                <template v-if="candidate.matchedPointTitle">，匹配知识点：{{ candidate.matchedPointTitle }}</template>）
              </li>
            </ul>
            <div class="form-row">
              <input
                v-model="duplicateTargets[task.taskId]"
                placeholder="合并目标条目 ID（合并时必填）"
                :data-duplicate-target="task.taskId"
              />
              <button
                type="button"
                :data-duplicate-merge="task.taskId"
                @click="onDuplicateDecision(task, 'merge')"
              >
                合并到已有条目
              </button>
              <button
                type="button"
                :data-duplicate-new="task.taskId"
                @click="onDuplicateDecision(task, 'new')"
              >
                仍作为新条目
              </button>
              <button
                type="button"
                :data-duplicate-cancel="task.taskId"
                @click="onDuplicateDecision(task, 'cancel')"
              >
                取消
              </button>
            </div>
          </div>
        </li>
      </ul>
    </section>

    <section class="card">
      <h2>已上传资料</h2>
      <p v-if="files.length === 0">暂无资料</p>
      <ul>
        <li v-for="file in files" :key="file.fileId" :data-file-id="file.fileId">
          <strong>{{ file.originalName }}</strong>
          <span class="hint">{{ file.mimeType }} · {{ file.sizeBytes }} 字节 · 状态 {{ file.uploadStatus }}</span>
        </li>
      </ul>
    </section>
  </main>
</template>

<style scoped>
.material-view {
  padding: 1.5rem;
  display: flex;
  flex-direction: column;
  gap: 1rem;
}
.card {
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 6px;
  padding: 1rem;
}
.form-row {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
  margin: 0.5rem 0;
}
ul {
  list-style: none;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 0.5rem;
}
.badge {
  display: inline-block;
  padding: 0.05rem 0.4rem;
  border-radius: 999px;
  background: #e2e8f0;
  margin: 0 0.35rem;
  font-size: 0.8rem;
}
.error {
  color: #b91c1c;
}
.notice {
  color: #166534;
}
.hint {
  color: #64748b;
  font-size: 0.85rem;
}
</style>
