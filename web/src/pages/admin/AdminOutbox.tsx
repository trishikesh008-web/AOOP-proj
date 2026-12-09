import { useAdminMutations, useAdminOutbox } from '../../api/hooks';
import { formatDateTime } from '../../lib/format';
import { Button } from '../../ui/Button';
import { PageHeader } from '../../ui/PageHeader';
import { EmptyState, ErrorState, LoadingPanel } from '../../ui/States';
import { useToast } from '../../ui/Toast';

/** Transactional outbox monitor: pending events and dead letters with a replay action. */
export function AdminOutboxPage() {
  const outbox = useAdminOutbox();
  const { retryDeadLetter } = useAdminMutations();
  const toast = useToast();

  return (
    <div>
      <PageHeader
        eyebrow="Admin"
        title="Outbox"
        description="Every domain event is written with its transaction, then delivered by the relay. Dead letters can be replayed."
      />

      {outbox.isPending && <LoadingPanel lines={3} />}
      {outbox.isError && (
        <ErrorState message="The outbox did not load." onRetry={() => void outbox.refetch()} />
      )}

      {outbox.data && (
        <div className="space-y-6">
          <div className="grid grid-cols-3 gap-3">
            {[
              { label: 'Pending', value: outbox.data.summary.pending },
              { label: 'Dead letters', value: outbox.data.summary.deadLetters },
              { label: 'Published last hour', value: outbox.data.summary.publishedLastHour },
            ].map((item) => (
              <div key={item.label} className="surface p-4">
                <p className="text-xs font-semibold uppercase tracking-wide text-slate-500 dark:text-slate-400">
                  {item.label}
                </p>
                <p className="text-2xl font-black tabular-nums">{item.value}</p>
              </div>
            ))}
          </div>

          <section className="surface p-5" aria-labelledby="pending-heading">
            <h2 id="pending-heading" className="text-base font-semibold">
              Waiting for delivery
            </h2>
            {outbox.data.pending.length === 0 ? (
              <p className="mt-2 text-sm text-slate-500 dark:text-slate-400">
                Nothing is waiting. The relay is up to date.
              </p>
            ) : (
              <ul className="mt-3 divide-y divide-slate-100 text-sm dark:divide-slate-800">
                {outbox.data.pending.map((event) => (
                  <li key={event.id} className="flex flex-wrap justify-between gap-2 py-2">
                    <span className="font-medium">{event.eventType}</span>
                    <span className="font-mono text-xs text-slate-500 dark:text-slate-400">
                      {event.aggregateType}/{event.aggregateId}
                    </span>
                    <span className="text-xs text-slate-500 dark:text-slate-400">
                      attempts {event.attempts} · next {formatDateTime(event.nextAttemptAt ?? '')}
                    </span>
                  </li>
                ))}
              </ul>
            )}
          </section>

          <section className="surface p-5" aria-labelledby="dead-heading">
            <h2 id="dead-heading" className="text-base font-semibold">
              Dead letters
            </h2>
            {outbox.data.deadLetters.length === 0 ? (
              <EmptyState title="No dead letters" description="Every event has been delivered." icon="✓" />
            ) : (
              <ul className="mt-3 space-y-2 text-sm">
                {outbox.data.deadLetters.map((letter) => (
                  <li
                    key={letter.id}
                    className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-slate-200 p-3 dark:border-slate-800"
                  >
                    <div>
                      <p className="font-medium">{letter.eventType}</p>
                      <p className="text-xs text-slate-500 dark:text-slate-400">
                        {letter.attempts} attempts · failed {formatDateTime(letter.failedAt)}
                      </p>
                      <p className="mt-1 max-w-xl font-mono text-xs text-rose-700 dark:text-rose-300">
                        {letter.lastError}
                      </p>
                    </div>
                    <Button
                      variant="secondary"
                      size="sm"
                      loading={retryDeadLetter.isPending}
                      onClick={() =>
                        retryDeadLetter.mutate(letter.id, {
                          onSuccess: () => toast.show('Event queued for a new delivery.', 'success'),
                          onError: (error: Error) => toast.show(error.message, 'error'),
                        })
                      }
                    >
                      Replay
                    </Button>
                  </li>
                ))}
              </ul>
            )}
          </section>
        </div>
      )}
    </div>
  );
}
