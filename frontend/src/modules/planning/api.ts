import { apiRequest } from '@/api/client';
import type { CompletionView } from '@/modules/workspace/api';

export type { CompletionView };

export interface GoalLink {
  pointRef?: string;
  pointTitle?: string;
  linkStatus?: string;
  relevanceLevel?: number | null;
  targetLevel: string;
}

export interface GoalView {
  id: string;
  goalName: string;
  goalDescription: string | null;
  goalType: string;
  userPriority: number;
  status: string;
  startTime: string;
  endTime: string | null;
  links: GoalLink[];
}

export interface TaskView {
  id: string;
  planVersionRef: string;
  knowledgePointRef: string;
  pointTitle: string;
  taskDate: string;
  taskOrder: number;
  allocatedMinutes: number;
  estimatedMinutes: number | null;
  primaryMode: string;
  taskStatus: string;
  executionMarker: string | null;
}

export interface DayView {
  taskDate: string;
  dailyBudgetMinutes: number;
  allocatedMinutes: number;
  tasks: TaskView[];
}

export interface PlanView {
  id: string;
  versionNumber: number;
  parentPlanRef: string | null;
  status: string;
  branchRef: string | null;
  branchName: string | null;
  totalDays: number;
  startDate: string;
  endDate: string;
  adaptationProposalRef: string | null;
  effectiveAt: string | null;
  createdAt: string;
  planSnapshot: Record<string, unknown>;
  goalSnapshot: Record<string, unknown>;
  dependencySnapshot: Record<string, unknown>;
  estimateSnapshot: Record<string, unknown>;
  dailyBudgetSnapshot: Record<string, unknown>;
  generationBasis: Record<string, unknown>;
  days: DayView[];
}

export interface ProposalView {
  id: string;
  currentPlanVersionRef: string;
  status: string;
  reasonSnapshot: Record<string, unknown>;
  diffSnapshot: Record<string, unknown>;
  basisSnapshot: Record<string, unknown>;
  proposedPlanSnapshot: Record<string, unknown>;
  decisionReason: string | null;
  createdAt: string;
  decidedAt: string | null;
}

export interface TodoView {
  date: string;
  planVersionRef: string | null;
  message: string | null;
  tasks: TaskView[];
  overdueTasks: TaskView[];
}

export interface DailyRecordResult {
  taskId: string;
  taskStatus: string;
  executionMarker: string | null;
  studyContent: string;
  recorded: boolean;
  contradictionDetected: boolean;
  requiresDecision: boolean;
  awaitingDecision: boolean;
  message: string | null;
  historyId: number | null;
}

export function listGoals(): Promise<GoalView[]> {
  return apiRequest<GoalView[]>('/planning/goals');
}

export function createGoal(body: Record<string, unknown>): Promise<GoalView> {
  return apiRequest<GoalView>('/planning/goals', { method: 'POST', body });
}

export function generatePlan(body: {
  branchId: string;
  goalRefs?: string[];
  dailyBudgetMinutes: number;
  startDate?: string;
  totalDays?: number | null;
}): Promise<PlanView> {
  return apiRequest<PlanView>('/planning/plans/generate', { method: 'POST', body });
}

export function getCurrentPlan(): Promise<PlanView> {
  return apiRequest<PlanView>('/planning/plans/current');
}

export function getPlan(planId: string): Promise<PlanView> {
  return apiRequest<PlanView>(`/planning/plans/${planId}`);
}

export function confirmPlan(planId: string): Promise<PlanView> {
  return apiRequest<PlanView>(`/planning/plans/${planId}/confirm`, { method: 'POST', body: {} });
}

export function adjustPlan(planId: string, totalDays: number, reason: string): Promise<PlanView> {
  return apiRequest<PlanView>(`/planning/plans/${planId}/adjust`, {
    method: 'POST',
    body: { totalDays, reason }
  });
}

export function getCompletion(planId: string, asOf?: string): Promise<CompletionView> {
  const query = asOf ? `?asOf=${encodeURIComponent(asOf)}` : '';
  return apiRequest<CompletionView>(`/planning/plans/${planId}/completion${query}`);
}

export function getTodo(date?: string): Promise<TodoView> {
  const query = date ? `?date=${encodeURIComponent(date)}` : '';
  return apiRequest<TodoView>(`/planning/todo${query}`);
}

export function updateTaskStatus(
  taskId: string,
  body: { taskStatus?: string; executionMarker?: string | null; reason: string }
): Promise<TaskView> {
  return apiRequest<TaskView>(`/planning/tasks/${taskId}/status`, { method: 'PATCH', body });
}

export function dailyRecord(
  taskId: string,
  body: { completed: boolean; studyContent: string; reason?: string; contradictionDecision?: string }
): Promise<DailyRecordResult> {
  return apiRequest<DailyRecordResult>(`/planning/tasks/${taskId}/daily-record`, { method: 'POST', body });
}

export function listProposals(): Promise<ProposalView[]> {
  return apiRequest<ProposalView[]>('/planning/proposals');
}

export function createProposal(body: { reason: string; fromDate?: string }): Promise<ProposalView> {
  return apiRequest<ProposalView>('/planning/proposals', { method: 'POST', body });
}

export function decideProposal(
  proposalId: string,
  body: { decision: 'accept' | 'reject' | 'defer'; reason: string }
): Promise<{ proposal: ProposalView; activePlanVersionRef: string | null; decision: string; activePlanChanged: boolean }> {
  return apiRequest(`/planning/proposals/${proposalId}/decision`, { method: 'POST', body });
}
