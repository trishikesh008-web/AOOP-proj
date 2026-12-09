import { useState } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { useBookingMutations, useCourtDay, useFacilities } from '../api/hooks';
import type { Booking, SlotOption } from '../api/types';
import { useAuth } from '../auth/AuthProvider';
import { PaymentDialog } from '../components/PaymentDialog';
import { useStream } from '../realtime/StreamProvider';
import { addDays, formatLongDate, formatTime, isoDate, money, sportLabel } from '../lib/format';
import { Button, ButtonLink } from '../ui/Button';
import { PageHeader } from '../ui/PageHeader';
import { Badge } from '../ui/Badge';
import { EmptyState, ErrorState, LoadingPanel } from '../ui/States';
import { useToast } from '../ui/Toast';

const SLOT_LABEL: Record<string, string> = {
  FREE: 'Free',
  BOOKED: 'Booked',
  MAINTENANCE: 'Closed',
  PAST: 'Past',
};

/** Live slot grid for one court and one day, with a price preview and the booking action. */
export function CourtDayPage() {
  const { courtId } = useParams<{ courtId: string }>();
  const [params, setParams] = useSearchParams();
  const ourDate = params.get('date') ?? isoDate(new Date());
  const facilities = useFacilities('', '');
  const day = useCourtDay(courtId, ourDate);
  const stream = useStream();
  const toast = useToast();
  const navigate = useNavigate();
  const { isAuthenticated } = useAuth();
  const { bookCourt } = useBookingMutations();
  const [selected, setSelected] = useState<SlotOption | null>(null);
  const [pendingBooking, setPendingBooking] = useState<Booking | null>(null);
  const [payOpen, setPayOpen] = useState(false);

  const court = facilities.data
    ?.flatMap((facility) => facility.courts)
    .find((item) => item.id === courtId);

  const freeSlots = day.data?.slots.filter((slot) => slot.status === 'FREE') ?? [];

  function shiftDay(days: number) {
    setSelected(null);
    const next = new URLSearchParams(params);
    next.set('date', addDays(ourDate, days));
    setParams(next);
  }

  function choose(slot: SlotOption) {
    if (!courtId) return;
    if (!isAuthenticated) {
      const next = encodeURIComponent(`/courts/${courtId}?date=${ourDate}`);
      navigate(`/login?next=${next}`);
      return;
    }
    setSelected(slot);
  }

  function book() {
    if (!selected || !courtId) return;
    bookCourt.mutate(
      { courtId, start: selected.slot.start, end: selected.slot.end },
      {
        onSuccess: (booking) => {
          setSelected(null);
          if (booking.status === 'PENDING_PAYMENT') {
            setPendingBooking(booking);
            setPayOpen(true);
          } else {
            toast.show('Booking confirmed. It is in My bookings.', 'success');
            navigate('/bookings');
          }
        },
        onError: (error: Error) => toast.show(error.message, 'error'),
      },
    );
  }

  return (
    <div>
      <nav aria-label="Breadcrumb" className="mb-3 text-sm text-slate-500 dark:text-slate-400">
        <Link to="/" className="underline">
          Courts
        </Link>{' '}
        <span aria-hidden="true">/</span> {day.data?.courtName ?? court?.name ?? 'Court'}
      </nav>

      <PageHeader
        eyebrow={court ? `${sportLabel(court.sport)} · ${court.facilityName}` : undefined}
        title={day.data?.courtName ?? court?.name ?? 'Court availability'}
        description={
          court
            ? `Base price ${money(court.basePrice)} for 30 minutes. Your tier discount is already applied below.`
            : undefined
        }
        actions={
          <Badge tone={stream.state === 'live' ? 'ok' : 'muted'}>
            {stream.state === 'live' ? 'Live updates on' : 'Refreshes every 20 seconds'}
          </Badge>
        }
      />

      <div className="mb-5 flex flex-wrap items-center gap-2">
        <Button variant="secondary" size="sm" onClick={() => shiftDay(-1)}>
          ← Previous day
        </Button>
        <div>
          <label htmlFor="day" className="sr-only">
            Choose a date
          </label>
          <input
            id="day"
            type="date"
            className="field w-auto"
            value={ourDate}
            min={isoDate(new Date())}
            onChange={(event) => {
              setSelected(null);
              const next = new URLSearchParams(params);
              next.set('date', event.target.value);
              setParams(next);
            }}
          />
        </div>
        <Button variant="secondary" size="sm" onClick={() => shiftDay(1)}>
          Next day →
        </Button>
        <Button
          variant="ghost"
          size="sm"
          onClick={() => {
            const next = new URLSearchParams(params);
            next.set('date', isoDate(new Date()));
            setSelected(null);
            setParams(next);
          }}
        >
          Today
        </Button>
        <p className="ml-auto text-sm text-slate-600 dark:text-slate-300">
          {day.data ? `${freeSlots.length} free of ${day.data.slots.length} slots` : null}
        </p>
      </div>

      <div className="grid gap-6 lg:grid-cols-[1.6fr_1fr] lg:items-start">
        <section aria-labelledby="slots-heading" className="surface p-5">
          <h2 id="slots-heading" className="text-base font-semibold">
            {formatLongDate(`${ourDate}T12:00:00Z`)}
          </h2>
          <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
            Slots are 30 minutes in Asia/Kolkata time. Booked and past slots are not selectable.
          </p>

          {day.isPending && <div className="mt-4"><LoadingPanel lines={4} /></div>}
          {day.isError && (
            <div className="mt-4">
              <ErrorState
                message="Availability did not load."
                onRetry={() => void day.refetch()}
              />
            </div>
          )}
          {day.data && day.data.slots.length === 0 && (
            <div className="mt-4">
              <EmptyState title="This court has no slots on that day" icon="🗓" />
            </div>
          )}

          <ul className="mt-4 grid grid-cols-2 gap-2 sm:grid-cols-3 xl:grid-cols-4">
            {(day.data?.slots ?? []).map((slot) => {
              const free = slot.status === 'FREE';
              const isSelected = selected?.slot.start === slot.slot.start;
              return (
                <li key={slot.slot.start}>
                  <button
                    type="button"
                    disabled={!free}
                    aria-pressed={isSelected}
                    onClick={() => choose(slot)}
                    className={[
                      'w-full rounded-xl border px-2 py-2 text-left transition-colors',
                      isSelected
                        ? 'border-brand-600 bg-brand-50 ring-2 ring-brand-300 dark:bg-brand-500/15'
                        : free
                          ? 'border-slate-200 bg-white hover:border-brand-400 dark:border-slate-700 dark:bg-slate-900 dark:hover:border-brand-500'
                          : 'cursor-not-allowed border-dashed border-slate-200 bg-slate-50 text-slate-400 dark:border-slate-800 dark:bg-slate-900/50 dark:text-slate-500',
                    ].join(' ')}
                  >
                    <span className="block text-sm font-semibold">
                      {formatTime(slot.slot.start)}
                    </span>
                    <span className="block text-xs">
                      {free
                        ? slot.price
                          ? money(slot.price.finalAmount)
                          : court
                            ? money(court.basePrice)
                            : 'Free'
                        : SLOT_LABEL[slot.status]}
                    </span>
                  </button>
                </li>
              );
            })}
          </ul>
        </section>

        <aside aria-labelledby="summary-heading" className="surface p-5 lg:sticky lg:top-20">
          <h2 id="summary-heading" className="text-base font-semibold">
            Your slot
          </h2>

          {!selected && (
            <p className="mt-2 text-sm text-slate-600 dark:text-slate-300">
              Choose a free slot to see the price breakdown. A slot is held for 10 minutes while you
              pay.
            </p>
          )}

          {selected && (
            <div className="mt-3 space-y-4">
              <div>
                <p className="text-lg font-bold">
                  {formatTime(selected.slot.start)} – {formatTime(selected.slot.end)}
                </p>
                <p className="text-sm text-slate-600 dark:text-slate-300">
                  {formatLongDate(selected.slot.start)}
                </p>
              </div>

              {selected.price ? (
                <dl className="space-y-1.5 text-sm">
                  <div className="flex justify-between">
                    <dt className="text-slate-600 dark:text-slate-300">Base price</dt>
                    <dd>{money(selected.price.baseAmount)}</dd>
                  </div>
                  <div className="flex justify-between">
                    <dt className="text-slate-600 dark:text-slate-300">
                      {selected.price.ruleName} ×{selected.price.multiplier}
                    </dt>
                    <dd>{money(selected.price.afterMultiplier)}</dd>
                  </div>
                  <div className="flex justify-between">
                    <dt className="text-slate-600 dark:text-slate-300">
                      {selected.price.tier} discount ({selected.price.discountPercent}%)
                    </dt>
                    <dd>−{money(selected.price.discountAmount)}</dd>
                  </div>
                  <div className="flex justify-between border-t border-slate-200 pt-2 text-base font-bold dark:border-slate-800">
                    <dt>Total</dt>
                    <dd>{money(selected.price.finalAmount)}</dd>
                  </div>
                </dl>
              ) : (
                <div className="space-y-1 text-sm">
                  <div className="flex justify-between">
                    <span className="text-slate-600 dark:text-slate-300">Base price</span>
                    <span>{court ? money(court.basePrice) : '—'}</span>
                  </div>
                  <p className="text-xs text-slate-500 dark:text-slate-400">
                    {isAuthenticated
                      ? 'Your tier discount appears here once you have a membership.'
                      : 'Sign in to see your member price.'}
                  </p>
                </div>
              )}

              {selected.price && (
                <p className="rounded-lg bg-slate-100 px-3 py-2 text-xs text-slate-600 dark:bg-slate-800 dark:text-slate-300">
                  {selected.price.explanation}
                </p>
              )}

              <Button className="w-full" loading={bookCourt.isPending} onClick={book}>
                {isAuthenticated ? 'Book this slot' : 'Sign in to book'}
              </Button>
              <ButtonLink to="/" variant="ghost" size="sm" className="w-full">
                Choose another court
              </ButtonLink>
            </div>
          )}
        </aside>
      </div>

      <PaymentDialog booking={pendingBooking} open={payOpen} onClose={() => setPayOpen(false)} />
    </div>
  );
}
