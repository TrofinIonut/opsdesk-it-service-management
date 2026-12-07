import { useEffect, useState, type ReactNode } from 'react';
import { apiGet, apiPost, refreshCsrfToken } from '../api/client';
import type { UserDetail } from '../api/types';
import { AuthContext } from './authContextValue';

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<UserDetail | null>(null);
  const [loading, setLoading] = useState(true);

  async function refresh() {
    try {
      const me = await apiGet<UserDetail>('/api/auth/me');
      setUser(me);
    } catch {
      setUser(null);
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => { void refresh(); }, []);

  async function login(email: string, password: string) {
    await apiPost<UserDetail>('/api/auth/login', { email, password });
    await refreshCsrfToken();
    await refresh();
  }

  async function logout() {
    try {
      await apiPost('/api/auth/logout', {});
      await refreshCsrfToken();
    } finally {
      setUser(null);
    }
  }

  return (
    <AuthContext.Provider value={{ user, loading, refresh, login, logout }}>
      {children}
    </AuthContext.Provider>
  );
}
