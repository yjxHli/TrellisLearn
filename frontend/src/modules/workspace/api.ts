import { apiRequest } from '@/api/client';

export interface NavigationEntry {
  code: string;
  label: string;
  route: string;
  entryType: 'business' | 'settings';
  defaultHome: boolean;
}

export interface QuickEntry {
  code: string;
  label: string;
  route: string;
}

export interface SectionPreference {
  moduleCode: string;
  title: string;
  visible: boolean;
  displayOrder: number;
  layoutConfig?: Record<string, unknown>;
}

export interface TaskSummary {
  id: string;
  knowledgePointRef: string;
  pointTitle: string;
  taskDate: string;
  taskOrder: number;
  allocatedMinutes: number;
  primaryMode: string;
  taskStatus: string;
  executionMarker: string | null;
}

export interface PendingItem {
  type: string;
  label: string;
  count: number;
  route: string;
}

export interface RecentRecord {
  id: string;
  taskRef: string;
  knowledgePointRef: string;
  pointTitle: string;
  fromStatus: string | null;
  toStatus: string;
  executionMarkerAfter: string | null;
  reason: string;
  occurredAt: string;
}

export interface GuidanceStep {
  step: number;
  title: string;
  description: string;
  route: string;
}

export interface CompletionView {
  planVersionRef: string;
  originalTotal: number;
  rawNumerator: number;
  rawDenominator: number;
  rawCompletionRatePercent: number | null;
  effectiveNumerator: number;
  effectiveDenominator: number;
  effectiveCompletionRatePercent: number | null;
  effectiveRateDisplay: string;
  statusCounts: Record<string, number>;
  markerCounts: Record<string, number>;
  completedFormal: number;
  cancelled: number;
  skipped: number;
  delayed: number;
  restricted: number;
  partiallyCompleted: number;
}

export interface WorkspaceSummary {
  date: string;
  todayTasks: TaskSummary[];
  reviews: TaskSummary[];
  pendingItems: PendingItem[];
  progress: CompletionView | null;
  recentRecords: RecentRecord[];
  navigation: NavigationEntry[];
  quickEntries: QuickEntry[];
  sections: SectionPreference[];
  emptyState: boolean;
  initializationGuidance: GuidanceStep[];
}

export function getWorkspaceSummary(date?: string): Promise<WorkspaceSummary> {
  const query = date ? `?date=${encodeURIComponent(date)}` : '';
  return apiRequest<WorkspaceSummary>(`/workspace/summary${query}`);
}

export function updateWorkspaceSections(
  modules: Array<{ moduleCode: string; visible: boolean; displayOrder: number; layoutConfig?: Record<string, unknown> }>,
  reason: string
): Promise<SectionPreference[]> {
  return apiRequest<SectionPreference[]>('/workspace/sections', {
    method: 'PUT',
    body: { modules, reason }
  });
}
