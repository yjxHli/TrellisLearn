import { describe, expect, it, vi } from 'vitest';
import { mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { createRouter, createMemoryHistory } from 'vue-router';
import App from '@/app/App.vue';
import WorkspaceSummary from './components/WorkspaceSummary.vue';
import type { WorkspaceSummary as SummaryData } from './api';

const baseSummary: SummaryData = {
  date: '2026-12-20',
  todayTasks: [
    {
      id: 'task-1',
      knowledgePointRef: 'point-1',
      pointTitle: '矩阵乘法',
      taskDate: '2026-12-20',
      taskOrder: 1,
      allocatedMinutes: 30,
      primaryMode: '新知识学习',
      taskStatus: '待开始',
      executionMarker: null
    }
  ],
  reviews: [
    {
      id: 'task-2',
      knowledgePointRef: 'point-2',
      pointTitle: '向量空间',
      taskDate: '2026-12-20',
      taskOrder: 2,
      allocatedMinutes: 20,
      primaryMode: '周期复习',
      taskStatus: '待开始',
      executionMarker: null
    }
  ],
  pendingItems: [{ type: 'dependency_review', label: '待确认知识依赖', count: 2, route: '/knowledge/dependencies' }],
  progress: {
    planVersionRef: 'plan-1',
    originalTotal: 5,
    rawNumerator: 1,
    rawDenominator: 5,
    rawCompletionRatePercent: 20,
    effectiveNumerator: 1,
    effectiveDenominator: 3,
    effectiveCompletionRatePercent: 33.33,
    effectiveRateDisplay: '33.33%',
    statusCounts: { 已完成: 1 },
    markerCounts: { 阶段性完成: 1 },
    completedFormal: 1,
    cancelled: 1,
    skipped: 1,
    delayed: 0,
    restricted: 0,
    partiallyCompleted: 1
  },
  recentRecords: [
    {
      id: '1',
      taskRef: 'task-1',
      knowledgePointRef: 'point-1',
      pointTitle: '矩阵乘法',
      fromStatus: '待开始',
      toStatus: '进行中',
      executionMarkerAfter: null,
      reason: '开始学习',
      occurredAt: '2026-12-20T01:00:00Z'
    }
  ],
  navigation: [],
  quickEntries: [
    { code: 'knowledge', label: '知识库', route: '/knowledge' },
    { code: 'planning', label: '学习计划', route: '/planning' },
    { code: 'graph', label: '知识图谱', route: '/knowledge/graph' },
    { code: 'analytics', label: '学习统计', route: '/analytics' },
    { code: 'material', label: '资料中心', route: '/material' },
    { code: 'settings', label: '系统设置', route: '/settings' }
  ],
  sections: [
    { moduleCode: 'today_tasks', title: '今日任务', visible: true, displayOrder: 1 },
    { moduleCode: 'reviews', title: '待复习', visible: true, displayOrder: 2 },
    { moduleCode: 'pending', title: '待处理事项', visible: true, displayOrder: 3 },
    { moduleCode: 'progress', title: '学习进度', visible: true, displayOrder: 4 },
    { moduleCode: 'recent_records', title: '最近学习记录', visible: true, displayOrder: 5 }
  ],
  emptyState: false,
  initializationGuidance: []
};

function memoryRouter() {
  return createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/', component: { template: '<div>workspace</div>' } },
      { path: '/:pathMatch(.*)*', component: { template: '<div>page</div>' } }
    ]
  });
}

describe('T028/T029 工作台聚合与七个独立导航入口（AC-193～AC-199、AC-201）', () => {
  it('主导航渲染六个一级业务入口与独立系统配置入口，TodoList 不单独成入口', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('offline')));
    const router = memoryRouter();
    await router.push('/');
    await router.isReady();
    const wrapper = mount(App, { global: { plugins: [createPinia(), router] } });
    const navLinks = wrapper.findAll('[data-nav-code]');
    expect(navLinks).toHaveLength(7);
    const businessCodes = navLinks
      .filter((node) => node.attributes('data-entry-type') === 'business')
      .map((node) => node.attributes('data-nav-code'));
    expect(businessCodes).toEqual(['workspace', 'material', 'knowledge', 'planning', 'assessment', 'analytics']);
    const settings = navLinks.filter((node) => node.attributes('data-entry-type') === 'settings');
    expect(settings).toHaveLength(1);
    expect(settings[0]!.attributes('data-nav-code')).toBe('settings');
    expect(wrapper.text()).not.toContain('TodoList');
    expect(wrapper.text()).toContain('学习工作台');
    expect(wrapper.text()).toContain('资料中心');
    expect(wrapper.text()).toContain('系统配置');
  });

  it('工作台展示今日任务、待复习、待处理事项、学习进度、最近学习记录与快捷入口', async () => {
    const router = memoryRouter();
    await router.push('/');
    await router.isReady();
    const wrapper = mount(WorkspaceSummary, { props: { summary: baseSummary }, global: { plugins: [router] } });
    expect(wrapper.get('[data-testid="today-tasks"]').text()).toContain('矩阵乘法');
    expect(wrapper.get('[data-testid="reviews"]').text()).toContain('向量空间');
    expect(wrapper.get('[data-testid="pending-items"]').text()).toContain('待确认知识依赖');
    expect(wrapper.get('[data-testid="progress"]').text()).toContain('20.00%');
    expect(wrapper.get('[data-testid="progress"]').text()).toContain('33.33%');
    expect(wrapper.get('[data-testid="recent-records"]').text()).toContain('开始学习');
    const quickLinks = wrapper.findAll('[data-testid="quick-entries"] a').map((link) => link.text());
    expect(quickLinks).toEqual(['知识库', '学习计划', '知识图谱', '学习统计', '资料中心', '系统设置']);
  });

  it('空数据时展示初始化引导，有效任务为 0 时显示「暂无有效任务」而非 100%', async () => {
    const router = memoryRouter();
    await router.push('/');
    await router.isReady();
    const emptySummary: SummaryData = {
      ...baseSummary,
      todayTasks: [],
      reviews: [],
      pendingItems: [],
      progress: null,
      recentRecords: [],
      emptyState: true,
      initializationGuidance: [
        { step: 1, title: '上传学习资料', description: '上传 PNG 或 Markdown 资料', route: '/material' },
        { step: 2, title: '整理知识库与分支', description: '维护知识点与依赖', route: '/knowledge' },
        { step: 3, title: '生成学习计划', description: '生成并确认正式计划', route: '/planning' }
      ]
    };
    const emptyWrapper = mount(WorkspaceSummary, {
      props: { summary: emptySummary },
      global: { plugins: [router] }
    });
    expect(emptyWrapper.get('[data-testid="initialization-guidance"]').text()).toContain('上传学习资料');
    expect(emptyWrapper.text()).toContain('暂无生效中的学习计划');

    const zeroEffective: SummaryData = {
      ...baseSummary,
      progress: {
        ...baseSummary.progress!,
        effectiveDenominator: 0,
        effectiveNumerator: 0,
        effectiveCompletionRatePercent: null,
        effectiveRateDisplay: '暂无有效任务'
      }
    };
    const zeroWrapper = mount(WorkspaceSummary, {
      props: { summary: zeroEffective },
      global: { plugins: [router] }
    });
    const progressText = zeroWrapper.get('[data-testid="progress"]').text();
    expect(progressText).toContain('暂无有效任务');
    expect(progressText).not.toContain('100.00%');
  });

  it('模块顺序与显示可调整并提交保存', async () => {
    const router = memoryRouter();
    await router.push('/');
    await router.isReady();
    const wrapper = mount(WorkspaceSummary, { props: { summary: baseSummary }, global: { plugins: [router] } });
    await wrapper.get('[data-visible-toggle="reviews"]').setValue(false);
    // 将 recent_records 上移 4 次到第一位
    const preferenceItems = wrapper.findAll('[data-testid="section-preferences"] li');
    expect(preferenceItems).toHaveLength(5);
    for (let i = 0; i < 4; i++) {
      await wrapper
        .findAll('[data-testid="section-preferences"] li')[4 - i]!
        .findAll('button')[0]!
        .trigger('click');
    }
    await wrapper.findAll('[data-testid="section-preferences"] button').at(-1)!.trigger('click');
    const emitted = wrapper.emitted('save-sections');
    expect(emitted).toBeTruthy();
    const payload = emitted![0]![0] as Array<{ moduleCode: string; visible: boolean; displayOrder: number }>;
    expect(payload[0]!.moduleCode).toBe('recent_records');
    expect(payload[0]!.displayOrder).toBe(1);
    const reviews = payload.find((item) => item.moduleCode === 'reviews');
    expect(reviews?.visible).toBe(false);
    // 保存后隐藏模块不再显示
    expect(wrapper.findAll('[data-section]').map((node) => node.attributes('data-section'))).not.toContain('reviews');
  });
});
