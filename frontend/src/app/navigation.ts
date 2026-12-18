/**
 * AC-193～AC-199：六个一级业务入口 + 一个独立系统配置入口（共七个），TodoList 归属学习计划中心。
 */
export interface AppNavEntry {
  code: string;
  label: string;
  route: string;
  entryType: 'business' | 'settings';
  defaultHome: boolean;
}

export const APP_NAVIGATION: AppNavEntry[] = [
  { code: 'workspace', label: '学习工作台', route: '/', entryType: 'business', defaultHome: true },
  { code: 'material', label: '资料中心', route: '/material', entryType: 'business', defaultHome: false },
  { code: 'knowledge', label: '知识库管理', route: '/knowledge', entryType: 'business', defaultHome: false },
  { code: 'planning', label: '学习计划中心', route: '/planning', entryType: 'business', defaultHome: false },
  { code: 'assessment', label: '知识评估中心', route: '/assessment', entryType: 'business', defaultHome: false },
  { code: 'analytics', label: '学习分析中心', route: '/analytics', entryType: 'business', defaultHome: false },
  { code: 'settings', label: '系统配置', route: '/settings', entryType: 'settings', defaultHome: false }
];
