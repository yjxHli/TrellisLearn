import { apiRequest } from '@/api/client';

export interface LoginRequest {
  username: string;
  password: string;
  totpCode?: string;
}

export interface LoginResponse {
  authenticated: boolean;
  username: string;
  csrfToken: string;
  expiresAt: string;
  totpEnabled: boolean;
}

export interface MeResponse {
  username: string;
  totpEnabled: boolean;
}

export function login(request: LoginRequest): Promise<LoginResponse> {
  return apiRequest<LoginResponse>('/auth/login', { method: 'POST', body: request });
}

export function fetchMe(): Promise<MeResponse> {
  return apiRequest<MeResponse>('/auth/me');
}

export function logout(): Promise<{ revoked: boolean }> {
  return apiRequest<{ revoked: boolean }>('/auth/logout', { method: 'POST', body: {} });
}
