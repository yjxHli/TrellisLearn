import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import PendingVerificationList from './components/PendingVerificationList.vue';
import VerificationForm from './components/VerificationForm.vue';
import VerificationPanel from './components/VerificationPanel.vue';
import type { PendingInvocationItem, VerificationResult } from './api';

const apiMocks = vi.hoisted(() => ({
  listPendingVerifications: vi.fn(),
  verifyInvocation: vi.fn()
}));

vi.mock('./api', async (importOriginal) => {
  const original = await importOriginal<typeof import('./api')>();
  return {
    ...original,
    listPendingVerifications: apiMocks.listPendingVerifications,
    verifyInvocation: apiMocks.verifyInvocation
  };
});

const pendingItem: PendingInvocationItem = {
  callId: 'call-001',
  requestId: 'req-001',
  providerRequestId: 'prov-001',
  status: 'running',
  usageTruthStatus: 'pending_verification',
  failureCategory: 'timeout',
  aiTaskRef: 'task-001',
  aiTaskStatus: 'running',
  purposeCode: 'knowledge_extraction',
  modelConfigRef: 'model-001',
  modelDisplayName: '本地模型',
  businessObjectType: 'analysis_task',
  reservedTokensTotal: 400,
  ledgerEvents: [
    {
      eventType: 'reserve',
      reservedTokens: 200,
      actualTokens: null,
      deltaTokens: 200,
      occurredAt: '2026-12-20T01:00:00Z'
    }
  ]
};

const verificationResult: VerificationResult = {
  requestId: 'req-001',
  status: 'succeeded',
  usageTruthStatus: 'actual',
  ledgerEvents: [
    {
      eventType: 'settle',
      tokens: 150,
      deltaTokens: -50,
      occurredAt: '2026-12-20T02:00:00Z',
      idempotencyKey: 'mv:req-001:A:1'
    }
  ],
  auditEventRef: 'audit-001',
  usageRecordRef: '1',
  idempotentReplay: false
};

describe('T106/T108 Q-04 待核查列表与人工核查表单', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    apiMocks.listPendingVerifications.mockResolvedValue({ items: [pendingItem], nextCursor: null });
    apiMocks.verifyInvocation.mockResolvedValue(verificationResult);
  });

  it('无权限时不显示入口且不泄露调用详情', () => {
    const wrapper = mount(PendingVerificationList, {
      props: { items: [pendingItem], isOwner: false }
    });
    expect(wrapper.text()).not.toContain('req-001');
    expect(wrapper.text()).not.toContain('call-001');
    expect(wrapper.text()).not.toContain('timeout');
    expect(wrapper.find('[data-testid="pending-verification-list"]').exists()).toBe(false);
  });

  it('Owner 可见待核查列表字段与账本摘要，且不提供跳过核查或直接置成功入口', () => {
    const wrapper = mount(PendingVerificationList, {
      props: { items: [pendingItem], isOwner: true }
    });
    const text = wrapper.text();
    expect(text).toContain('call-001');
    expect(text).toContain('req-001');
    expect(text).toContain('running');
    expect(text).toContain('pending_verification');
    expect(text).toContain('timeout');
    expect(text).toContain('400 tokens');
    expect(text).toContain('reserve:200');
    expect(text).not.toContain('跳过核查');
    expect(text).not.toContain('直接置成功');
    expect(text).not.toContain('apiKey');
    expect(text).not.toContain('sk-test');
  });

  it('四结论表单校验：A 缺 actualTokens 报错；非 A 携带 actualTokens 报错；缺证据或原因报错', async () => {
    const wrapper = mount(VerificationForm, { props: { requestId: 'req-001' } });
    // A 缺 actualTokens
    await wrapper.get('[data-testid="evidence-ref"]').setValue('provider-bill');
    await wrapper.get('[data-testid="verification-reason"]').setValue('确认成功');
    await wrapper.get('form').trigger('submit');
    expect(wrapper.get('[data-testid="form-errors"]').text()).toContain('actualTokens');
    expect(wrapper.emitted('submit')).toBeFalsy();

    // 结论 B 携带 actualTokens
    await wrapper.get('[data-testid="outcome-select"]').setValue('B');
    await wrapper.get('[data-testid="actual-tokens"]').setValue('120');
    await wrapper.get('form').trigger('submit');
    expect(wrapper.get('[data-testid="form-errors"]').text()).toContain('仅结论 A');
    expect(wrapper.emitted('submit')).toBeFalsy();

    // 缺 evidenceRef 与 reason
    await wrapper.get('[data-testid="evidence-ref"]').setValue('');
    await wrapper.get('[data-testid="verification-reason"]').setValue('');
    await wrapper.get('[data-testid="actual-tokens"]').setValue('');
    await wrapper.get('form').trigger('submit');
    const errorsText = wrapper.get('[data-testid="form-errors"]').text();
    expect(errorsText).toContain('evidenceRef');
    expect(errorsText).toContain('reason');
    expect(wrapper.emitted('submit')).toBeFalsy();
  });

  it('四结论分支均可提交并展示结果与账本反馈，冲突时展示 409 原因', async () => {
    const wrapper = mount(VerificationPanel, { props: { isOwner: true } });
    await flushPromises();
    expect(apiMocks.listPendingVerifications).toHaveBeenCalledTimes(1);
    await wrapper.get('[data-request-id="req-001"] button').trigger('click');
    await wrapper.get('[data-testid="actual-tokens"]').setValue('150');
    await wrapper.get('[data-testid="evidence-ref"]').setValue('provider-bill-2026-12');
    await wrapper.get('[data-testid="verification-reason"]').setValue('服务商账单确认成功');
    await wrapper.get('form').trigger('submit');
    await flushPromises();
    expect(apiMocks.verifyInvocation).toHaveBeenCalledWith('req-001', {
      outcome: 'A',
      actualTokens: 150,
      evidenceRef: 'provider-bill-2026-12',
      reason: '服务商账单确认成功',
      confirmation: 'confirm'
    });
    const resultText = wrapper.get('[data-testid="verification-result"]').text();
    expect(resultText).toContain('succeeded');
    expect(resultText).toContain('actual');
    expect(resultText).toContain('settle(150)');
    expect(resultText).toContain('audit-001');

    // B/C/D 分支提交与 409 冲突展示
    for (const outcome of ['B', 'C', 'D'] as const) {
      await wrapper.get('[data-testid="outcome-select"]').setValue(outcome);
      await wrapper.get('[data-testid="actual-tokens"]').setValue('');
      await wrapper.get('form').trigger('submit');
      await flushPromises();
      expect(apiMocks.verifyInvocation).toHaveBeenLastCalledWith(
        'req-001',
        expect.objectContaining({ outcome })
      );
    }
    apiMocks.verifyInvocation.mockRejectedValueOnce(new Error('与既有核查结论冲突，不得改写既有核查结果'));
    await wrapper.get('[data-testid="outcome-select"]').setValue('A');
    await wrapper.get('[data-testid="actual-tokens"]').setValue('150');
    await wrapper.get('form').trigger('submit');
    await flushPromises();
    expect(wrapper.get('[data-testid="verification-error"]').text()).toContain('冲突');
  });

  it('C 结论支持可选执行结果证据（succeeded/failed），非 C 不可选择且不提供跳过或直接置成功', async () => {
    const wrapper = mount(VerificationPanel, { props: { isOwner: true } });
    await flushPromises();
    await wrapper.get('[data-request-id="req-001"] button').trigger('click');
    apiMocks.verifyInvocation.mockResolvedValueOnce({
      ...verificationResult,
      status: 'succeeded',
      usageTruthStatus: 'unavailable',
      usageRecordRef: null,
      ledgerEvents: []
    });
    await wrapper.get('[data-testid="outcome-select"]').setValue('C');
    await wrapper.get('[data-testid="evidence-ref"]').setValue('provider-evidence');
    await wrapper.get('[data-testid="verification-reason"]').setValue('证据支持执行成功');
    await wrapper.get('[data-testid="execution-outcome-select"]').setValue('succeeded');
    await wrapper.get('form').trigger('submit');
    await flushPromises();
    expect(apiMocks.verifyInvocation).toHaveBeenLastCalledWith(
      'req-001',
      expect.objectContaining({ outcome: 'C', executionOutcome: 'succeeded' })
    );
    expect(wrapper.text()).toContain('不写入实际用量');
    expect(wrapper.text()).toContain('不释放预留');

    // C 未提供执行结果证据时保持原状态（不发送 executionOutcome）
    await wrapper.get('[data-testid="execution-outcome-select"]').setValue('');
    await wrapper.get('form').trigger('submit');
    await flushPromises();
    const lastCall = apiMocks.verifyInvocation.mock.calls.at(-1)?.[1];
    expect(lastCall).toBeTruthy();
    expect(lastCall).not.toHaveProperty('executionOutcome');

    // 非 C 选择执行结果证据时校验报错
    await wrapper.get('[data-testid="outcome-select"]').setValue('B');
    await wrapper.get('[data-testid="execution-outcome-select"]').setValue('failed');
    await wrapper.get('form').trigger('submit');
    expect(wrapper.get('[data-testid="form-errors"]').text()).toContain('仅结论 C');
  });

  it('非 Owner 不请求待核查列表且隐藏核查表单', async () => {
    const wrapper = mount(VerificationPanel, { props: { isOwner: false } });
    await flushPromises();
    expect(apiMocks.listPendingVerifications).not.toHaveBeenCalled();
    expect(wrapper.find('[data-testid="verification-form"]').exists()).toBe(false);
    expect(wrapper.text()).not.toContain('req-001');
    expect(wrapper.text()).toContain('仅对 Owner 可见');
  });
});
