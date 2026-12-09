import { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { useFacilities, useSports } from '../api/hooks';
import { isoDate, money, shortTime, sportLabel } from '../lib/format';
import { PageHeader } from '../ui/PageHeader';
import { EmptyState, ErrorState, LoadingPanel } from '../ui/States';
import { TextInput } from '../ui/Field';

/** Public catalogue: facilities with their courts, filterable by sport and name. */
export function CataloguePage() {
  const [sport, setSport] = useState('');
  const [query, setQuery] = useState('');
  const sports = useSports();
  const facilities = useFacilities(sport, query);
  const today = isoDate(new Date());

  const totals = useMemo(() => {
    const list = facilities.data ?? [];
    const courts = list.reduce((sum, facility) => sum + facility.courts.length, 0);
    return { facilities: list.length, courts };
  }, [facilities.data]);

  return (
    <div>
      <section className="mb-8 overflow-hidden rounded-3xl bg-brand-700 px-6 py-10 text-white sm:px-10">
        <p className="text-xs font-semibold uppercase tracking-[0.2em] text-brand-200">
          Bengaluru · courts, classes and coaches
        </p>
        <h1 className="mt-2 max-w-2xl text-3xl font-black leading-tight sm:text-4xl">
          Find a free slot, hold it for 10 minutes, pay online.
        </h1>
        <p className="mt-3 max-w-2xl text-sm text-brand-100">
          Availability updates live. If a class is full, join the waitlist and watch your position
          move.
        </p>
        <div className="mt-6 flex flex-wrap gap-2">
          <Link
            to="/classes"
            className="rounded-xl bg-white px-4 py-2 text-sm font-semibold text-brand-800 hover:bg-brand-50"
          >
            Browse classes
          </Link>
          <Link
            to="/membership"
            className="rounded-xl border border-white/40 px-4 py-2 text-sm font-semibold text-white hover:bg-white/10"
          >
            Compare memberships
          </Link>
        </div>
      </section>

      <PageHeader
        title="Courts"
        description={`${totals.courts} courts at ${totals.facilities} facilities. Pick a court to see today's slots.`}
      />

      <div className="mb-6 grid gap-3 sm:grid-cols-[1fr_auto] sm:items-end">
        <TextInput
          label="Search facility or court"
          placeholder="Turf, Arena, Koramangala…"
          value={query}
          onChange={(event) => setQuery(event.target.value)}
          type="search"
        />
        <div>
          <span className="label" id="sport-filter-label">
            Sport
          </span>
          <div className="flex flex-wrap gap-2" role="group" aria-labelledby="sport-filter-label">
            <button
              type="button"
              onClick={() => setSport('')}
              aria-pressed={sport === ''}
              className={`rounded-full px-3 py-1.5 text-sm font-medium ring-1 ring-inset ${
                sport === ''
                  ? 'bg-brand-600 text-white ring-brand-600'
                  : 'bg-white text-slate-700 ring-slate-300 hover:bg-slate-100 dark:bg-slate-900 dark:text-slate-200 dark:ring-slate-700'
              }`}
            >
              All sports
            </button>
            {(sports.data ?? []).map((option) => (
              <button
                key={option}
                type="button"
                onClick={() => setSport(option)}
                aria-pressed={sport === option}
                className={`rounded-full px-3 py-1.5 text-sm font-medium ring-1 ring-inset ${
                  sport === option
                    ? 'bg-brand-600 text-white ring-brand-600'
                    : 'bg-white text-slate-700 ring-slate-300 hover:bg-slate-100 dark:bg-slate-900 dark:text-slate-200 dark:ring-slate-700'
                }`}
              >
                {sportLabel(option)}
              </button>
            ))}
          </div>
        </div>
      </div>

      {facilities.isPending && <LoadingPanel lines={3} />}
      {facilities.isError && (
        <ErrorState
          message="The catalogue did not load."
          onRetry={() => void facilities.refetch()}
        />
      )}
      {facilities.data && facilities.data.length === 0 && (
        <EmptyState
          title="No courts match your filters"
          description="Try another sport or clear the search box."
          action={
            <button
              type="button"
              className="text-sm font-semibold text-brand-600 underline"
              onClick={() => {
                setSport('');
                setQuery('');
              }}
            >
              Clear filters
            </button>
          }
        />
      )}

      <div className="space-y-6">
        {(facilities.data ?? []).map((facility) => (
          <section key={facility.id} className="surface p-5">
            <div className="flex flex-wrap items-baseline justify-between gap-2">
              <div>
                <h2 className="text-lg font-bold">{facility.name}</h2>
                <p className="text-sm text-slate-600 dark:text-slate-300">
                  {facility.address}, {facility.city}
                </p>
              </div>
              <p className="text-xs text-slate-500 dark:text-slate-400">
                Open {shortTime(facility.opensAt)}–{shortTime(facility.closesAt)} ·{' '}
                {facility.timezone}
              </p>
            </div>

            <ul className="mt-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
              {facility.courts.map((court) => (
                <li key={court.id}>
                  <Link
                    to={`/courts/${court.id}?date=${today}`}
                    className="flex h-full flex-col justify-between rounded-xl border border-slate-200 p-4 transition-colors hover:border-brand-400 hover:bg-brand-50/60 dark:border-slate-700 dark:hover:border-brand-500 dark:hover:bg-brand-500/10"
                  >
                    <div>
                      <span className="text-xs font-semibold uppercase tracking-wide text-brand-600 dark:text-brand-300">
                        {sportLabel(court.sport)}
                      </span>
                      <p className="text-base font-semibold">{court.name}</p>
                    </div>
                    <p className="mt-3 text-sm text-slate-600 dark:text-slate-300">
                      From <span className="font-semibold">{money(court.basePrice)}</span> per 30 min
                    </p>
                  </Link>
                </li>
              ))}
            </ul>
          </section>
        ))}
      </div>
    </div>
  );
}
