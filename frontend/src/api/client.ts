import type { ApiProblem } from './types';

/**
 * Lightweight HTTP client.
 *
 * - Always sends cookies (credentials: include) so the session cookie travels.
 * - Obtains and echoes the CSRF token on unsafe methods (Spring Security's
 *   double-submit cookie strategy).
 * - Surfaces RFC 9457 Problem Details as a typed `ApiProblem` for callers.
 */

export class ApiError extends Error {
  readonly status: number;
  readonly problem: ApiProblem | null;

  constructor(message: string, status: number, problem: ApiProblem | null) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.problem = problem;
  }
}

function readCookie(name: string): string | null {
  const cookies = document.cookie ? document.cookie.split('; ') : [];
  for (const c of cookies) {
    const eq = c.indexOf('=');
    if (eq < 0) continue;
    const k = c.slice(0, eq);
    const v = decodeURIComponent(c.slice(eq + 1));
    if (k === name) return v;
  }
  return null;
}

function csrfHeaderFor(verb: string): Record<string, string> {
  if (verb === 'GET' || verb === 'HEAD' || verb === 'OPTIONS') return {};
  const token = readCookie('XSRF-TOKEN') ?? csrfToken;
  return token ? { 'X-XSRF-TOKEN': token } : {};
}

export interface RequestInit_ extends Omit<RequestInit, 'body'> {
  body?: unknown;
  query?: Record<string, string | number | boolean | null | undefined>;
}

const BASE = (import.meta.env.VITE_API_BASE_URL as string | undefined) ?? '';
let csrfToken: string | null = null;

function buildUrl(path: string, query?: RequestInit_['query']): string {
  const base = BASE + path;
  if (!query) return base;
  const params = new URLSearchParams();
  for (const [k, v] of Object.entries(query)) {
    if (v === undefined || v === null || v === '') continue;
    params.set(k, String(v));
  }
  const qs = params.toString();
  return qs ? `${base}?${qs}` : base;
}

export async function refreshCsrfToken(): Promise<void> {
  const res = await fetch(buildUrl('/api/auth/csrf'), {
    method: 'GET',
    credentials: 'include',
    headers: { Accept: 'application/json' }
  });
  if (!res.ok) throw new ApiError(`Unable to get CSRF token (status ${res.status})`, res.status, null);
  const payload = await res.json() as { token?: string };
  csrfToken = typeof payload.token === 'string' ? payload.token : null;
  if (!csrfToken) throw new ApiError('The server did not return a CSRF token.', res.status, null);
}

export async function api<T>(path: string, init: RequestInit_ = {}): Promise<T> {
  const verb = (init.method ?? 'GET').toUpperCase();
  if (verb !== 'GET' && verb !== 'HEAD' && verb !== 'OPTIONS'
    && !readCookie('XSRF-TOKEN') && !csrfToken) {
    await refreshCsrfToken();
  }
  const headers: Record<string, string> = {
    Accept: 'application/json',
    ...(init.body !== undefined ? { 'Content-Type': 'application/json' } : {}),
    ...csrfHeaderFor(verb),
    ...((init.headers as Record<string, string>) ?? {})
  };

  const res = await fetch(buildUrl(path, init.query), {
    method: verb,
    credentials: 'include',
    headers,
    body: init.body === undefined ? undefined : JSON.stringify(init.body)
  });

  if (res.status === 204) {
    return undefined as unknown as T;
  }

  const contentType = res.headers.get('content-type') ?? '';
  const isJson = contentType.includes('application/json') || contentType.includes('application/problem+json');
  const payload = isJson ? await res.json() : await res.text();

  if (!res.ok) {
    const problem: ApiProblem | null = isJson && typeof payload === 'object' ? payload : null;
    const message =
      problem?.detail ||
      (typeof payload === 'string' && payload) ||
      problem?.title ||
      `Request failed with status ${res.status}`;
    throw new ApiError(message, res.status, problem);
  }

  return payload as T;
}

export const apiGet   = <T,>(path: string, query?: RequestInit_['query']) => api<T>(path, { method: 'GET', query });
export const apiPost  = <T,>(path: string, body?: unknown, query?: RequestInit_['query']) => api<T>(path, { method: 'POST', body, query });
export const apiPut   = <T,>(path: string, body?: unknown, query?: RequestInit_['query']) => api<T>(path, { method: 'PUT', body, query });
export const apiDelete = <T,>(path: string) => api<T>(path, { method: 'DELETE' });

export { readCookie };
