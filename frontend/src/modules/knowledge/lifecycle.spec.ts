import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import KnowledgeView from './views/KnowledgeView.vue';

const apiMocks = vi.hoisted(() => ({
  listBranches: vi.fn(),
  listEntries: vi.fn(),
  listDependencies: vi.fn(),
  listBranchProposals: vi.fn(),
  listDependencyReviews: vi.fn(),
  archivePoint: vi.fn(),
  deprecatePoint: vi.fn(),
  restorePoint: vi.fn(),
  decideDependencyReview: vi.fn(),
  assignEntry: vi.fn(),
  createBranch: vi.fn(),
  createDependency: vi.fn(),
  decideBranchProposal: vi.fn(),
  decideDependency: vi.fn(),
  runClustering: vi.fn()
}));

vi.mock('./api', () => apiMocks);

describe('知识库生命周期操作与依赖待复核展示（AC-172～177）', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    apiMocks.listBranches.mockResolvedValue([{ id: 'branch-1', branchName: '数学', depth: 1, status: 'active' }]);
    apiMocks.listEntries.mockResolvedValue([
      {
        id: 'entry-1',
        title: '条目1',
        bufferStatus: 'assigned',
        branchRef: 'branch-1',
        branchName: '数学',
        branchAssignmentSource: 'user_manual',
        points: [
          {
            id: 'point-1',
            title: '知识点1',
            contentText: '内容',
            lifecycleStatus: '有效',
            knowledgeType: '概念理解型',
            sourceVerificationStatus: '待核实'
          }
        ]
      }
    ]);
    apiMocks.listDependencies.mockResolvedValue([]);
    apiMocks.listBranchProposals.mockResolvedValue([]);
    apiMocks.listDependencyReviews.mockResolvedValue([
      {
        id: 'review-1',
        pointRef: 'point-2',
        dependencyRef: 'dep-1',
        triggerReason: '前置知识点状态变更为已归档，下游有效依赖需复核',
        impactSnapshot: {},
        status: 'pending',
        resolution: null,
        createdAt: '2026-12-18T00:00:00Z',
        resolvedAt: null,
        pointDependencyReviewStatus: 'pending'
      }
    ]);
    apiMocks.archivePoint.mockResolvedValue({ pointRef: 'point-1', lifecycleStatus: '已归档', triggeredReviews: [], auditEventRef: 'a1' });
    apiMocks.deprecatePoint.mockResolvedValue({ pointRef: 'point-1', lifecycleStatus: '已废弃', triggeredReviews: [], auditEventRef: 'a2' });
    apiMocks.restorePoint.mockResolvedValue({ pointRef: 'point-1', lifecycleStatus: '有效', triggeredReviews: [], auditEventRef: 'a3' });
    apiMocks.decideDependencyReview.mockResolvedValue({ id: 'review-1', status: 'resolved' });
  });

  it('提供归档/废弃/审核恢复操作，恢复必须填写审核说明', async () => {
    const wrapper = mount(KnowledgeView, {
      global: { stubs: { RouterLink: { template: '<a><slot /></a>' } } }
    });
    await flushPromises();
    await wrapper.get('[data-lifecycle-reason="point-1"]').setValue('暂时归档');
    await wrapper.get('[data-archive-point="point-1"]').trigger('click');
    await flushPromises();
    expect(apiMocks.archivePoint).toHaveBeenCalledWith('point-1', '暂时归档', true);

    await wrapper.get('[data-lifecycle-reason="point-1"]').setValue('内容过时');
    await wrapper.get('[data-deprecate-point="point-1"]').trigger('click');
    await flushPromises();
    expect(apiMocks.deprecatePoint).toHaveBeenCalledWith('point-1', '内容过时', true);

    // 未填写审核说明时恢复不提交
    await wrapper.get('[data-lifecycle-reason="point-1"]').setValue('');
    await wrapper.get('[data-restore-point="point-1"]').trigger('click');
    expect(apiMocks.restorePoint).not.toHaveBeenCalled();
    expect(wrapper.text()).toContain('审核恢复必须填写审核说明');

    await wrapper.get('[data-lifecycle-reason="point-1"]').setValue('重新审核内容仍有效');
    await wrapper.get('[data-restore-point="point-1"]').trigger('click');
    await flushPromises();
    expect(apiMocks.restorePoint).toHaveBeenCalledWith('point-1', '用户审核恢复', '重新审核内容仍有效', true);
  });

  it('展示依赖待复核事项并允许处理', async () => {
    const wrapper = mount(KnowledgeView, {
      global: { stubs: { RouterLink: { template: '<a><slot /></a>' } } }
    });
    await flushPromises();
    const review = wrapper.get('[data-review-id="review-1"]');
    expect(review.text()).toContain('point-2');
    expect(review.text()).toContain('下游有效依赖需复核');
    await wrapper.get('[data-review-resolution="review-1"]').setValue('已核对受影响依赖');
    await wrapper.get('[data-review-resolve="review-1"]').trigger('click');
    await flushPromises();
    expect(apiMocks.decideDependencyReview).toHaveBeenCalledWith(
      'review-1',
      'resolve',
      '已核对受影响依赖',
      '已核对受影响依赖'
    );
  });
});
