import { describe, expect, it } from 'vitest';
import { mount } from '@vue/test-utils';
import DependencyTable from './components/DependencyTable.vue';
import DependencyGraphView from './components/DependencyGraphView.vue';
import CandidateConfirmPanel from './components/CandidateConfirmPanel.vue';
import type { DependencyView, GraphView } from './api';

const l1PendingHigh: DependencyView = {
  id: 'dep-1',
  prerequisitePointRef: 'point-a',
  dependentPointRef: 'point-b',
  kind: 'hard',
  status: 'pending',
  sourceLayer: 'L1',
  confidence: 0.68,
  rationale: '同一条目内知识点前后顺序推断',
  evidence: { type: 'same_entry_sequence', sentenceIndex: 2 },
  pendingReason: null,
  matchedRevokedHistoryRef: null,
  branchRef: 'branch-1',
  confirmedAt: null,
  createdAt: '2026-12-20T01:00:00Z',
  updatedAt: '2026-12-20T01:00:00Z'
};

const pendingNullConfidence: DependencyView = {
  ...l1PendingHigh,
  id: 'dep-2',
  sourceLayer: 'L0',
  confidence: null,
  rationale: '规则候选，无置信度',
  evidence: null
};

const l3Active: DependencyView = {
  ...l1PendingHigh,
  id: 'dep-3',
  sourceLayer: 'L3',
  status: 'active',
  confidence: null,
  rationale: '用户手工建立依赖',
  evidence: null,
  confirmedAt: '2026-12-20T02:00:00Z'
};

const graph: GraphView = {
  nodes: [
    { type: 'point', id: 'point-a', title: '矩阵乘法', branchRef: 'branch-1' },
    { type: 'point', id: 'point-b', title: '向量空间', branchRef: 'branch-1' }
  ],
  edges: [
    {
      id: 'dep-1',
      prerequisitePointRef: 'point-a',
      dependentPointRef: 'point-b',
      kind: 'hard',
      status: 'pending',
      sourceLayer: 'L1',
      confidence: 0.68,
      rationale: '同一条目内知识点前后顺序推断',
      evidence: { type: 'same_entry_sequence' },
      createdAt: '2026-12-20T01:00:00Z',
      confirmedAt: null
    },
    {
      id: 'dep-2',
      prerequisitePointRef: 'point-a',
      dependentPointRef: 'point-b',
      kind: 'non_hard',
      status: 'pending',
      sourceLayer: 'L2',
      confidence: null,
      rationale: '无置信度的候选',
      evidence: null,
      createdAt: '2026-12-20T01:00:00Z',
      confirmedAt: null
    }
  ],
  truncated: false,
  truncationHint: null
};

describe('T114/T115 AC-24 依赖边置信度与依据展示', () => {
  it('依赖列表展示 confidence/rationale/evidence/sourceLayer/status，且不伪造 0 或暗示已确认', () => {
    const wrapper = mount(DependencyTable, { props: { dependencies: [l1PendingHigh, pendingNullConfidence, l3Active] } });
    const rows = wrapper.findAll('tbody tr');
    expect(rows).toHaveLength(3);
    // 顺序保持输入顺序，不按置信度排序
    expect(rows[0]!.attributes('data-dependency-id')).toBe('dep-1');
    expect(rows[1]!.attributes('data-dependency-id')).toBe('dep-2');
    expect(rows[2]!.attributes('data-dependency-id')).toBe('dep-3');
    // L1 pending 高置信度仍为待确认
    expect(rows[0]!.text()).toContain('0.68');
    expect(rows[0]!.text()).toContain('待确认');
    expect(rows[0]!.text()).toContain('L1');
    expect(rows[0]!.text()).toContain('同一条目内知识点前后顺序推断');
    expect(rows[0]!.text()).toContain('same_entry_sequence');
    // confidence NULL 显示未提供而非 0
    expect(rows[1]!.text()).toContain('未提供');
    expect(rows[1]!.text()).not.toContain('0.00');
    expect(rows[1]!.text()).toContain('无依据快照');
    // 非 L1 边与已生效状态
    expect(rows[2]!.text()).toContain('L3');
    expect(rows[2]!.text()).toContain('已生效');
    expect(rows[2]!.text()).toContain('用户手工建立依赖');
  });

  it('依赖图谱展示边的置信度、依据、证据、来源层级与状态', () => {
    const wrapper = mount(DependencyGraphView, { props: { graph } });
    const edges = wrapper.findAll('[data-edge-id]');
    expect(edges).toHaveLength(2);
    expect(edges[0]!.text()).toContain('矩阵乘法');
    expect(edges[0]!.text()).toContain('向量空间');
    expect(edges[0]!.text()).toContain('0.68');
    expect(edges[0]!.text()).toContain('待确认');
    expect(edges[0]!.text()).toContain('来源层级：L1');
    expect(edges[0]!.text()).toContain('同一条目内知识点前后顺序推断');
    expect(edges[0]!.text()).toContain('same_entry_sequence');
    expect(edges[1]!.text()).toContain('未提供');
    expect(edges[1]!.text()).not.toContain('0.00');
    expect(edges[1]!.text()).toContain('无依据快照');
  });

  it('候选确认界面展示置信度与依据，高置信度不自动确认，裁决需用户操作并携带原因', async () => {
    const wrapper = mount(CandidateConfirmPanel, {
      props: { candidates: [l1PendingHigh, pendingNullConfidence, l3Active] }
    });
    // 只展示待确认候选；已生效边不混入
    const candidates = wrapper.findAll('[data-candidate-id]');
    expect(candidates).toHaveLength(2);
    expect(wrapper.text()).toContain('高/低置信度均不改变待确认状态');
    expect(candidates[0]!.text()).toContain('0.68');
    expect(candidates[0]!.text()).toContain('待确认');
    expect(candidates[0]!.text()).toContain('L1');
    expect(candidates[0]!.text()).toContain('同一条目内知识点前后顺序推断');
    expect(candidates[0]!.text()).toContain('same_entry_sequence');
    expect(candidates[1]!.text()).toContain('未提供');
    expect(candidates[1]!.text()).not.toContain('0.00');
    // 挂载后不得自动确认（高置信度也不得替代确认）
    expect(wrapper.emitted('decide')).toBeFalsy();
    await wrapper.get('[data-confirm="dep-1"]').trigger('click');
    const emitted = wrapper.emitted('decide');
    expect(emitted).toBeTruthy();
    expect(emitted![0]![0]).toMatchObject({ id: 'dep-1', decision: 'confirm' });
    expect((emitted![0]![0] as { reason: string }).reason.length).toBeGreaterThan(0);
    await wrapper.get(`[data-reason-input="dep-2"]`).setValue('依据不足，拒绝候选');
    await wrapper.get('[data-reject="dep-2"]').trigger('click');
    expect(wrapper.emitted('decide')![1]![0]).toEqual({
      id: 'dep-2',
      decision: 'reject',
      reason: '依据不足，拒绝候选'
    });
  });
});
