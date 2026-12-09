import type { PeakHourCell } from '../api/types';
import { money } from '../lib/format';

interface BarPoint {
  label: string;
  value: number;
  detail?: string;
}

/**
 * Small column chart drawn with divs, so it scales with the container and needs no chart library.
 * A visually hidden table gives the same numbers to screen readers.
 */
export function BarChart({
  data,
  caption,
  format = (value) => money(value),
}: {
  data: BarPoint[];
  caption: string;
  format?: (value: number) => string;
}) {
  const max = Math.max(1, ...data.map((point) => point.value));

  return (
    <figure className="m-0">
      <div className="flex h-40 items-end gap-1.5" role="img" aria-label={caption}>
        {data.map((point) => {
          const height = Math.round((point.value / max) * 100);
          return (
            <div key={point.label} className="group flex flex-1 flex-col items-center gap-1">
              <span className="text-[10px] font-medium text-slate-500 opacity-0 transition-opacity group-hover:opacity-100 dark:text-slate-400">
                {format(point.value)}
              </span>
              <div
                className="w-full rounded-t bg-brand-500/80 transition-colors group-hover:bg-brand-600 dark:bg-brand-400/80"
                style={{ height: `${Math.max(height, 2)}%` }}
                title={`${point.label}: ${format(point.value)}`}
              />
              <span className="max-w-full truncate text-[10px] text-slate-500 dark:text-slate-400">
                {point.label}
              </span>
            </div>
          );
        })}
      </div>
      <table className="sr-only">
        <caption>{caption}</caption>
        <thead>
          <tr>
            <th scope="col">Period</th>
            <th scope="col">Value</th>
          </tr>
        </thead>
        <tbody>
          {data.map((point) => (
            <tr key={point.label}>
              <th scope="row">{point.label}</th>
              <td>{format(point.value)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </figure>
  );
}

const DAYS = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];

/** Weekday by hour heat map of booking counts. */
export function Heatmap({ cells }: { cells: PeakHourCell[] }) {
  const byKey = new Map<string, number>();
  let max = 1;
  cells.forEach((cell) => {
    byKey.set(`${cell.dayOfWeek}-${cell.hour}`, cell.bookings);
    max = Math.max(max, cell.bookings);
  });

  const hours = Array.from({ length: 24 }, (_, hour) => hour);

  return (
    <figure className="m-0 overflow-x-auto">
      <div role="img" aria-label="Bookings by weekday and hour">
        <div className="min-w-[520px]">
          <div className="mb-1 flex gap-1 pl-9">
            {hours.map((hour) => (
              <span
                key={hour}
                className="flex-1 text-center text-[9px] text-slate-400 dark:text-slate-500"
              >
                {hour % 4 === 0 ? hour : ''}
              </span>
            ))}
          </div>
          {DAYS.map((day, index) => (
            <div key={day} className="mb-1 flex items-center gap-1">
              <span className="w-8 text-[10px] font-semibold text-slate-500 dark:text-slate-400">
                {day}
              </span>
              {hours.map((hour) => {
                const bookings = byKey.get(`${index + 1}-${hour}`) ?? 0;
                const intensity = bookings / max;
                return (
                  <span
                    key={hour}
                    title={`${day} ${hour}:00 — ${bookings} booking${bookings === 1 ? '' : 's'}`}
                    className="h-4 flex-1 rounded-sm"
                    style={{
                      backgroundColor:
                        bookings === 0
                          ? 'rgba(148,163,184,0.18)'
                          : `rgba(58,104,240,${0.2 + intensity * 0.8})`,
                    }}
                  />
                );
              })}
            </div>
          ))}
        </div>
      </div>
      <figcaption className="mt-2 text-xs text-slate-500 dark:text-slate-400">
        Darker cells mean more bookings. Hours are facility local time (Asia/Kolkata).
      </figcaption>
    </figure>
  );
}

export function MeterBar({
  value,
  label,
  tone = 'brand',
}: {
  value: number;
  label: string;
  tone?: 'brand' | 'ok' | 'warn';
}) {
  const clamped = Math.max(0, Math.min(100, value));
  const colour =
    tone === 'ok' ? 'bg-court-500' : tone === 'warn' ? 'bg-amber-500' : 'bg-brand-500';
  return (
    <div>
      <div className="mb-1 flex justify-between text-xs text-slate-600 dark:text-slate-300">
        <span className="truncate">{label}</span>
        <span className="font-semibold tabular-nums">{clamped.toFixed(1)}%</span>
      </div>
      <div
        className="h-2 w-full overflow-hidden rounded-full bg-slate-200 dark:bg-slate-800"
        role="progressbar"
        aria-valuenow={Math.round(clamped)}
        aria-valuemin={0}
        aria-valuemax={100}
        aria-label={label}
      >
        <div className={`h-full rounded-full ${colour}`} style={{ width: `${clamped}%` }} />
      </div>
    </div>
  );
}
