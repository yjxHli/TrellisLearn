import { afterEach, describe, expect, it, vi } from 'vitest';
import { ApiError, NetworkError, apiRequest } from './client';

describe('统一 API Client（T006）', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('成功响应返回解析后的响应体', async () => {
    const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify({ status: 'ok' }), {
      status: 200,
      headers: { 'Content-Type': 'application/json' }
    }));
    vi.stubGlobal('fetch', fetchMock);

    const data = await apiRequest<{ status: string }>('/health');

    expect(data).toEqual({ status: 'ok' });
    expect(fetchMock).toHaveBeenCalledWith('/api/v1/health', expect.objectContaining({ method: 'GET' }));
  });

  it('HTTP 错误归一化为统一 ApiError 结构', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify({
      code: 'CONFLICT',
      message: '状态冲突',
      traceId: 'trace-001'
    }), { status: 409, headers: { 'Content-Type': 'application/json' } })));

    await expect(apiRequest('/deps')).rejects.toMatchObject({
      name: 'ApiError',
      status: 409,
      code: 'CONFLICT',
      message: '状态冲突',
      traceId: 'trace-001'
    });
  });

  it('非统一错误响应降级为 HTTP_ERROR 并保留状态码', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('bad gateway', {
      status: 502,
      headers: { 'X-Trace-Id': 'trace-502' }
    })));

    let caught: unknown;
    try {
      await apiRequest('/deps');
    } catch (error) {
      caught = error;
    }
    expect(caught).toBeInstanceOf(ApiError);
    expect((caught as ApiError).status).toBe(502);
    expect((caught as ApiError).code).toBe('HTTP_ERROR');
    expect((caught as ApiError).traceId).toBe('trace-502');
  });

  it('网络失败归一化为 NetworkError', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')));

    await expect(apiRequest('/health')).rejects.toBeInstanceOf(NetworkError);
  });
});
