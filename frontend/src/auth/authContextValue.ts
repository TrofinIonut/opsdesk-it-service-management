import { createContext } from 'react';
import type { UserDetail } from '../api/types';

export interface AuthState {
  user: UserDetail | null;
  loading: boolean;
  refresh: () => Promise<void>;
  login: (email: string, password: string) => Promise<void>;
  logout: () => Promise<void>;
}

export const AuthContext = createContext<AuthState | undefined>(undefined);
