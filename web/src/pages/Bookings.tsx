import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { api } from '../api/client';
import { useBookingMutations, useBookings } from '../api/hooks';
import type { Booking } from '../api/types';
import { PaymentDialog } from '../components/PaymentDialog';
import {
  formatDateTime,
  formatTime,
  humanise,
  money,
  statusTone,
} from '../lib/format';
import { Badge } from '../ui/Badge';
import { Button, ButtonLink } from '../ui/Button';
import { Countdown } from '../ui/Countdown';
import { PageHeader } from '../ui/PageHeader';
import { Modal } from '../ui/Modal';
import { TextInput } from '../ui/Field';
import { EmptyState, ErrorState, LoadingPanel } from '../ui/States';
import { useToast } from '../ui/Toast';

const FILTERS = [
  { value: '', label: 'All bookings' },
  { value: 'CONFIRMED,REQUESTED,PENDING_PAYMENT', label: 'Active' },
  { value: 'COMPLETED', label: 'Completed' },
  { value: 'CANCELLED,EXPIRED', label: 'Cancelled and expired' },
];

/** Member bookings: pay a hold, cancel with a refund quote, download the receipt. */
export function BookingsPage() {
  const [filter, setFilter] = useState('');
  const bookings = useBookings(filter);
  const { cancelBooking } = useBookingMutations();
  const toast = useToast();
  const [paying, setPaying] = useState<Booking | null>(null);
  const [cancelling, setCancelling] = useState<Booking | null>(null);
  const [reason, setReason] = useState('');
  const [reasonError, setReasonError] = useState<string | undefined>();
  const [downloading, setDownloading] = useState<string | null>(null);

  const quote = useQuery({
    queryKey: ['quote', cancelling?.id],
    queryFn: () => api.bookings.cancellationQuote(cancelling?.id as string),
    enabled: Boolean(cancelling?.id),
  });

  function closeCancel() {
    setCancelling(null);
    setReason('');
    setReasonError(undefined);
  }

  function confirmCancel() {
    if (!cancelling) return;
    if (reason.trim().length < 3) {
      setReasonError('Please give a short reason, at least 3 characters.');
      return;
    }
    cancelBooking.mutate(
      { id: cancelling.id, reason: reason.trim() },
      {
        onSuccess: (booking) => {
          toast.show(
            booking.refundAmount && booking.refundAmount.amount > 0
              ? `Booking cancelled. ${money(booking.refundAmount)} will be refunded.`
              : 'Booking cancelled.',
            'success',
          );
          closeCancel();
        },
        onError: (error: Error) => toast.show(error.message, 'error'),
      },
    );
  }

  async function downloadReceipt(booking: Booking) {
    setDownloading(booking.id);
    try {
      await api.payments.receipt(booking.id, booking.reference);
    } catch (error) {
      toast.show((error as Error).message, 'error');
    } finally {
      setDownloading(null);
    }
  }

  return (
    <div>
      <PageHeader
        title="My bookings"
        description="Pay for a hold before it expires, cancel with a refund quote, or download the GST receipt."
        actions={
          <>
            <ButtonLink to="/" variant="secondary" size="sm">
              Book a court
            </ButtonLink>
            <ButtonLink to="/classes" size="sm">
              Join a class
            </ButtonLink>
          </>
        }
      />

      <div className="mb-4 flex flex-wrap gap-2" role="group" aria-label="Filter bookings">
        {FILTERS.map((option) => (
          <button
            key={option.value}
            type="button"
            aria-pressed={filter === option.value}
            onClick={() => setFilter(option.value)}
            className={`rounded-full px-3 py-1.5 text-sm font-medium ring-1 ring-inset ${
              filter === option.value
                ? 'bg-brand-600 text-white ring-brand-600'
                : 'bg-white text-slate-700 ring-slate-300 hover:bg-slate-100 dark:bg-slate-900 dark:text-slate-200 dark:ring-slate-700'
            }`}
          >
            {option.label}
          </button>
        ))}
      </div>

      {bookings.isPending && <LoadingPanel lines={3} />}
      {bookings.isError && (
        <ErrorState message="Your bookings did not load." onRetry={() => void bookings.refetch()} />
      )}
      {bookings.data && bookings.data.content.length === 0 && (
        <EmptyState
          title="No bookings here yet"
          description="A booking appears here as soon as you hold a slot or join a class."
          action={<ButtonLink to="/">See free slots</ButtonLink>}
        />
      )}

      <ul className="space-y-3">
        {(bookings.data?.content ?? []).map((booking) => (
          <li key={booking.id} className="surface p-5">
            <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
              <div>
                <div className="flex flex-wrap items-center gap-2">
                  <Badge tone={statusTone(booking.status)}>{humanise(booking.status)}</Badge>
                  <Badge tone="muted">{humanise(booking.kind)}</Badge>
                  <span className="font-mono text-xs text-slate-500 dark:text-slate-400">
                    {booking.reference}
                  </span>
                </div>
                <h2 className="mt-2 text-lg font-semibold">{booking.title}</h2>
                <p className="text-sm text-slate-600 dark:text-slate-300">
                  {formatDateTime(booking.start)} – {formatTime(booking.end)}
                </p>
                <p className="text-sm text-slate-500 dark:text-slate-400">
                  {booking.facility}
                  {booking.trainer ? ` · ${booking.trainer}` : ''}
                </p>
                <p className="mt-1 text-sm">
                  <span className="font-semibold">{money(booking.amount)}</span>
                  {booking.creditApplied && (
                    <span className="ml-2 text-court-600 dark:text-court-500">paid with a credit</span>
                  )}
                </p>
              </div>

              <div className="flex flex-col items-start gap-2 sm:items-end">
                {booking.status === 'PENDING_PAYMENT' && booking.holdExpiresAt && (
                  <Countdown to={booking.holdExpiresAt} prefix="Hold ends in" />
                )}
                <div className="flex flex-wrap gap-2">
                  {booking.status === 'PENDING_PAYMENT' && (
                    <Button size="sm" onClick={() => setPaying(booking)}>
                      Pay now
                    </Button>
                  )}
                  {(booking.status === 'CONFIRMED' || booking.status === 'COMPLETED') && (
                    <Button
                      size="sm"
                      variant="secondary"
                      loading={downloading === booking.id}
                      onClick={() => void downloadReceipt(booking)}
                    >
                      Receipt (PDF)
                    </Button>
                  )}
                  {(booking.status === 'CONFIRMED' ||
                    booking.status === 'PENDING_PAYMENT' ||
                    booking.status === 'REQUESTED') && (
                    <Button size="sm" variant="ghost" onClick={() => setCancelling(booking)}>
                      Cancel
                    </Button>
                  )}
                </div>
                {booking.refundAmount && booking.status === 'CANCELLED' && (
                  <p className="text-xs text-slate-500 dark:text-slate-400">
                    Refund {money(booking.refundAmount)}
                  </p>
                )}
              </div>
            </div>
          </li>
        ))}
      </ul>

      <PaymentDialog booking={paying} open={paying !== null} onClose={() => setPaying(null)} />

      <Modal
        open={cancelling !== null}
        onClose={closeCancel}
        title="Cancel this booking?"
        description={cancelling ? `${cancelling.title} · ${formatDateTime(cancelling.start)}` : undefined}
        footer={
          <>
            <Button variant="ghost" onClick={closeCancel}>
              Keep booking
            </Button>
            <Button variant="danger" loading={cancelBooking.isPending} onClick={confirmCancel}>
              Cancel booking
            </Button>
          </>
        }
      >
        <div className="space-y-3 text-sm">
          {quote.isPending && <p>Checking the refund policy…</p>}
          {quote.data && (
            <div className="rounded-xl bg-slate-100 p-3 dark:bg-slate-800">
              <p className="font-semibold">
                Refund {money(quote.data.refundAmount)} ({quote.data.percent}%)
              </p>
              <p className="mt-1 text-slate-600 dark:text-slate-300">{quote.data.explanation}</p>
            </div>
          )}
          {quote.isError && <ErrorState message="The refund quote did not load." />}
          <TextInput
            label="Reason"
            value={reason}
            onChange={(event) => {
              setReason(event.target.value);
              setReasonError(undefined);
            }}
            error={reasonError}
            hint="The reason is stored in the audit log."
            required
          />
        </div>
      </Modal>
    </div>
  );
}
