<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { listBranches } from '@/modules/knowledge/api';
import type { BranchView } from '@/modules/knowledge/api';
import {
  adjustPlan,
  confirmPlan,
  createGoal,
  createProposal,
  dailyRecord,
  decideProposal,
  generatePlan,
  getCompletion,
  getCurrentPlan,
  getTodo,
  listGoals,
  listProposals,
  updateTaskStatus
} from '../api';
import type {
  CompletionView,
  DailyRecordResult,
  GoalView,
  PlanView,
  ProposalView,
  TaskView,
  TodoView
} from '../api';

const branches = ref<BranchView[]>([]);
const goals = ref<GoalView[]>([]);
const plan = ref<PlanView | null>(null);
const draft = ref<PlanView | null>(null);
const todo = ref<TodoView | null>(null);
const proposals = ref<ProposalView[]>([]);
const completion = ref<CompletionView | null>(null);
const errorMessage = ref('');
const notice = ref('');
const today = new Date().toISOString().slice(0, 10);
const todoDate = ref(today);

const goalName = ref('');
const goalType = ref('自定义');
const goalPriority = ref(5);
const branchId = ref('');
const dailyBudget = ref(60);
const totalDays = ref<number | ''>('');
const adjustDays = ref<number | ''>('');
const proposalReason = ref('基于今日学习记录重排剩余任务');
const studyInputs = ref<Record<string, string>>({});
const completeFlags = ref<Record<string, boolean>>({});
const lastDailyResult = ref<DailyRecordResult | null>(null);

const displayPlan = computed(() => draft.value || plan.value);
const tasksOfDisplayPlan = computed<TaskView[]>(() => {
  if (!displayPlan.value) {
    return [];
  }
  return displayPlan.value.days.flatMap((day) => day.tasks);
});

async function loadAll() {
  errorMessage.value = '';
  try {
    branches.value = await listBranches();
    goals.value = await listGoals();
    proposals.value = await listProposals();
    try {
      plan.value = await getCurrentPlan();
    } catch {
      plan.value = null;
    }
    if (plan.value) {
      completion.value = await getCompletion(plan.value.id);
    }
    todo.value = await getTodo(todoDate.value);
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '加载学习计划失败';
  }
}

async function onCreateGoal() {
  errorMessage.value = '';
  if (!goalName.value.trim()) {
    errorMessage.value = '请输入学习目标名称';
    return;
  }
  try {
    await createGoal({
      goalName: goalName.value.trim(),
      goalType: goalType.value.trim() || '自定义',
      userPriority: Number(goalPriority.value) || 0
    });
    goalName.value = '';
    notice.value = '学习目标已创建';
    await loadAll();
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '创建学习目标失败';
  }
}

async function onGenerate() {
  errorMessage.value = '';
  notice.value = '';
  if (!branchId.value) {
    errorMessage.value = '请选择知识分支';
    return;
  }
  try {
    draft.value = await generatePlan({
      branchId: branchId.value,
      goalRefs: goals.value.filter((goal) => goal.status === 'active').map((goal) => goal.id),
      dailyBudgetMinutes: Number(dailyBudget.value) || 60,
      totalDays: totalDays.value === '' ? null : Number(totalDays.value)
    });
    notice.value = `已生成计划草案（${draft.value.totalDays} 天），确认后生效`;
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '生成学习计划失败';
  }
}

async function onConfirmDraft() {
  if (!draft.value) {
    return;
  }
  errorMessage.value = '';
  try {
    plan.value = await confirmPlan(draft.value.id);
    draft.value = null;
    notice.value = '计划已确认并生效';
    completion.value = await getCompletion(plan.value.id);
    todo.value = await getTodo(todoDate.value);
    proposals.value = await listProposals();
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '确认计划失败';
  }
}

async function onAdjustDays() {
  if (!plan.value || adjustDays.value === '' || Number(adjustDays.value) < 1) {
    errorMessage.value = '请输入大于 0 的总天数';
    return;
  }
  errorMessage.value = '';
  try {
    plan.value = await adjustPlan(plan.value.id, Number(adjustDays.value), '用户手动调整总天数');
    completion.value = await getCompletion(plan.value.id);
    notice.value = '已手动调整总天数并生成新版本';
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '调整总天数失败';
  }
}

async function onUpdateStatus(task: TaskView, taskStatus: string, executionMarker?: string | null) {
  errorMessage.value = '';
  try {
    await updateTaskStatus(task.id, {
      taskStatus,
      executionMarker,
      reason: executionMarker ? `标记执行状态：${executionMarker}` : `更新任务状态为${taskStatus}`
    });
    if (plan.value) {
      completion.value = await getCompletion(plan.value.id);
    }
    todo.value = await getTodo(todoDate.value);
    await refreshPlanDays();
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '更新任务状态失败';
  }
}

async function refreshPlanDays() {
  if (plan.value) {
    plan.value = await getCurrentPlan();
  }
}

async function onDailyRecord(task: TaskView) {
  errorMessage.value = '';
  const content = (studyInputs.value[task.id] || '').trim();
  try {
    const result = await dailyRecord(task.id, {
      completed: Boolean(completeFlags.value[task.id]),
      studyContent: content
    });
    lastDailyResult.value = result;
    notice.value = result.awaitingDecision ? result.message || '检测到矛盾，等待裁决' : '今日学习记录已保存';
    if (result.awaitingDecision) {
      notice.value = result.message || '未勾选完成但内容表明已学完，请裁决';
    } else {
      await refreshPlanDays();
      if (plan.value) {
        completion.value = await getCompletion(plan.value.id);
      }
      todo.value = await getTodo(todoDate.value);
    }
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '保存学习记录失败';
  }
}

async function onResolveContradiction(task: TaskView, decision: 'mark_completed' | 'keep_uncompleted') {
  errorMessage.value = '';
  try {
    lastDailyResult.value = await dailyRecord(task.id, {
      completed: false,
      studyContent: (studyInputs.value[task.id] || '').trim(),
      contradictionDecision: decision
    });
    notice.value = decision === 'mark_completed' ? '已裁决为完成' : '已裁决为未完成';
    await refreshPlanDays();
    todo.value = await getTodo(todoDate.value);
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '裁决失败';
  }
}

async function onCreateProposal() {
  errorMessage.value = '';
  try {
    await createProposal({ reason: proposalReason.value || '基于今日记录重排', fromDate: todoDate.value });
    proposals.value = await listProposals();
    notice.value = '已生成重排提议，等待用户确认';
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '生成提议失败';
  }
}

async function onDecideProposal(proposal: ProposalView, decision: 'accept' | 'reject' | 'defer') {
  errorMessage.value = '';
  try {
    await decideProposal(proposal.id, { decision, reason: decision === 'accept' ? '同意重排' : '暂不调整' });
    proposals.value = await listProposals();
    if (plan.value) {
      plan.value = await getCurrentPlan();
      completion.value = await getCompletion(plan.value.id);
    }
    notice.value = '提议已处理';
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '处理提议失败';
  }
}

async function loadTodo() {
  try {
    todo.value = await getTodo(todoDate.value);
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '加载 TodoList 失败';
  }
}

onMounted(loadAll);
</script>

<template>
  <main class="planning-view">
    <h1>学习计划中心</h1>
    <p class="hint">TodoList 归属学习计划中心；计划结构确认后才生效，执行状态变化不创建计划版本。</p>
    <p v-if="errorMessage" class="error" role="alert">{{ errorMessage }}</p>
    <p v-if="notice" class="notice" role="status">{{ notice }}</p>

    <section class="card">
      <h2>学习目标</h2>
      <ul>
        <li v-for="goal in goals" :key="goal.id">
          {{ goal.goalName }}（优先级 {{ goal.userPriority }}，状态 {{ goal.status }}）
        </li>
      </ul>
      <div class="form-row">
        <input v-model="goalName" placeholder="目标名称" data-testid="goal-name" />
        <input v-model="goalType" placeholder="目标类型" />
        <input v-model.number="goalPriority" type="number" placeholder="优先级" />
        <button type="button" data-testid="create-goal" @click="onCreateGoal">创建目标</button>
      </div>
    </section>

    <section class="card">
      <h2>生成计划草案</h2>
      <div class="form-row">
        <select v-model="branchId" data-testid="plan-branch">
          <option value="">选择知识分支</option>
          <option v-for="branch in branches" :key="branch.id" :value="branch.id">{{ branch.branchName }}</option>
        </select>
        <label>
          每日可投入时长（分钟）
          <input v-model.number="dailyBudget" type="number" min="1" data-testid="daily-budget" />
        </label>
        <label>
          总天数（可选微调）
          <input v-model.number="totalDays" type="number" min="1" data-testid="total-days" />
        </label>
        <button type="button" data-testid="generate-plan" @click="onGenerate">生成计划草案</button>
      </div>
    </section>

    <section v-if="displayPlan" class="card" data-testid="plan-view">
      <h2>
        {{ draft ? '计划草案（待确认）' : '当前生效计划' }} · 版本 {{ displayPlan.versionNumber }}
        <span class="badge" :data-plan-status="displayPlan.status">{{ displayPlan.status }}</span>
      </h2>
      <p>
        分支：{{ displayPlan.branchName }} · 总天数：{{ displayPlan.totalDays }}（{{ displayPlan.startDate }} ~
        {{ displayPlan.endDate }}）
      </p>
      <div v-if="draft" class="form-row">
        <button type="button" data-testid="confirm-plan" @click="onConfirmDraft">确认并激活计划</button>
      </div>
      <div v-if="plan && !draft" class="form-row">
        <input v-model.number="adjustDays" type="number" min="1" placeholder="微调总天数" data-testid="adjust-days" />
        <button type="button" data-testid="adjust-plan" @click="onAdjustDays">手动调整总天数</button>
      </div>
      <div v-if="completion && plan" data-testid="plan-completion">
        原始计划完成率：{{ completion.rawCompletionRatePercent ?? '暂无数据' }}%（{{ completion.rawNumerator }}/{{
          completion.rawDenominator
        }}） · 有效任务完成率：{{ completion.effectiveRateDisplay }}
      </div>
      <table class="task-table">
        <thead>
          <tr>
            <th>日期</th>
            <th>顺序</th>
            <th>知识点</th>
            <th>时长</th>
            <th>主模式</th>
            <th>状态</th>
            <th>执行标记</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="task in tasksOfDisplayPlan" :key="task.id" :data-task-row="task.id">
            <td>{{ task.taskDate }}</td>
            <td>{{ task.taskOrder }}</td>
            <td>{{ task.pointTitle }}</td>
            <td>{{ task.allocatedMinutes }}</td>
            <td>{{ task.primaryMode }}</td>
            <td :data-task-status="task.id">{{ task.taskStatus }}</td>
            <td>{{ task.executionMarker || '—' }}</td>
            <td>
              <div class="action-buttons">
                <button type="button" :data-start-task="task.id" @click="onUpdateStatus(task, '进行中')">开始</button>
                <button type="button" :data-complete-task="task.id" @click="onUpdateStatus(task, '已完成')">完成</button>
                <button type="button" :data-delay-task="task.id" @click="onUpdateStatus(task, '已延期')">延期</button>
                <button type="button" :data-skip-task="task.id" @click="onUpdateStatus(task, '已跳过')">跳过</button>
                <button type="button" :data-cancel-task="task.id" @click="onUpdateStatus(task, '已取消')">取消</button>
                <button type="button" :data-restricted-task="task.id" @click="onUpdateStatus(task, '进行中', '受限执行')">
                  受限执行
                </button>
                <button type="button" :data-partial-task="task.id" @click="onUpdateStatus(task, '进行中', '阶段性完成')">
                  阶段性完成
                </button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </section>

    <section class="card">
      <h2>TodoList 与今日学习记录</h2>
      <div class="form-row">
        <input v-model="todoDate" type="date" data-testid="todo-date" />
        <button type="button" data-testid="load-todo" @click="loadTodo">查询 TodoList</button>
      </div>
      <p v-if="todo?.message">{{ todo.message }}</p>
      <div v-if="todo && todo.tasks.length > 0" data-testid="todo-tasks">
        <h3>当日任务</h3>
        <div v-for="task in todo.tasks" :key="task.id" class="todo-task">
          <strong>{{ task.pointTitle }}</strong>
          <span class="badge">{{ task.taskStatus }}</span>
          <label>
            <input v-model="completeFlags[task.id]" type="checkbox" :data-completed-checkbox="task.id" />
            勾选完成
          </label>
          <input v-model="studyInputs[task.id]" placeholder="今日学习内容" :data-study-content="task.id" />
          <button type="button" :data-daily-record="task.id" @click="onDailyRecord(task)">保存今日学习记录</button>
        </div>
      </div>
      <p v-else>当日暂无任务</p>
      <div v-if="lastDailyResult?.awaitingDecision && todo" class="contradiction" data-testid="contradiction-prompt">
        <p>{{ lastDailyResult.message }}</p>
        <button
          v-for="task in todo.tasks"
          :key="`decision-${task.id}`"
          type="button"
          :data-mark-completed="task.id"
          @click="onResolveContradiction(task, 'mark_completed')"
        >
          裁决：确认已完成（{{ task.pointTitle }}）
        </button>
        <button
          v-for="task in todo.tasks"
          :key="`keep-${task.id}`"
          type="button"
          :data-keep-uncompleted="task.id"
          @click="onResolveContradiction(task, 'keep_uncompleted')"
        >
          裁决：保持未完成（{{ task.pointTitle }}）
        </button>
      </div>
      <div v-if="todo && todo.overdueTasks.length > 0">
        <h3>逾期未完成任务</h3>
        <ul>
          <li v-for="task in todo.overdueTasks" :key="task.id">{{ task.taskDate }} · {{ task.pointTitle }}</li>
        </ul>
      </div>
    </section>

    <section class="card">
      <h2>计划调整提议</h2>
      <div class="form-row">
        <input v-model="proposalReason" placeholder="调整原因" />
        <button type="button" data-testid="create-proposal" @click="onCreateProposal">生成重排提议</button>
      </div>
      <ul>
        <li v-for="proposal in proposals" :key="proposal.id" :data-proposal-id="proposal.id">
          <span>提议 {{ proposal.id.slice(0, 8) }} · 状态 {{ proposal.status }}</span>
          <template v-if="proposal.status === 'pending'">
            <button type="button" :data-accept-proposal="proposal.id" @click="onDecideProposal(proposal, 'accept')">
              确认
            </button>
            <button type="button" :data-reject-proposal="proposal.id" @click="onDecideProposal(proposal, 'reject')">
              拒绝
            </button>
            <button type="button" :data-defer-proposal="proposal.id" @click="onDecideProposal(proposal, 'defer')">
              暂缓
            </button>
          </template>
        </li>
      </ul>
    </section>
  </main>
</template>

<style scoped>
.planning-view {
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
  align-items: center;
}
.task-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 0.85rem;
  margin-top: 0.75rem;
  background: #fff;
}
.task-table th,
.task-table td {
  border-bottom: 1px solid #e2e8f0;
  padding: 0.4rem;
  text-align: left;
}
.action-buttons {
  display: flex;
  flex-wrap: wrap;
  gap: 0.25rem;
}
.todo-task {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
  align-items: center;
  margin-bottom: 0.5rem;
}
.contradiction {
  background: #fff7ed;
  border: 1px solid #fdba74;
  padding: 0.75rem;
  border-radius: 6px;
}
.badge {
  display: inline-block;
  padding: 0.05rem 0.4rem;
  border-radius: 999px;
  background: #e2e8f0;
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
ul {
  list-style: none;
  padding: 0;
}
</style>
