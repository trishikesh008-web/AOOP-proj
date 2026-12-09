import type { Money } from '../api/types';

/** Rupee amounts are shown in Indian digit grouping, e.g. ₹1,20,000. */
export function money(value: Money | number | undefined, options: { compact?: boolean } = {}): string {
  const amount = typeof value === 'number' ? value : (value?.amount ?? 0);
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: amount % 1 === 0 ? 0 : 2,
    notation: options.compact ? 'compact' : 'standard',
  }).format(amount);
}

const DEFAULT_ZONE = 'Asia/Kolkata';

export function formatTime(iso: string, timeZone = DEFAULT_ZONE): string {
  return new Intl.DateTimeFormat('en-IN', {
    hour: 'numeric',
    minute: '2-digit',
    hour12: true,
    timeZone,
  }).format(new Date(iso));
}

export function formatDate(iso: string, timeZone = DEFAULT_ZONE): string {
  return new Intl.DateTimeFormat('en-IN', {
    weekday: 'short',
    day: 'numeric',
    month: 'short',
    timeZone,
  }).format(new Date(iso));
}

export function formatLongDate(iso: string, timeZone = DEFAULT_ZONE): string {
  return new Intl.DateTimeFormat('en-IN', {
    weekday: 'long',
    day: 'numeric',
    month: 'long',
    year: 'numeric',
    timeZone,
  }).format(new Date(iso));
}

export function formatDateTime(iso: string, timeZone = DEFAULT_ZONE): string {
  return `${formatDate(iso, timeZone)} · ${formatTime(iso, timeZone)}`;
}

/** Calendar date in the given zone, as `YYYY-MM-DD` for date inputs. */
export function isoDate(date: Date, timeZone = DEFAULT_ZONE): string {
  return new Intl.DateTimeFormat('en-CA', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    timeZone,
  }).format(date);
}

export function addDays(date: string, days: number): string {
  const base = new Date(`${date}T12:00:00Z`);
  base.setUTCDate(base.getUTCDate() + days);
  return base.toISOString().slice(0, 10);
}

/** `HH:MM` that a date input understands, from `HH:MM` or `HH:MM:SS`. */
export function shortTime(value: string): string {
  return value.slice(0, 5);
}

export function minutesBetween(start: string, end: string): number {
  return Math.max(0, Math.round((new Date(end).getTime() - new Date(start).getTime()) / 60000));
}

/** "2m 05s" style countdown; returns null when the moment has passed. */
export function countdownLabel(target: string | undefined, now = Date.now()): string | null {
  if (!target) return null;
  const remaining = new Date(target).getTime() - now;
  if (remaining <= 0) return null;
  const minutes = Math.floor(remaining / 60000);
  const seconds = Math.floor((remaining % 60000) / 1000);
  if (minutes >= 60) {
    const hours = Math.floor(minutes / 60);
    return `${hours}h ${String(minutes % 60).padStart(2, '0')}m`;
  }
  return `${minutes}m ${String(seconds).padStart(2, '0')}s`;
}

export function remainingMs(target: string | undefined, now = Date.now()): number {
  if (!target) return 0;
  return Math.max(0, new Date(target).getTime() - now);
}

const SPORT_LABELS: Record<string, string> = {
  BADMINTON: 'Badminton',
  BASKETBALL: 'Basketball',
  CRICKET: 'Cricket',
  FOOTBALL: 'Football',
  GYM: 'Gym',
  SQUASH: 'Squash',
  SWIMMING: 'Swimming',
  TENNIS: 'Tennis',
  YOGA: 'Yoga',
};

export function sportLabel(sport: string): string {
  return SPORT_LABELS[sport] ?? humanise(sport);
}

export function humanise(value: string): string {
  return value
    .toLowerCase()
    .split('_')
    .map((word) => word.charAt(0).toUpperCase() + word.slice(1))
    .join(' ');
}

export function statusTone(status: string): 'ok' | 'warn' | 'bad' | 'muted' {
  switch (status) {
    case 'CONFIRMED':
    case 'COMPLETED':
    case 'ACTIVE':
    case 'PROMOTED':
      return 'ok';
    case 'PENDING_PAYMENT':
    case 'REQUESTED':
    case 'WAITING':
    case 'SCHEDULED':
      return 'warn';
    case 'CANCELLED':
    case 'EXPIRED':
    case 'FAILED':
      return 'bad';
    default:
      return 'muted';
  }
}

export function initials(name: string): string {
  return name
    .split(' ')
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0]?.toUpperCase() ?? '')
    .join('');
}
