/**
 * 统一前端 API Client（plan.md 3.4 / 4.1 / 4.4）。
 * 所有业务页面必须经由本模块访问后端，不得各自实现独立 HTTP 约定。
 */

export const API_BASE_PATH = '/api/v1';

export interface ApiErrorPayload {
  code: string;
  message: string;
  traceId: string;
  details?: Array<{ field: string; message: string }>;
}

export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly traceId: string;
  readonly details?: Array<{ field: string; message: string }>;

  constructor(status: number, payload: ApiErrorPayload) {
    super(payload.message);
    this.name = 'ApiError';
    this.status = status;
    this.code = payload.code;
    this.traceId = payload.traceId;
    this.details = payload.details;
  }
}

export class NetworkError extends Error {
  constructor(message = '网络请求失败，请稍后重试') {
    super(message);
    this.name = 'NetworkError';
  }
}

export interface RequestOptions {
  method?: string;
  headers?: Record<string, string>;
  body?: unknown;
  signal?: AbortSignal;
}

function readCookie(name: string): string | null {
  if (typeof document === 'undefined') {
    return null;
  }
  const prefix = `${name}=`;
  for (const part of document.cookie.split(';')) {
    const trimmed = part.trim();
    if (trimmed.startsWith(prefix)) {
      return decodeURIComponent(trimmed.substring(prefix.length));
    }
  }
  return null;
}

function csrfHeaders(method: string): Record<string, string> {
  if (method === 'GET' || method === 'HEAD' || method === 'OPTIONS') {
    return {};
  }
  const token = readCookie('XSRF-TOKEN');
  return token ? { 'X-CSRF-Token': token } : {};
}

function isApiErrorPayload(value: unknown): value is ApiErrorPayload {
  if (typeof value !== 'object' || value === null) {
    return false;
  }
  const record = value as Record<string, unknown>;
  return typeof record.code === 'string'
    && typeof record.message === 'string'
    && typeof record.traceId === 'string';
}

async function parseErrorResponse(response: Response): Promise<never> {
  let payload: unknown;
  try {
    payload = await response.json();
  } catch {
    payload = undefined;
  }
  if (isApiErrorPayload(payload)) {
    throw new ApiError(response.status, payload);
  }
  throw new ApiError(response.status, {
    code: 'HTTP_ERROR',
    message: '请求失败',
    traceId: response.headers.get('X-Trace-Id') ?? ''
  });
}

export async function apiRequest<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const method = options.method ?? 'GET';
  const headers: Record<string, string> = {
    Accept: 'application/json',
    ...csrfHeaders(method),
    ...options.headers
  };
  let body: BodyInit | undefined;
  if (options.body !== undefined) {
    headers['Content-Type'] = 'application/json';
    body = JSON.stringify(options.body);
  }

  let response: Response;
  try {
    response = await fetch(`${API_BASE_PATH}${path}`, {
      method,
      headers,
      body,
      credentials: 'include',
      signal: options.signal
    });
  } catch (error) {
    if (error instanceof Error && error.name === 'AbortError') {
      throw error;
    }
    throw new NetworkError();
  }

  if (!response.ok) {
    await parseErrorResponse(response);
  }

  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
}

/** 统一 multipart 上传入口（携带 Cookie 与 CSRF 双提交头）。 */
export async function apiUpload<T>(path: string, formData: FormData): Promise<T> {
  const headers: Record<string, string> = {
    Accept: 'application/json',
    ...csrfHeaders('POST')
  };
  let response: Response;
  try {
    response = await fetch(`${API_BASE_PATH}${path}`, {
      method: 'POST',
      headers,
      body: formData,
      credentials: 'include'
    });
  } catch {
    throw new NetworkError();
  }
  if (!response.ok) {
    await parseErrorResponse(response);
  }
  return (await response.json()) as T;
}
