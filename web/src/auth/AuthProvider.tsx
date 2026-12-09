import { useQueryClient } from '@tanstack/react-query';
import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react';
import { api } from '../api/client';
import { toSession } from '../api/http';
import { sessionStore } from '../api/session';
import type { Session } from '../api/types';

interface AuthContextValue {
  session: Session | null;
  isAuthenticated: boolean;
  isAdmin: boolean;
  isTrainer: boolean;
  login: (email: string, password: string) => Promise<Session>;
  register: (input: {
    email: string;
    password: string;
    fullName: string;
    phone?: string;
  }) => Promise<Session>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

/** Keeps the React tree in step with the stored session and clears cached data on sign-out. */
export function AuthProvider({ children }: { children: ReactNode }) {
  const [session, setSession] = useState<Session | null>(() => sessionStore.get());
  const queryClient = useQueryClient();

  useEffect(() => sessionStore.subscribe(setSession), []);

  const login = useCallback(async (email: string, password: string) => {
    const body = await api.auth.login(email, password);
    const next = toSession(body);
    sessionStore.set(next);
    return next;
  }, []);

  const register = useCallback(
    async (input: { email: string; password: string; fullName: string; phone?: string }) => {
      const body = await api.auth.register(input);
      const next = toSession(body);
      sessionStore.set(next);
      return next;
    },
    [],
  );

  const logout = useCallback(async () => {
    try {
      if (sessionStore.get()) await api.auth.logout();
    } catch {
      // Signing out locally still has to work when the server call fails.
    } finally {
      sessionStore.set(null);
      queryClient.clear();
    }
  }, [queryClient]);

  const value = useMemo<AuthContextValue>(
    () => ({
      session,
      isAuthenticated: session !== null,
      isAdmin: session?.role === 'ADMIN',
      isTrainer: session?.role === 'TRAINER',
      login,
      register,
      logout,
    }),
    [session, login, register, logout],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) throw new Error('useAuth must be used inside AuthProvider');
  return context;
}
