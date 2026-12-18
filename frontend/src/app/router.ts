import { createRouter, createWebHistory } from 'vue-router';
import WorkspaceView from '@/modules/workspace/views/WorkspaceView.vue';
import MaterialView from '@/modules/material/views/MaterialView.vue';
import KnowledgeView from '@/modules/knowledge/views/KnowledgeView.vue';
import KnowledgeGraphView from '@/modules/knowledge/views/KnowledgeGraphView.vue';
import PlanningView from '@/modules/planning/views/PlanningView.vue';
import SettingsView from '@/modules/settings/views/SettingsView.vue';
import PlaceholderView from './views/PlaceholderView.vue';
import LoginView from './views/LoginView.vue';

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', name: 'login', component: LoginView },
    { path: '/', name: 'workspace', component: WorkspaceView },
    { path: '/material', name: 'material', component: MaterialView },
    { path: '/knowledge', name: 'knowledge', component: KnowledgeView },
    { path: '/knowledge/graph', name: 'knowledge-graph', component: KnowledgeGraphView },
    {
      path: '/planning',
      name: 'planning',
      component: PlanningView
    },
    {
      path: '/assessment',
      name: 'assessment',
      component: PlaceholderView,
      props: { title: '知识评估中心', description: '知识测试、证据管理、掌握度评估（M2+ 阶段实现）' }
    },
    {
      path: '/analytics',
      name: 'analytics',
      component: PlaceholderView,
      props: { title: '学习分析中心', description: '学习统计、进度分析和学习表现分析（M3+ 阶段实现）' }
    },
    { path: '/settings', name: 'settings', component: SettingsView }
  ]
});
