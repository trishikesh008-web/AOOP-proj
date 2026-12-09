import { useQueryClient } from '@tanstack/react-query';
import { createContext, useContext, useEffect, useRef, useState, type ReactNode } from 'react';
import { keys, invalidateBookingData } from '../api/hooks';
import { sessionStore } from '../api/session';
import { useAuth } from '../auth/AuthProvider';
import { useToast } from '../ui/Toast';

type StreamState = 'offline' | 'connecting' | 'live';

interface StreamContextValue {
  state: StreamState;
  lastEventAt: string | null;
}

const StreamContext = createContext<StreamContextValue>({ state: 'offline', lastEventAt: null });

/** Event names the server sends. Availability events are global; the rest are personal. */
const EVENT_NAMES = [
  'connected',
  'seat.released',
  'slot.released',
  'class.cancelled',
  'booking.requested',
  'booking.confirmed',
  'booking.cancelled',
  'booking.expired',
  'waitlist.joined',
  'waitlist.promoted',
  'waitlist.left',
] as const;

const MESSAGES: Partial<Record<(typeof EVENT_NAMES)[number], string>> = {
  'class.cancelled': 'A class was cancelled. The class list is up to date.',
  'booking.confirmed': 'Your booking is confirmed.',
  'booking.expired': 'A payment hold expired and the slot is free again.',
  'waitlist.promoted': 'A seat opened up. You moved up the waitlist.',
  'waitlist.joined': 'You are on the waitlist. We will tell you when a seat opens.',
};

/**
 * Keeps one Server-Sent Events connection open per signed-in user and refreshes the data every
 * event touches. Reconnects with the latest token when the old one is replaced.
 */
export function StreamProvider({ children }: { children: ReactNode }) {
  const { session } = useAuth();
  const client = useQueryClient();
  const toast = useToast();
  const [state, setState] = useState<StreamState>('offline');
  const [lastEventAt, setLastEventAt] = useState<string | null>(null);
  const retry = useRef<number | null>(null);

  const accessToken = session?.accessToken ?? null;
  const signedIn = session !== null;

  useEffect(() => {
    if (!signedIn || !accessToken) {
      setState('offline');
      return;
    }

    let source: EventSource | null = null;
    let closed = false;

    const connect = () => {
      const current = sessionStore.get();
      if (!current) return;
      setState('connecting');
      source = new EventSource(`/api/stream?token=${encodeURIComponent(current.accessToken)}`);

      const handle = (event: MessageEvent<string>) => {
        setLastEventAt(new Date().toISOString());
        if (event.type === 'connected') {
          setState('live');
          return;
        }
        invalidateBookingData(client);
        void client.invalidateQueries({ queryKey: keys.inbox });
        void client.invalidateQueries({ queryKey: keys.adminDashboard });
        const message = MESSAGES[event.type as (typeof EVENT_NAMES)[number]];
        if (message) toast.show(message, 'info');
      };

      EVENT_NAMES.forEach((name) => source?.addEventListener(name, handle as EventListener));

      source.onerror = () => {
        setState('connecting');
        source?.close();
        if (closed) return;
        // The token may have rotated; retry with whatever is stored now.
        retry.current = window.setTimeout(connect, 5000);
      };
    };

    connect();

    return () => {
      closed = true;
      if (retry.current) window.clearTimeout(retry.current);
      source?.close();
      setState('offline');
    };
  }, [accessToken, signedIn, client, toast]);

  return (
    <StreamContext.Provider value={{ state, lastEventAt }}>{children}</StreamContext.Provider>
  );
}

export function useStream(): StreamContextValue {
  return useContext(StreamContext);
}
