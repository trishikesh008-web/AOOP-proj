import { useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useBookingMutations, useClasses, useFacilities, useSports, useWaitlists } from '../api/hooks';
import type { Booking } from '../api/types';
import { useAuth } from '../auth/AuthProvider';
import { PaymentDialog } from '../components/PaymentDialog';
import { addDays, formatDateTime, formatTime, isoDate, money, sportLabel } from '../lib/format';
import { Badge } from '../ui/Badge';
import { Button } from '../ui/Button';
import { Checkbox, SelectInput } from '../ui/Field';
import { PageHeader } from '../ui/PageHeader';
import { EmptyState, ErrorState, LoadingPanel } from '../ui/States';
import { useToast } from '../ui/Toast';

/** Class calendar with seat counts, joining and the waitlist hand-off. */
export function ClassesPage() {
  const [sport, setSport] = useState('');
  const [facilityId, setFacilityId] = useState('');
  const [availableOnly, setAvailableOnly] = useState(false);
  const sports = useSports();
  const facilities = useFacilities('', '');
  const { isAuthenticated } = useAuth();
  const navigate = useNavigate();
  const toast = useToast();
  const today = isoDate(new Date());
  const classes = useClasses({
    from: today,
    to: addDays(today, 7),
    sport: sport || undefined,
    facilityId: facilityId || undefined,
    availableOnly,
  });
  const waitlists = useWaitlists(isAuthenticated);
  const { joinClass } = useBookingMutations();
  const [pendingBooking, setPendingBooking] = useState<Booking | null>(null);
  const [payOpen, setPayOpen] = useState(false);

  const waitingByClass = useMemo(() => {
    const map = new Map<string, number>();
    (waitlists.data ?? []).forEach((entry) => map.set(entry.classId, entry.position));
    return map;
  }, [waitlists.data]);

  const facilityOptions = [
    { value: '', label: 'All facilities' },
    ...(facilities.data ?? []).map((facility) => ({ value: facility.id, label: facility.name })),
  ];

  function join(classId: string) {
    if (!isAuthenticated) {
      navigate(`/login?next=${encodeURIComponent('/classes')}`);
      return;
    }
    joinClass.mutate(classId, {
      onSuccess: (result) => {
        toast.show(result.message, result.waitlisted ? 'info' : 'success');
        if (result.booking && result.booking.status === 'PENDING_PAYMENT') {
          setPendingBooking(result.booking);
          setPayOpen(true);
        }
      },
      onError: (error: Error) => toast.show(error.message, 'error'),
    });
  }

  return (
    <div>
      <PageHeader
        title="Classes"
        description="Group sessions in the next 7 days. A free class credit is used automatically when you have one."
      />

      <div className="surface mb-5 grid gap-4 p-4 sm:grid-cols-3">
        <div>
          <span className="label" id="class-sport-label">
            Sport
          </span>
          <div className="flex flex-wrap gap-2" role="group" aria-labelledby="class-sport-label">
            <button
              type="button"
              aria-pressed={sport === ''}
              onClick={() => setSport('')}
              className={`rounded-full px-3 py-1 text-sm font-medium ring-1 ring-inset ${
                sport === ''
                  ? 'bg-brand-600 text-white ring-brand-600'
                  : 'bg-white text-slate-700 ring-slate-300 dark:bg-slate-900 dark:text-slate-200 dark:ring-slate-700'
              }`}
            >
              All
            </button>
            {(sports.data ?? []).map((option) => (
              <button
                key={option}
                type="button"
                aria-pressed={sport === option}
                onClick={() => setSport(option)}
                className={`rounded-full px-3 py-1 text-sm font-medium ring-1 ring-inset ${
                  sport === option
                    ? 'bg-brand-600 text-white ring-brand-600'
                    : 'bg-white text-slate-700 ring-slate-300 dark:bg-slate-900 dark:text-slate-200 dark:ring-slate-700'
                }`}
              >
                {sportLabel(option)}
              </button>
            ))}
          </div>
        </div>
        <SelectInput
          label="Facility"
          options={facilityOptions}
          value={facilityId}
          onChange={(event) => setFacilityId(event.target.value)}
        />
        <div className="flex items-end pb-1">
          <Checkbox
            label="Only classes with free seats"
            checked={availableOnly}
            onChange={setAvailableOnly}
          />
        </div>
      </div>

      {classes.isPending && <LoadingPanel lines={4} />}
      {classes.isError && (
        <ErrorState message="The class list did not load." onRetry={() => void classes.refetch()} />
      )}
      {classes.data && classes.data.length === 0 && (
        <EmptyState
          title="No classes match these filters"
          description="Classes run every day. Clear the filters to see them all."
          action={
            <Button
              variant="secondary"
              size="sm"
              onClick={() => {
                setSport('');
                setFacilityId('');
                setAvailableOnly(false);
              }}
            >
              Clear filters
            </Button>
          }
        />
      )}

      <ul className="space-y-3">
        {(classes.data ?? []).map((session) => {
          const seatsLeft = Math.max(0, session.capacity - session.seatsTaken);
          const waitingPosition = waitingByClass.get(session.id);
          const full = seatsLeft === 0;
          return (
            <li key={session.id} className="surface flex flex-col gap-4 p-5 sm:flex-row sm:items-center">
              <div className="flex-1">
                <div className="flex flex-wrap items-center gap-2">
                  <Badge tone="brand">{sportLabel(session.sport)}</Badge>
                  <Badge tone={full ? 'warn' : 'ok'}>
                    {full ? 'Full' : `${seatsLeft} of ${session.capacity} seats free`}
                  </Badge>
                  {waitingPosition !== undefined && (
                    <Badge tone="warn">You are #{waitingPosition} on the waitlist</Badge>
                  )}
                </div>
                <h2 className="mt-2 text-lg font-semibold">{session.title}</h2>
                <p className="text-sm text-slate-600 dark:text-slate-300">
                  {formatDateTime(session.startsAt, session.zone)} ·{' '}
                  {formatTime(session.endsAt, session.zone)}
                </p>
                <p className="text-sm text-slate-500 dark:text-slate-400">
                  {session.facilityName} · with {session.trainerName}
                </p>
              </div>
              <div className="flex items-center gap-3 sm:flex-col sm:items-end">
                <p className="text-lg font-bold">{money(session.basePrice)}</p>
                {waitingPosition !== undefined ? (
                  <Link
                    to="/waitlist"
                    className="rounded-xl border border-slate-300 px-3 py-2 text-sm font-semibold hover:bg-slate-100 dark:border-slate-700 dark:hover:bg-slate-800"
                  >
                    Watch waitlist
                  </Link>
                ) : (
                  <Button loading={joinClass.isPending} onClick={() => join(session.id)}>
                    {full ? 'Join waitlist' : 'Join class'}
                  </Button>
                )}
              </div>
            </li>
          );
        })}
      </ul>

      <PaymentDialog booking={pendingBooking} open={payOpen} onClose={() => setPayOpen(false)} />
    </div>
  );
}
