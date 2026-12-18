<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { RouterLink } from 'vue-router';
import DependencyTable from '../components/DependencyTable.vue';
import CandidateConfirmPanel from '../components/CandidateConfirmPanel.vue';
import {
  archivePoint,
  assignEntry,
  confirmPointEffective,
  createBranch,
  createDependency,
  decideBranchProposal,
  decideDependency,
  decideDependencyReview,
  deprecatePoint,
  listBranchProposals,
  listBranches,
  listDependencies,
  listDependencyReviews,
  listEntries,
  restorePoint,
  runClustering
} from '../api';
import type { BranchProposalView, BranchView, DependencyReviewView, DependencyView, EntryView } from '../api';

const branches = ref<BranchView[]>([]);
const entries = ref<EntryView[]>([]);
const dependencies = ref<DependencyView[]>([]);
const proposals = ref<BranchProposalView[]>([]);
const dependencyReviews = ref<DependencyReviewView[]>([]);
const lifecycleReasons = ref<Record<string, string>>({});
const reviewResolutions = ref<Record<string, string>>({});
const bufferFilter = ref('');
const errorMessage = ref('');
const notice = ref('');

const newBranchName = ref('');
const newBranchParent = ref('');
const assignTargets = ref<Record<string, string>>({});
const newDependency = ref({
  prerequisitePointId: '',
  dependentPointId: '',
  kind: 'hard',
  rationale: '',
  reason: '用户手工建立依赖'
});

const allPoints = computed(() =>
  entries.value.flatMap((entry) =>
    entry.points.map((point) => ({ id: point.id, title: point.title, entryTitle: entry.title }))
  )
);
const pendingDependencies = computed(() => dependencies.value.filter((item) => item.status === 'pending'));

async function refresh() {
  errorMessage.value = '';
  try {
    const [branchList, entryList, dependencyList, proposalList, reviewList] = await Promise.all([
      listBranches(),
      listEntries(bufferFilter.value ? { bufferStatus: bufferFilter.value } : undefined),
      listDependencies(),
      listBranchProposals(),
      listDependencyReviews({ status: 'pending' })
    ]);
    branches.value = branchList;
    entries.value = entryList;
    dependencies.value = dependencyList;
    proposals.value = proposalList;
    dependencyReviews.value = reviewList;
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '加载知识库失败';
  }
}

async function onCreateBranch() {
  errorMessage.value = '';
  notice.value = '';
  if (!newBranchName.value.trim()) {
    errorMessage.value = '分支名称不能为空';
    return;
  }
  try {
    await createBranch({
      branchName: newBranchName.value.trim(),
      parentBranchId: newBranchParent.value || undefined
    });
    newBranchName.value = '';
    notice.value = '分支已创建';
    await refresh();
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '创建分支失败';
  }
}

async function onAssign(entry: EntryView) {
  const target = assignTargets.value[entry.id];
  if (!target) {
    errorMessage.value = '请选择目标分支';
    return;
  }
  errorMessage.value = '';
  try {
    await assignEntry(entry.id, target, '手动归类');
    await refresh();
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '归类失败';
  }
}

async function onDecideDependency(payload: { id: string; decision: 'confirm' | 'reject'; reason: string }) {
  errorMessage.value = '';
  try {
    await decideDependency(payload.id, payload.decision, payload.reason);
    notice.value = payload.decision === 'confirm' ? '依赖已确认生效' : '依赖已拒绝';
    await refresh();
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '依赖裁决失败';
  }
}

async function onCreateDependency() {
  errorMessage.value = '';
  notice.value = '';
  if (!newDependency.value.prerequisitePointId || !newDependency.value.dependentPointId) {
    errorMessage.value = '请选择前置与后置知识点';
    return;
  }
  if (!newDependency.value.rationale.trim() || !newDependency.value.reason.trim()) {
    errorMessage.value = '请填写依赖依据与操作原因';
    return;
  }
  try {
    await createDependency({
      prerequisitePointId: newDependency.value.prerequisitePointId,
      dependentPointId: newDependency.value.dependentPointId,
      kind: newDependency.value.kind,
      rationale: newDependency.value.rationale.trim(),
      reason: newDependency.value.reason.trim()
    });
    newDependency.value.rationale = '';
    notice.value = '依赖已提交';
    await refresh();
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '创建依赖失败';
  }
}

async function onRunClustering() {
  errorMessage.value = '';
  try {
    const result = await runClustering();
    notice.value = `聚类完成：${String((result as { resultStatus?: string }).resultStatus ?? 'completed')}`;
    await refresh();
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '聚类失败';
  }
}

async function onLifecycleAction(pointId: string, action: 'confirm' | 'archive' | 'deprecate' | 'restore') {
  errorMessage.value = '';
  notice.value = '';
  const note = (lifecycleReasons.value[pointId] || '').trim();
  try {
    if (action === 'confirm') {
      await confirmPointEffective(pointId, note || '用户确认知识点生效', true);
      notice.value = '知识点已确认生效';
    } else if (action === 'restore') {
      if (!note) {
        errorMessage.value = '审核恢复必须填写审核说明';
        return;
      }
      await restorePoint(pointId, '用户审核恢复', note, true);
      notice.value = '知识点已审核恢复为有效';
    } else {
      const reason = note || (action === 'archive' ? '用户归档知识点' : '用户废弃知识点');
      if (action === 'archive') {
        await archivePoint(pointId, reason, true);
        notice.value = '知识点已归档；下游依赖已触发待复核';
      } else {
        await deprecatePoint(pointId, reason, true);
        notice.value = '知识点已废弃；下游依赖已触发待复核';
      }
    }
    await refresh();
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '生命周期操作失败';
  }
}

async function onDecideReview(review: DependencyReviewView, decision: 'resolve' | 'dismiss') {
  errorMessage.value = '';
  const resolution = (reviewResolutions.value[review.id] || '人工复核完成').trim();
  try {
    await decideDependencyReview(review.id, decision, resolution, resolution);
    notice.value = decision === 'resolve' ? '依赖复核已处理' : '依赖复核已忽略';
    await refresh();
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '依赖复核处理失败';
  }
}

async function onDecideProposal(proposal: BranchProposalView, decision: 'accept' | 'reject' | 'revoke') {
  errorMessage.value = '';
  try {
    await decideBranchProposal(proposal.id, decision, decision === 'accept' ? '确认分支提议' : '拒绝或撤销分支提议');
    await refresh();
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '提议裁决失败';
  }
}

onMounted(refresh);
</script>

<template>
  <main class="knowledge-view">
    <header class="page-header">
      <h1>知识库管理</h1>
      <RouterLink to="/knowledge/graph">查看知识图谱</RouterLink>
    </header>
    <p v-if="errorMessage" class="error" role="alert">{{ errorMessage }}</p>
    <p v-if="notice" class="notice" role="status">{{ notice }}</p>

    <section class="card">
      <h2>知识分支</h2>
      <ul>
        <li v-for="branch in branches" :key="branch.id">
          {{ branch.branchName }}（层级 {{ branch.depth }}，状态 {{ branch.status }}）
        </li>
      </ul>
      <div class="form-row">
        <input v-model="newBranchName" placeholder="新分支名称" data-testid="new-branch-name" />
        <select v-model="newBranchParent">
          <option value="">作为顶级分支</option>
          <option v-for="branch in branches" :key="branch.id" :value="branch.id">{{ branch.branchName }}</option>
        </select>
        <button type="button" data-testid="create-branch" @click="onCreateBranch">创建分支</button>
      </div>
    </section>

    <section class="card">
      <h2>条目与缓冲区</h2>
      <div class="form-row">
        <select v-model="bufferFilter" @change="refresh">
          <option value="">全部条目</option>
          <option value="in_buffer">缓冲区</option>
          <option value="assigned">已归类</option>
        </select>
        <button type="button" @click="refresh">刷新</button>
      </div>
      <ul>
        <li v-for="entry in entries" :key="entry.id" :data-entry-id="entry.id">
          <div>
            <strong>{{ entry.title }}</strong>
            <span class="badge">{{ entry.bufferStatus }}</span>
            <span v-if="entry.branchName">分支：{{ entry.branchName }}</span>
            <span>知识点：{{ entry.points.map((point) => point.title).join('、') }}</span>
          </div>
          <div class="point-lifecycle-list">
            <div
              v-for="point in entry.points"
              :key="point.id"
              class="point-lifecycle"
              :data-lifecycle-point="point.id"
            >
              <span>{{ point.title }}（{{ point.lifecycleStatus }}）</span>
              <input
                v-model="lifecycleReasons[point.id]"
                placeholder="状态变更原因 / 恢复审核说明"
                :data-lifecycle-reason="point.id"
              />
              <button type="button" :data-confirm-point="point.id" @click="onLifecycleAction(point.id, 'confirm')">
                确认生效
              </button>
              <button type="button" :data-archive-point="point.id" @click="onLifecycleAction(point.id, 'archive')">
                归档
              </button>
              <button type="button" :data-deprecate-point="point.id" @click="onLifecycleAction(point.id, 'deprecate')">
                废弃
              </button>
              <button type="button" :data-restore-point="point.id" @click="onLifecycleAction(point.id, 'restore')">
                审核恢复
              </button>
            </div>
          </div>
          <div v-if="entry.bufferStatus === 'in_buffer'" class="form-row">
            <select v-model="assignTargets[entry.id]">
              <option value="">选择目标分支</option>
              <option v-for="branch in branches" :key="branch.id" :value="branch.id">{{ branch.branchName }}</option>
            </select>
            <button type="button" :data-assign="entry.id" @click="onAssign(entry)">手动归类</button>
          </div>
        </li>
      </ul>
      <p v-if="entries.length === 0">暂无条目</p>
    </section>

    <section class="card">
      <h2>依赖关系</h2>
      <DependencyTable :dependencies="dependencies" />
      <CandidateConfirmPanel :candidates="pendingDependencies" @decide="onDecideDependency" />
      <div class="dependency-create">
        <h3>新建依赖</h3>
        <div class="form-row">
          <select v-model="newDependency.prerequisitePointId" data-testid="dependency-prereq">
            <option value="">前置知识点</option>
            <option v-for="point in allPoints" :key="point.id" :value="point.id">
              {{ point.entryTitle }} / {{ point.title }}
            </option>
          </select>
          <select v-model="newDependency.dependentPointId" data-testid="dependency-dependent">
            <option value="">后置知识点</option>
            <option v-for="point in allPoints" :key="point.id" :value="point.id">
              {{ point.entryTitle }} / {{ point.title }}
            </option>
          </select>
          <select v-model="newDependency.kind">
            <option value="hard">硬依赖</option>
            <option value="non_hard">非硬依赖</option>
          </select>
          <input v-model="newDependency.rationale" placeholder="依赖依据（必填）" data-testid="dependency-rationale" />
          <input v-model="newDependency.reason" placeholder="操作原因（必填）" />
          <button type="button" data-testid="create-dependency" @click="onCreateDependency">创建依赖</button>
        </div>
      </div>
    </section>

    <section class="card" data-testid="dependency-reviews-section">
      <h2>依赖待复核</h2>
      <p v-if="dependencyReviews.length === 0" class="hint">暂无待复核依赖事项</p>
      <ul>
        <li v-for="review in dependencyReviews" :key="review.id" :data-review-id="review.id">
          <div>
            <strong>知识点 {{ review.pointRef }}</strong>
            <span class="badge">{{ review.status }}</span>
            <span>{{ review.triggerReason }}</span>
          </div>
          <div class="form-row">
            <input
              v-model="reviewResolutions[review.id]"
              placeholder="复核结论 / 处理原因"
              :data-review-resolution="review.id"
            />
            <button type="button" :data-review-resolve="review.id" @click="onDecideReview(review, 'resolve')">
              标记已处理
            </button>
            <button type="button" :data-review-dismiss="review.id" @click="onDecideReview(review, 'dismiss')">
              忽略
            </button>
          </div>
        </li>
      </ul>
    </section>

    <section class="card">
      <h2>聚类与分支提议</h2>
      <button type="button" @click="onRunClustering">运行聚类判定</button>
      <ul>
        <li v-for="proposal in proposals" :key="proposal.id">
          <strong>{{ proposal.proposedName }}</strong>
          <span class="badge">{{ proposal.status }}</span>
          <span>{{ proposal.rationale }}</span>
          <template v-if="proposal.status === 'pending'">
            <button type="button" @click="onDecideProposal(proposal, 'accept')">接受</button>
            <button type="button" @click="onDecideProposal(proposal, 'reject')">拒绝</button>
          </template>
          <button
            v-if="proposal.status === 'accepted'"
            type="button"
            @click="onDecideProposal(proposal, 'revoke')"
          >
            撤销创建
          </button>
        </li>
      </ul>
    </section>
  </main>
</template>

<style scoped>
.knowledge-view {
  padding: 1.5rem;
  display: flex;
  flex-direction: column;
  gap: 1rem;
}
.page-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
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
  gap: 0.45rem;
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
</style>
