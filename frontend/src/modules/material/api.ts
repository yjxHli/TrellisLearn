import { apiRequest, apiUpload } from '@/api/client';

export interface FileDetail {
  fileId: string;
  originalName: string;
  mimeType: string;
  sizeBytes: number;
  checksumSha256: string;
  uploadStatus: string;
  uploadedAt: string;
}

export interface UploadTaskItem {
  taskId: string;
  fileId: string;
  status: string;
  processingStage: string;
}

export interface UploadResult {
  duplicate: boolean;
  files: Array<{ fileId: string; originalName: string; mimeType: string; sizeBytes: number; checksumSha256: string }>;
  tasks: UploadTaskItem[];
}

export interface TaskDetail {
  taskId: string;
  fileId: string;
  originalName: string;
  mimeType: string;
  taskStatus: string;
  processingStage: string;
  failureCategory: string | null;
  failureReason: string | null;
  createdAt: string;
  startedAt: string | null;
  completedAt: string | null;
  aiTask: {
    taskRef: string;
    status: string;
    purposeCode: string;
    invocations: Array<{ requestId: string; status: string; failureCategory: string | null; usageTruthStatus: string }>;
  } | null;
  duplicateDecisionDetail: {
    entryTitle: string;
    candidates: DuplicateCandidate[];
  } | null;
}

export interface DuplicateCandidate {
  entryRef: string;
  entryTitle: string;
  matchedPointTitle: string | null;
  similarity: number;
  matchReason: string;
}

export interface DuplicateDecisionResult {
  taskId: string;
  decision: string;
  targetEntryRef: string | null;
  entryRef: string | null;
  taskStatus: string;
  processingStage: string;
  idempotentReplay: boolean;
  message: string;
}

export interface ReuploadResponse {
  reuploadId: string;
  analysisTaskRef: string;
  matchStatus: string;
  matchedEntryRef: string | null;
  candidateEntries: DuplicateCandidate[];
  requiresTargetSelection: boolean;
  sourceFileRef: string | null;
}

export function listFiles(): Promise<FileDetail[]> {
  return apiRequest<FileDetail[]>('/material/files');
}

export function uploadFiles(files: File[], instruction?: string): Promise<UploadResult> {
  const form = new FormData();
  for (const file of files) {
    form.append('files', file);
  }
  if (instruction && instruction.trim()) {
    form.append('instruction', instruction.trim());
  }
  return apiUpload<UploadResult>('/material/files', form);
}

export function getTask(taskId: string): Promise<TaskDetail> {
  return apiRequest<TaskDetail>(`/material/tasks/${taskId}`);
}

export function retryTask(taskId: string, reason: string): Promise<Record<string, unknown>> {
  return apiRequest(`/material/tasks/${taskId}/retry`, { method: 'POST', body: { reason } });
}

export function decideDuplicateDecision(
  taskId: string,
  decision: 'merge' | 'new' | 'cancel',
  targetEntryRef?: string,
  reason?: string
): Promise<DuplicateDecisionResult> {
  return apiRequest<DuplicateDecisionResult>(`/material/tasks/${taskId}/duplicate-decision`, {
    method: 'POST',
    body: { decision, targetEntryRef, reason }
  });
}

export function uploadReupload(
  file: File,
  options?: { instruction?: string; sourceFileId?: string; targetEntryId?: string }
): Promise<ReuploadResponse> {
  const form = new FormData();
  form.append('files', file);
  if (options?.instruction) {
    form.append('instruction', options.instruction);
  }
  if (options?.sourceFileId) {
    form.append('sourceFileId', options.sourceFileId);
  }
  if (options?.targetEntryId) {
    form.append('targetEntryId', options.targetEntryId);
  }
  return apiUpload<ReuploadResponse>('/material/reuploads', form);
}

export function selectReuploadTarget(
  reuploadId: string,
  targetEntryRef: string,
  reason?: string
): Promise<ReuploadResponse> {
  return apiRequest<ReuploadResponse>(`/material/reuploads/${reuploadId}/target`, {
    method: 'POST',
    body: { targetEntryRef, reason }
  });
}
