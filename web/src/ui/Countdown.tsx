import { useEffect, useState } from 'react';
import { countdownLabel, remainingMs } from '../lib/format';

/**
 * Counts down to an ISO instant. It ticks once a second and shows the expired text at zero.
 * The label is not a live region on purpose: announcing every second would flood a screen reader.
 */
export function Countdown({
  to,
  prefix = 'Time left',
  expired = 'Time is up',
  size = 'sm',
}: {
  to?: string;
  prefix?: string;
  expired?: string;
  size?: 'sm' | 'lg';
}) {
  const [now, setNow] = useState(() => Date.now());

  useEffect(() => {
    if (!to) return;
    const timer = window.setInterval(() => setNow(Date.now()), 1000);
    return () => window.clearInterval(timer);
  }, [to]);

  if (!to) return null;

  const label = countdownLabel(to, now);
  const urgent = remainingMs(to, now) < 120_000;

  return (
    <span
      className={[
        'inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 font-semibold tabular-nums ring-1 ring-inset',
        size === 'lg' ? 'text-sm' : 'text-xs',
        label
          ? urgent
            ? 'bg-rose-50 text-rose-800 ring-rose-600/20 dark:bg-rose-500/10 dark:text-rose-300 dark:ring-rose-400/30'
            : 'bg-brand-50 text-brand-800 ring-brand-600/20 dark:bg-brand-500/10 dark:text-brand-200 dark:ring-brand-400/30'
          : 'bg-slate-100 text-slate-600 ring-slate-500/20 dark:bg-slate-800 dark:text-slate-300',
      ].join(' ')}
    >
      <span aria-hidden="true">⏱</span>
      {label ? `${prefix} ${label}` : expired}
    </span>
  );
}
