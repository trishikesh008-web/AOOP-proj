import { useBookingMutations, useWaitlists } from '../api/hooks';
import { formatDateTime, humanise } from '../lib/format';
import { Badge } from '../ui/Badge';
import { Button, ButtonLink } from '../ui/Button';
import { Countdown } from '../ui/Countdown';
import { PageHeader } from '../ui/PageHeader';
import { EmptyState, ErrorState, LoadingPanel } from '../ui/States';
import { useToast } from '../ui/Toast';

/** Live waitlist positions and the promotion hold countdown. */
export function WaitlistPage() {
  const waitlists = useWaitlists(true);
  const { leaveWaitlist } = useBookingMutations();
  const toast = useToast();

  return (
    <div>
      <PageHeader
        title="My waitlist"
        description="Positions move up as people leave. When a seat opens, a 15-minute hold starts for you."
        actions={
          <ButtonLink to="/classes" size="sm">
            Find a class
          </ButtonLink>
        }
      />

      {waitlists.isPending && <LoadingPanel lines={2} />}
      {waitlists.isError && (
        <ErrorState
          message="Your waitlist entries did not load."
          onRetry={() => void waitlists.refetch()}
        />
      )}
      {waitlists.data && waitlists.data.length === 0 && (
        <EmptyState
          title="You are not on a waitlist"
          description="Join a full class and your position appears here. It updates live."
          icon="⏳"
          action={<ButtonLink to="/classes">See today's classes</ButtonLink>}
        />
      )}

      <ul className="space-y-3">
        {(waitlists.data ?? []).map((entry) => {
          const promoted = entry.holdExpiresAt !== undefined && entry.holdExpiresAt !== null;
          return (
            <li key={entry.classId} className="surface p-5">
              <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
                <div className="flex items-center gap-4">
                  <div className="flex h-14 w-14 shrink-0 flex-col items-center justify-center rounded-2xl bg-brand-50 text-brand-800 dark:bg-brand-500/15 dark:text-brand-200">
                    <span className="text-[10px] font-semibold uppercase">Pos</span>
                    <span className="text-xl font-black leading-none">{entry.position || '–'}</span>
                  </div>
                  <div>
                    <div className="flex flex-wrap items-center gap-2">
                      <Badge tone={promoted ? 'ok' : 'warn'}>{humanise(entry.state)}</Badge>
                      {promoted && <Badge tone="ok">Seat held for you</Badge>}
                    </div>
                    <h2 className="mt-1 text-lg font-semibold">{entry.classTitle}</h2>
                    <p className="text-sm text-slate-600 dark:text-slate-300">
                      Starts {formatDateTime(entry.startsAt)}
                    </p>
                    <p className="text-sm text-slate-500 dark:text-slate-400">
                      {entry.totalWaiting} waiting · {entry.seatsAvailable} seats free
                    </p>
                  </div>
                </div>

                <div className="flex flex-col items-start gap-2 sm:items-end">
                  <Countdown to={entry.holdExpiresAt} prefix="Hold ends in" size="lg" />
                  <p className="text-xs text-slate-500 dark:text-slate-400">
                    Class starts in <Countdown to={entry.startsAt} prefix="" expired="now" />
                  </p>
                  <div className="flex gap-2">
                    {entry.bookingId ? (
                      <ButtonLink to="/bookings" size="sm">
                        Pay for the seat
                      </ButtonLink>
                    ) : null}
                    <Button
                      size="sm"
                      variant="ghost"
                      loading={leaveWaitlist.isPending}
                      onClick={() =>
                        leaveWaitlist.mutate(entry.classId, {
                          onSuccess: () => toast.show('You left the waitlist.', 'info'),
                          onError: (error: Error) => toast.show(error.message, 'error'),
                        })
                      }
                    >
                      Leave waitlist
                    </Button>
                  </div>
                </div>
              </div>
            </li>
          );
        })}
      </ul>
    </div>
  );
}
