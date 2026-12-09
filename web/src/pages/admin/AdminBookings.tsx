import { useState } from 'react';
import { useAdminBookings, useAdminMutations } from '../../api/hooks';
import type { Booking } from '../../api/types';
import { formatDateTime, humanise, money, statusTone } from '../../lib/format';
import { Badge } from '../../ui/Badge';
import { Button } from '../../ui/Button';
import { SelectInput, TextInput } from '../../ui/Field';
import { Modal } from '../../ui/Modal';
import { PageHeader } from '../../ui/PageHeader';
import { EmptyState, ErrorState, LoadingPanel } from '../../ui/States';
import { useToast } from '../../ui/Toast';

const STATUS_OPTIONS = [
  { value: '', label: 'All statuses' },
  { value: 'CONFIRMED', label: 'Confirmed' },
  { value: 'PENDING_PAYMENT', label: 'Pending payment' },
  { value: 'COMPLETED', label: 'Completed' },
  { value: 'CANCELLED', label: 'Cancelled' },
  { value: 'EXPIRED', label: 'Expired' },
];

/** Admin booking oversight: search by status, page through results and cancel with a reason. */
export function AdminBookingsPage() {
  const [status, setStatus] = useState('');
  const [page, setPage] = useState(0);
  const bookings = useAdminBookings(status, page);
  const { cancelBooking } = useAdminMutations();
  const toast = useToast();
  const [target, setTarget] = useState<Booking | null>(null);
  const [reason, setReason] = useState('');
  const [reasonError, setReasonError] = useState<string | undefined>();

  function close() {
    setTarget(null);
    setReason('');
    setReasonError(undefined);
  }

  function confirm() {
    if (!target) return;
    if (reason.trim().length < 3) {
      setReasonError('Give a reason of at least 3 characters.');
      return;
    }
    cancelBooking.mutate(
      { id: target.id, reason: reason.trim() },
      {
        onSuccess: () => {
          toast.show(`Booking ${target.reference} cancelled.`, 'success');
          close();
        },
        onError: (error: Error) => toast.show(error.message, 'error'),
      },
    );
  }

  return (
    <div>
      <PageHeader
        eyebrow="Admin"
        title="Bookings"
        description="Every booking in the system, newest first. Admin cancellations go to the audit log and start a refund."
      />

      <div className="mb-4 max-w-xs">
        <SelectInput
          label="Status"
          options={STATUS_OPTIONS}
          value={status}
          onChange={(event) => {
            setStatus(event.target.value);
            setPage(0);
          }}
        />
      </div>

      {bookings.isPending && <LoadingPanel lines={4} />}
      {bookings.isError && (
        <ErrorState message="Bookings did not load." onRetry={() => void bookings.refetch()} />
      )}
      {bookings.data && bookings.data.content.length === 0 && (
        <EmptyState title="No bookings for this filter" icon="📋" />
      )}

      {bookings.data && bookings.data.content.length > 0 && (
        <>
          <div className="surface overflow-x-auto">
            <table className="w-full min-w-[720px] text-left text-sm">
              <caption className="sr-only">Bookings, newest first</caption>
              <thead className="border-b border-slate-200 text-xs uppercase tracking-wide text-slate-500 dark:border-slate-800 dark:text-slate-400">
                <tr>
                  <th scope="col" className="px-4 py-3">Reference</th>
                  <th scope="col" className="px-4 py-3">Title</th>
                  <th scope="col" className="px-4 py-3">When</th>
                  <th scope="col" className="px-4 py-3">Status</th>
                  <th scope="col" className="px-4 py-3 text-right">Amount</th>
                  <th scope="col" className="px-4 py-3 text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                {bookings.data.content.map((booking) => (
                  <tr key={booking.id}>
                    <td className="px-4 py-2 font-mono text-xs">{booking.reference}</td>
                    <td className="px-4 py-2">
                      <span className="font-medium">{booking.title}</span>
                      <span className="block text-xs text-slate-500 dark:text-slate-400">
                        {booking.facility}
                      </span>
                    </td>
                    <td className="px-4 py-2">{formatDateTime(booking.start)}</td>
                    <td className="px-4 py-2">
                      <Badge tone={statusTone(booking.status)}>{humanise(booking.status)}</Badge>
                    </td>
                    <td className="px-4 py-2 text-right tabular-nums">{money(booking.amount)}</td>
                    <td className="px-4 py-2 text-right">
                      {(booking.status === 'CONFIRMED' || booking.status === 'PENDING_PAYMENT') && (
                        <Button variant="ghost" size="sm" onClick={() => setTarget(booking)}>
                          Cancel
                        </Button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <div className="mt-3 flex items-center justify-between text-sm">
            <p className="text-slate-600 dark:text-slate-300">
              Page {bookings.data.number + 1} of {Math.max(1, bookings.data.totalPages)} ·{' '}
              {bookings.data.totalElements} bookings
            </p>
            <div className="flex gap-2">
              <Button
                variant="secondary"
                size="sm"
                disabled={bookings.data.first}
                onClick={() => setPage((current) => Math.max(0, current - 1))}
              >
                Previous
              </Button>
              <Button
                variant="secondary"
                size="sm"
                disabled={bookings.data.last}
                onClick={() => setPage((current) => current + 1)}
              >
                Next
              </Button>
            </div>
          </div>
        </>
      )}

      <Modal
        open={target !== null}
        onClose={close}
        title="Cancel this booking?"
        description={target ? `${target.reference} · ${target.title}` : undefined}
        footer={
          <>
            <Button variant="ghost" onClick={close}>
              Keep booking
            </Button>
            <Button variant="danger" loading={cancelBooking.isPending} onClick={confirm}>
              Cancel booking
            </Button>
          </>
        }
      >
        <TextInput
          label="Reason"
          value={reason}
          onChange={(event) => {
            setReason(event.target.value);
            setReasonError(undefined);
          }}
          error={reasonError}
          hint="The member sees this reason and it is written to the audit log."
        />
      </Modal>
    </div>
  );
}
