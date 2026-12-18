import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import MaterialView from './views/MaterialView.vue';
import type { TaskDetail } from './api';

const apiMocks = vi.hoisted(() => ({
  listFiles: vi.fn(),
  uploadFiles: vi.fn(),
  getTask: vi.fn(),
  decideDuplicateDecision: vi.fn(),
  uploadReupload: vi.fn(),
  selectReuploadTarget: vi.fn()
}));

vi.mock('./api', () => ({
  listFiles: apiMocks.listFiles,
  uploadFiles: apiMocks.uploadFiles,
  getTask: apiMocks.getTask,
  decideDuplicateDecision: apiMocks.decideDuplicateDecision,
  uploadReupload: apiMocks.uploadReupload,
  selectReuploadTarget: apiMocks.selectReuploadTarget
}));

const duplicateTask: TaskDetail = {
  taskId: 'task-dup-1',
  fileId: 'file-1',
  originalName: 'dup.md',
  mimeType: 'text/markdown',
  taskStatus: '部分完成',
  processingStage: 'duplicate_decision_pending',
  failureCategory: null,
  failureReason: null,
  createdAt: '2026-12-18T00:00:00Z',
  startedAt: '2026-12-18T00:00:00Z',
  completedAt: null,
  aiTask: null,
  duplicateDecisionDetail: {
    entryTitle: '重复条目',
    candidates: [
      {
        entryRef: 'entry-1',
        entryTitle: '已有条目',
        matchedPointTitle: '知识点1',
        similarity: 1.0,
        matchReason: 'exact_title'
      }
    ]
  }
};

describe('资料中心 AC-04 三选项裁决与 AC-25 重新上传交互', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    apiMocks.listFiles.mockResolvedValue([]);
    apiMocks.uploadFiles.mockResolvedValue({
      duplicate: false,
      files: [{ fileId: 'file-1', originalName: 'dup.md', mimeType: 'text/markdown', sizeBytes: 10, checksumSha256: 'x' }],
      tasks: [{ taskId: 'task-dup-1', fileId: 'file-1', status: '待执行', processingStage: 'queued' }]
    });
    apiMocks.getTask.mockResolvedValue(duplicateTask);
    apiMocks.decideDuplicateDecision.mockResolvedValue({
      taskId: 'task-dup-1',
      decision: 'merge',
      targetEntryRef: 'entry-1',
      entryRef: 'entry-1',
      taskStatus: '已完成',
      processingStage: 'completed',
      idempotentReplay: false,
      message: '已合并到已有条目并保留版本历史'
    });
    apiMocks.uploadReupload.mockResolvedValue({
      reuploadId: 'reup-1',
      analysisTaskRef: 'reup-1',
      matchStatus: 'ambiguous',
      matchedEntryRef: null,
      candidateEntries: [
        { entryRef: 'entry-1', entryTitle: '已有条目', matchedPointTitle: null, similarity: 0.95, matchReason: 'similarity_threshold_0.92' }
      ],
      requiresTargetSelection: true,
      sourceFileRef: 'source-file-1'
    });
    apiMocks.selectReuploadTarget.mockResolvedValue({
      reuploadId: 'reup-1',
      analysisTaskRef: 'reup-1',
      matchStatus: 'matched',
      matchedEntryRef: 'entry-1',
      candidateEntries: [],
      requiresTargetSelection: false,
      sourceFileRef: 'source-file-1'
    });
  });

  function setFile(input: HTMLElement, file: File) {
    const fileList = Object.assign([file], { item: (index: number) => (index === 0 ? file : null) });
    Object.defineProperty(input, 'files', { value: fileList, configurable: true });
    input.dispatchEvent(new Event('change'));
  }

  it('重复内容必须三选项裁决，选择前不产生变更；合并提交目标条目并展示结果', async () => {
    const wrapper = mount(MaterialView);
    await flushPromises();
    setFile(wrapper.get('[data-testid="material-files"]').element as HTMLElement,
      new File(['# 重复条目'], 'dup.md', { type: 'text/markdown' }));
    await wrapper.get('[data-testid="material-upload"]').trigger('click');
    await flushPromises();
    await wrapper.get('[data-testid="refresh-tasks"]').trigger('click');
    await flushPromises();
    const decisionBlock = wrapper.get('[data-duplicate-task="task-dup-1"]');
    const text = decisionBlock.text();
    expect(text).toContain('合并到已有条目');
    expect(text).toContain('仍作为新条目');
    expect(text).toContain('取消');
    expect(text).toContain('entry-1');
    expect(text).toContain('选择前不会修改任何知识数据');

    // 未选择目标时点击合并前端报错且不调用接口
    await wrapper.get('[data-duplicate-merge="task-dup-1"]').trigger('click');
    expect(apiMocks.decideDuplicateDecision).not.toHaveBeenCalled();
    expect(wrapper.text()).toContain('必须选择目标条目');

    await wrapper.get('[data-duplicate-target="task-dup-1"]').setValue('entry-1');
    await wrapper.get('[data-duplicate-merge="task-dup-1"]').trigger('click');
    await flushPromises();
    expect(apiMocks.decideDuplicateDecision).toHaveBeenCalledWith('task-dup-1', 'merge', 'entry-1', expect.any(String));
    expect(wrapper.get('[data-testid="duplicate-decision-result"]').text()).toContain('已完成');
  });

  it('重新上传匹配不确定时必须先选择目标条目，提交后进入分析队列', async () => {
    const wrapper = mount(MaterialView);
    await flushPromises();
    setFile(wrapper.get('[data-testid="reupload-file"]').element as HTMLElement,
      new File(['# 修改内容'], 'updated.md', { type: 'text/markdown' }));
    await wrapper.get('[data-testid="submit-reupload"]').trigger('click');
    await flushPromises();
    const resultText = wrapper.get('[data-testid="reupload-result"]').text();
    expect(resultText).toContain('ambiguous');
    expect(resultText).toContain('是否需选择目标：是');
    expect(resultText).toContain('entry-1');
    await wrapper.get('[data-testid="reupload-target-input"]').setValue('entry-1');
    await wrapper.get('[data-testid="confirm-reupload-target"]').trigger('click');
    await flushPromises();
    expect(apiMocks.selectReuploadTarget).toHaveBeenCalledWith('reup-1', 'entry-1', expect.any(String));
    expect(wrapper.text()).toContain('已绑定目标条目并加入分析队列');
  });
});
