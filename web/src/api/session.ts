import type { Session } from './types';

const STORAGE_KEY = 'slotsnap.session.v1';

type Listener = (session: Session | null) => void;

const listeners = new Set<Listener>();

function read(): Session | null {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Session;
    if (!parsed.accessToken || !parsed.refreshToken) return null;
    return parsed;
  } catch {
    return null;
  }
}

let current: Session | null = read();

/**
 * Holds the signed-in session. Tokens live in local storage so a page reload keeps the login;
 * every read goes through this module so the HTTP layer and the UI never disagree.
 */
export const sessionStore = {
  get(): Session | null {
    return current;
  },

  set(session: Session | null): void {
    current = session;
    try {
      if (session) {
        window.localStorage.setItem(STORAGE_KEY, JSON.stringify(session));
      } else {
        window.localStorage.removeItem(STORAGE_KEY);
      }
    } catch {
      // Storage can be full or blocked (private mode). The in-memory session still works.
    }
    listeners.forEach((listener) => listener(session));
  },

  subscribe(listener: Listener): () => void {
    listeners.add(listener);
    return () => listeners.delete(listener);
  },

  /** True when the access token is missing or expires in the next 30 seconds. */
  needsRefresh(): boolean {
    return current !== null && current.expiresAt - Date.now() < 30_000;
  },
};
