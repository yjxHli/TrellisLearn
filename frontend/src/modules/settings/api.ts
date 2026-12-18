import { apiRequest } from '@/api/client';

export interface LedgerEventSummary {
  eventType: string;
  reservedTokens: number;
  actualTokens: number | null;
  deltaTokens: number | null;
  occurredAt: string;
}

export interface PendingInvocationItem {
  callId: string;
  requestId: string;
  providerRequestId: string | null;
  status: string;
  usageTruthStatus: string;
  failureCategory: string | null;
  aiTaskRef: string;
  aiTaskStatus: string;
  purposeCode: string;
  modelConfigRef: string;
  modelDisplayName: string;
  businessObjectType: string;
  reservedTokensTotal: number;
  ledgerEvents: LedgerEventSummary[];
}

export interface PendingVerificationPage {
  items: PendingInvocationItem[];
  nextCursor: string | null;
}

export interface VerificationRequest {
  outcome: 'A' | 'B' | 'C' | 'D';
  actualTokens?: number;
  evidenceRef: string;
  reason: string;
  confirmation?: string;
  executionOutcome?: 'succeeded' | 'failed';
}

export interface VerificationLedgerResult {
  eventType: string;
  tokens: number;
  deltaTokens: number | null;
  occurredAt: string;
  idempotencyKey: string;
}

export interface VerificationResult {
  requestId: string;
  status: string;
  usageTruthStatus: string;
  ledgerEvents: VerificationLedgerResult[];
  auditEventRef: string;
  usageRecordRef: string | null;
  idempotentReplay: boolean;
}

export interface ModelView {
  id: string;
  displayName: string;
  providerName: string | null;
  protocolType: string;
  apiBaseUrl: string;
  modelId: string;
  enabled: boolean;
  apiKeyConfigured: boolean;
  connectionStatus: string;
  capabilityValidation: Record<string, string>;
}

export function listPendingVerifications(cursor?: string, limit?: number): Promise<PendingVerificationPage> {
  const query = new URLSearchParams();
  if (cursor) {
    query.set('cursor', cursor);
  }
  if (limit) {
    query.set('limit', String(limit));
  }
  const suffix = query.toString() ? `?${query.toString()}` : '';
  return apiRequest<PendingVerificationPage>(`/settings/ai-invocations/pending-verification${suffix}`);
}

export function verifyInvocation(requestId: string, request: VerificationRequest): Promise<VerificationResult> {
  return apiRequest<VerificationResult>(`/settings/ai-invocations/${encodeURIComponent(requestId)}/verification`, {
    method: 'POST',
    body: request
  });
}

export function listModels(): Promise<ModelView[]> {
  return apiRequest<ModelView[]>('/settings/models');
}
