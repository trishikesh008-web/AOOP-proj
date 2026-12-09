import { sessionStore } from './session';
import type { Session } from './types';

/** Error raised for any non-2xx response; carries the API error code and field errors. */
export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly fieldErrors: { field: string; message: string }[];
  readonly traceId?: string;

  constructor(
    message: string,
    status: number,
    code: string,
    fieldErrors: { field: string; message: string }[] = [],
    traceId?: string,
  ) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.fieldErrors = fieldErrors;
    this.traceId = traceId;
  }

  /** True when the request failed because the caller is not signed in any more. */
  get isAuthError(): boolean {
    return this.status === 401;
  }
}

type Json = Record<string, unknown>;

function isObject(value: unknown): value is Json {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

/**
 * The API serialises typed ids as `{"value": "..."}` and {@code Money} as
 * `{"amount": .., "currency": "INR", "zero": .., "positive": ..}`. This makes both plain so the
 * components never have to know about the server's wire format.
 */
export function normalise(value: unknown): unknown {
  if (Array.isArray(value)) return value.map(normalise);
  if (!isObject(value)) return value;

  const keys = Object.keys(value);
  if (keys.length === 1 && keys[0] === 'value') return value.value;

  if (typeof value.amount === 'string' || typeof value.amount === 'number') {
    if (typeof value.currency === 'string') {
      return { amount: Number(value.amount), currency: value.currency };
    }
  }

  const result: Json = {};
  for (const key of keys) {
    result[key] = normalise(value[key]);
  }
  return result;
}

let refreshInFlight: Promise<boolean> | null = null;

async function refreshSession(): Promise<boolean> {
  const session = sessionStore.get();
  if (!session) return false;

  if (!refreshInFlight) {
    refreshInFlight = (async () => {
      try {
        const response = await fetch('/api/auth/refresh', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ refreshToken: session.refreshToken }),
        });
        if (!response.ok) {
          sessionStore.set(null);
          return false;
        }
        const body = normalise(await response.json()) as Record<string, unknown>;
        const rotated = toSession(body);
        sessionStore.set(rotated);
        return true;
      } catch {
        sessionStore.set(null);
        return false;
      } finally {
        refreshInFlight = null;
      }
    })();
  }
  return refreshInFlight;
}

export function toSession(body: Record<string, unknown>): Session {
  const expiresIn = Number(body.expiresIn ?? 900);
  return {
    accessToken: String(body.accessToken),
    refreshToken: String(body.refreshToken),
    userId: String(body.userId),
    memberId: body.memberId ? String(body.memberId) : null,
    email: String(body.email ?? ''),
    fullName: String(body.fullName ?? ''),
    role: (body.role as Session['role']) ?? 'MEMBER',
    emailVerified: Boolean(body.emailVerified),
    verificationToken: body.verificationToken ? String(body.verificationToken) : undefined,
    expiresAt: Date.now() + expiresIn * 1000,
  };
}

interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'DELETE';
  body?: unknown;
  /** Extra headers, for example `Idempotency-Key`. */
  headers?: Record<string, string>;
  /** Skip the automatic refresh-and-retry (used by the auth calls themselves). */
  anonymous?: boolean;
  signal?: AbortSignal;
}

async function parseError(response: Response): Promise<ApiError> {
  let code = 'HTTP_' + response.status;
  let message = response.statusText || 'The request failed';
  let fieldErrors: { field: string; message: string }[] = [];
  let traceId: string | undefined;
  try {
    const body = (await response.json()) as Json;
    if (typeof body.code === 'string') code = body.code;
    if (typeof body.message === 'string') message = body.message;
    if (Array.isArray(body.fieldErrors)) {
      fieldErrors = (body.fieldErrors as { field?: string; message?: string }[]).map((entry) => ({
        field: String(entry.field ?? ''),
        message: String(entry.message ?? ''),
      }));
    }
    if (typeof body.traceId === 'string') traceId = body.traceId;
  } catch {
    // A non-JSON error body keeps the status text.
  }
  return new ApiError(message, response.status, code, fieldErrors, traceId);
}

/**
 * Calls the API. Adds the access token, retries once after a token refresh on 401 and converts
 * typed ids and money in the response.
 */
export async function apiFetch<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const send = async (): Promise<Response> => {
    const session = sessionStore.get();
    const headers: Record<string, string> = { Accept: 'application/json', ...options.headers };
    if (options.body !== undefined) headers['Content-Type'] = 'application/json';
    if (session && !options.anonymous) headers.Authorization = `Bearer ${session.accessToken}`;
    return fetch(path, {
      method: options.method ?? 'GET',
      headers,
      body: options.body === undefined ? undefined : JSON.stringify(options.body),
      signal: options.signal,
    });
  };

  let response = await send();

  if (response.status === 401 && !options.anonymous && sessionStore.get()) {
    const refreshed = await refreshSession();
    if (refreshed) response = await send();
  }

  if (!response.ok) throw await parseError(response);
  if (response.status === 204) return undefined as T;

  const text = await response.text();
  if (!text) return undefined as T;
  return normalise(JSON.parse(text)) as T;
}

/** Downloads a binary response (the PDF receipt) with the access token attached. */
export async function apiDownload(path: string, filename: string): Promise<void> {
  const session = sessionStore.get();
  const headers: Record<string, string> = {};
  if (session) headers.Authorization = `Bearer ${session.accessToken}`;
  const response = await fetch(path, { headers });
  if (!response.ok) throw await parseError(response);
  const blob = await response.blob();
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = filename;
  document.body.appendChild(anchor);
  anchor.click();
  anchor.remove();
  URL.revokeObjectURL(url);
}

/** Loads Razorpay checkout on demand. Only used when the API runs with the Razorpay gateway. */
export function loadRazorpayCheckout(): Promise<boolean> {
  return new Promise((resolve) => {
    if (window.Razorpay) {
      resolve(true);
      return;
    }
    const script = document.createElement('script');
    script.src = 'https://checkout.razorpay.com/v1/checkout.js';
    script.async = true;
    script.onload = () => resolve(true);
    script.onerror = () => resolve(false);
    document.body.appendChild(script);
  });
}

declare global {
  interface Window {
    Razorpay?: new (options: Record<string, unknown>) => { open: () => void };
  }
}
