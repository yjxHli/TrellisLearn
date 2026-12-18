import { apiRequest } from '@/api/client';

export interface BranchView {
  id: string;
  parentBranchRef: string | null;
  branchName: string;
  description: string | null;
  depth: number;
  siblingOrder: number;
  status: string;
}

export interface PointSummary {
  id: string;
  title: string;
  contentText: string;
  lifecycleStatus: string;
  knowledgeType: string;
  sourceVerificationStatus: string | null;
}

export interface EntryView {
  id: string;
  title: string;
  bufferStatus: string;
  branchRef: string | null;
  branchName: string | null;
  branchAssignmentSource: string | null;
  points: PointSummary[];
}

export interface DependencyView {
  id: string;
  prerequisitePointRef: string;
  dependentPointRef: string;
  kind: string;
  status: string;
  sourceLayer: string;
  confidence: number | null;
  rationale: string;
  evidence: Record<string, unknown> | null;
  pendingReason: string | null;
  matchedRevokedHistoryRef: string | null;
  branchRef: string | null;
  confirmedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface GraphNode {
  type: string;
  id: string;
  title: string;
  branchRef: string | null;
}

export interface GraphEdge {
  id: string;
  prerequisitePointRef: string;
  dependentPointRef: string;
  kind: string;
  status: string;
  sourceLayer: string;
  confidence: number | null;
  rationale: string;
  evidence: Record<string, unknown> | null;
  createdAt: string;
  confirmedAt: string | null;
}

export interface GraphView {
  nodes: GraphNode[];
  edges: GraphEdge[];
  truncated: boolean;
  truncationHint: string | null;
}

export interface BranchProposalView {
  id: string;
  proposedName: string;
  proposedDescription: string | null;
  rationale: string;
  proposalSource: string;
  status: string;
  memberEntryRefs: string[];
}

export function listBranches(): Promise<BranchView[]> {
  return apiRequest<BranchView[]>('/knowledge/branches');
}

export function createBranch(body: { branchName: string; description?: string; parentBranchId?: string }): Promise<BranchView> {
  return apiRequest<BranchView>('/knowledge/branches', { method: 'POST', body });
}

export function listEntries(params?: { bufferStatus?: string; branchId?: string }): Promise<EntryView[]> {
  const query = new URLSearchParams();
  if (params?.bufferStatus) {
    query.set('bufferStatus', params.bufferStatus);
  }
  if (params?.branchId) {
    query.set('branchId', params.branchId);
  }
  const suffix = query.toString() ? `?${query.toString()}` : '';
  return apiRequest<EntryView[]>(`/knowledge/entries${suffix}`);
}

export function assignEntry(entryId: string, targetBranchId: string, reason?: string): Promise<EntryView> {
  return apiRequest<EntryView>(`/knowledge/entries/${entryId}/assign`, {
    method: 'POST',
    body: { targetBranchId, reason }
  });
}

export function listDependencies(params?: { status?: string; branchId?: string; sourceLayer?: string }): Promise<DependencyView[]> {
  const query = new URLSearchParams();
  if (params?.status) {
    query.set('status', params.status);
  }
  if (params?.branchId) {
    query.set('branchId', params.branchId);
  }
  if (params?.sourceLayer) {
    query.set('sourceLayer', params.sourceLayer);
  }
  const suffix = query.toString() ? `?${query.toString()}` : '';
  return apiRequest<DependencyView[]>(`/knowledge/dependencies${suffix}`);
}

export function createDependency(body: {
  prerequisitePointId: string;
  dependentPointId: string;
  kind: string;
  rationale: string;
  reason: string;
}): Promise<DependencyView> {
  return apiRequest<DependencyView>('/knowledge/dependencies', { method: 'POST', body });
}

export function decideDependency(
  dependencyId: string,
  decision: 'confirm' | 'reject',
  reason: string
): Promise<{ dependency: DependencyView; rejected: boolean }> {
  return apiRequest(`/knowledge/dependencies/${dependencyId}/decision`, {
    method: 'POST',
    body: { decision, reason }
  });
}

export function getGraph(branchId?: string): Promise<GraphView> {
  const suffix = branchId ? `?branchId=${encodeURIComponent(branchId)}` : '';
  return apiRequest<GraphView>(`/knowledge/graph${suffix}`);
}

export function listBranchProposals(): Promise<BranchProposalView[]> {
  return apiRequest<BranchProposalView[]>('/knowledge/branch-proposals');
}

export function decideBranchProposal(
  proposalId: string,
  decision: 'accept' | 'reject' | 'revoke' | 'rename',
  reason: string,
  newName?: string
): Promise<Record<string, unknown>> {
  return apiRequest(`/knowledge/branch-proposals/${proposalId}/decision`, {
    method: 'POST',
    body: { decision, reason, newName }
  });
}

export function runClustering(): Promise<Record<string, unknown>> {
  return apiRequest('/knowledge/clusters/run', { method: 'POST', body: {} });
}

export interface LifecycleResult {
  pointRef: string;
  lifecycleStatus: string;
  dependencyReviewStatus: string | null;
  triggeredReviews: DependencyReviewView[];
  auditEventRef: string;
}

export interface DependencyReviewView {
  id: string;
  pointRef: string | null;
  dependencyRef: string | null;
  triggerReason: string;
  impactSnapshot: Record<string, unknown>;
  status: string;
  resolution: string | null;
  createdAt: string;
  resolvedAt: string | null;
  pointDependencyReviewStatus: string | null;
}

export function confirmPointEffective(pointRef: string, reason: string, confirmed: boolean): Promise<LifecycleResult> {
  return apiRequest<LifecycleResult>(`/knowledge/points/${pointRef}/lifecycle/confirm`, {
    method: 'POST',
    body: { reason, confirmed }
  });
}

export function archivePoint(pointRef: string, reason: string, confirmed: boolean): Promise<LifecycleResult> {
  return apiRequest<LifecycleResult>(`/knowledge/points/${pointRef}/lifecycle/archive`, {
    method: 'POST',
    body: { reason, confirmed }
  });
}

export function deprecatePoint(pointRef: string, reason: string, confirmed: boolean): Promise<LifecycleResult> {
  return apiRequest<LifecycleResult>(`/knowledge/points/${pointRef}/lifecycle/deprecate`, {
    method: 'POST',
    body: { reason, confirmed }
  });
}

export function restorePoint(
  pointRef: string,
  reason: string,
  reviewNote: string,
  confirmed: boolean
): Promise<LifecycleResult> {
  return apiRequest<LifecycleResult>(`/knowledge/points/${pointRef}/lifecycle/restore`, {
    method: 'POST',
    body: { reason, reviewNote, confirmed }
  });
}

export function listDependencyReviews(params?: { status?: string; pointId?: string }): Promise<DependencyReviewView[]> {
  const query = new URLSearchParams();
  if (params?.status) {
    query.set('status', params.status);
  }
  if (params?.pointId) {
    query.set('pointId', params.pointId);
  }
  const suffix = query.toString() ? `?${query.toString()}` : '';
  return apiRequest<DependencyReviewView[]>(`/knowledge/dependency-reviews${suffix}`);
}

export function decideDependencyReview(
  reviewId: string,
  decision: 'resolve' | 'dismiss',
  resolution: string,
  reason: string
): Promise<DependencyReviewView> {
  return apiRequest<DependencyReviewView>(`/knowledge/dependency-reviews/${reviewId}/decision`, {
    method: 'POST',
    body: { decision, resolution, reason }
  });
}
