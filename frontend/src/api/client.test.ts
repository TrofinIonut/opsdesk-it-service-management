import { afterEach, describe, expect, it, vi } from 'vitest';
import { ApiError, apiGet, apiPost } from './client';

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), {
  status,
  headers: { 'Content-Type': 'application/json' }
});

describe('API client', () => {
  afterEach(() => {
    document.cookie = 'XSRF-TOKEN=; Max-Age=0; path=/';
    vi.unstubAllGlobals();
  });

  it('fetches a CSRF token before an unsafe request and sends it in the configured header', async () => {
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(json({ token: 'issued-token', headerName: 'X-XSRF-TOKEN' }))
      .mockResolvedValueOnce(json({ id: 8 }));
    vi.stubGlobal('fetch', fetchMock);

    await expect(apiPost<{ id: number }>('/api/assets', { name: 'Laptop' })).resolves.toEqual({ id: 8 });

    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(fetchMock.mock.calls[0][0]).toBe('/api/auth/csrf');
    const write = fetchMock.mock.calls[1][1] as RequestInit;
    expect(write.credentials).toBe('include');
    expect(new Headers(write.headers).get('X-XSRF-TOKEN')).toBe('issued-token');
    expect(write.body).toBe(JSON.stringify({ name: 'Laptop' }));
  });

  it('includes cookies on safe requests without fetching a CSRF token', async () => {
    const fetchMock = vi.fn().mockResolvedValue(json({ content: [] }));
    vi.stubGlobal('fetch', fetchMock);

    await expect(apiGet<{ content: unknown[] }>('/api/tickets')).resolves.toEqual({ content: [] });
    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect((fetchMock.mock.calls[0][1] as RequestInit).credentials).toBe('include');
  });

  it('turns RFC problem details into ApiError', async () => {
    const fetchMock = vi.fn().mockResolvedValue(json({
      title: 'Bad request', detail: 'The ticket title is required.'
    }, 400));
    vi.stubGlobal('fetch', fetchMock);

    await expect(apiGet('/api/tickets')).rejects.toMatchObject({
      name: 'ApiError', status: 400, message: 'The ticket title is required.'
    } satisfies Partial<ApiError>);
  });
});
