import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import { api } from '../api/client';
import { invalidateBookingData } from '../api/hooks';
import { loadRazorpayCheckout } from '../api/http';
import type { Booking, Payment } from '../api/types';
import { money } from '../lib/format';
import { Button } from '../ui/Button';
import { Countdown } from '../ui/Countdown';
import { ErrorState, Spinner } from '../ui/States';
import { Modal } from '../ui/Modal';
import { useToast } from '../ui/Toast';

const RAZORPAY_KEY = import.meta.env.VITE_RAZORPAY_KEY_ID as string | undefined;

/**
 * Pays for a held booking.
 *
 * <p>The API decides the gateway. With the Fake gateway it returns a mock payment id and a test
 * signature, so the demo completes offline. With Razorpay it returns an order id and this dialog
 * opens Razorpay Checkout, then sends the signature back for verification.
 */
export function PaymentDialog({
  booking,
  open,
  onClose,
}: {
  booking: Booking | null;
  open: boolean;
  onClose: () => void;
}) {
  const client = useQueryClient();
  const toast = useToast();
  const [payment, setPayment] = useState<Payment | null>(null);
  const [attemptError, setAttemptError] = useState<string | null>(null);

  const initiate = useMutation({
    mutationFn: (bookingId: string) => api.payments.initiate(bookingId),
    onSuccess: (result) => setPayment(result),
    onError: (error: Error) => setAttemptError(error.message),
  });

  const confirm = useMutation({
    mutationFn: (input: { payment: Payment; gatewayPaymentId: string; signature: string }) =>
      api.payments.confirm(input.payment.id, input.gatewayPaymentId, input.signature),
    onSuccess: () => {
      toast.show('Payment received. Your booking is confirmed.', 'success');
      if (booking) {
        void client.invalidateQueries({ queryKey: ['booking', booking.id] });
      }
      invalidateBookingData(client);
      onClose();
    },
    onError: (error: Error) => {
      setAttemptError(error.message);
      toast.show(error.message, 'error');
    },
  });

  const bookingId = booking?.id ?? null;

  useEffect(() => {
    if (!open || !bookingId) return;
    setPayment(null);
    setAttemptError(null);
    initiate.mutate(bookingId);
  }, [open, bookingId]);

  useEffect(() => {
    if (!open) setPayment(null);
  }, [open]);

  async function payWithRazorpay() {
    if (!payment) return;
    if (!RAZORPAY_KEY) {
      setAttemptError(
        'This build has no Razorpay key. Set VITE_RAZORPAY_KEY_ID or run the API with PAYMENT_GATEWAY=FAKE.',
      );
      return;
    }
    const loaded = await loadRazorpayCheckout();
    if (!loaded || !window.Razorpay) {
      setAttemptError('Razorpay Checkout did not load. Check your network connection.');
      return;
    }
    const checkout = new window.Razorpay({
      key: RAZORPAY_KEY,
      order_id: payment.orderId,
      amount: Math.round(payment.amount.amount * 100),
      currency: payment.amount.currency,
      name: 'SlotSnap',
      description: booking?.title ?? 'SlotSnap booking',
      theme: { color: '#2549d8' },
      handler: (response: {
        razorpay_payment_id: string;
        razorpay_signature: string;
      }) => {
        confirm.mutate({
          payment,
          gatewayPaymentId: response.razorpay_payment_id,
          signature: response.razorpay_signature,
        });
      },
      modal: {
        ondismiss: () => setAttemptError('Payment window closed before you paid.'),
      },
    });
    checkout.open();
  }

  const usingFakeGateway = payment?.gateway === 'FAKE' && Boolean(payment.mockPaymentId);

  return (
    <Modal
      open={open}
      onClose={onClose}
      title="Pay for your booking"
      description={booking ? `${booking.title} · ${money(booking.amount)}` : undefined}
      footer={
        <>
          <Button variant="ghost" onClick={onClose}>
            Pay later
          </Button>
          {usingFakeGateway ? (
            <Button
              loading={confirm.isPending}
              onClick={() =>
                payment &&
                confirm.mutate({
                  payment,
                  gatewayPaymentId: payment.mockPaymentId as string,
                  signature: payment.testSignature ?? '',
                })
              }
            >
              Pay {payment ? money(payment.amount) : ''}
            </Button>
          ) : (
            <Button loading={confirm.isPending} disabled={!payment} onClick={payWithRazorpay}>
              Pay with Razorpay
            </Button>
          )}
        </>
      }
    >
      <div className="space-y-4 text-sm">
        {booking?.holdExpiresAt && (
          <div className="flex flex-wrap items-center gap-2">
            <Countdown to={booking.holdExpiresAt} prefix="Seat held for" size="lg" />
            <span className="text-slate-600 dark:text-slate-300">
              Complete the payment before the hold ends.
            </span>
          </div>
        )}

        {initiate.isPending && <Spinner label="Starting a secure payment" />}
        {attemptError && <ErrorState message={attemptError} />}

        {payment && (
          <dl className="divide-y divide-slate-200 rounded-xl border border-slate-200 dark:divide-slate-800 dark:border-slate-800">
            <div className="flex justify-between px-3 py-2">
              <dt className="text-slate-600 dark:text-slate-300">Gateway</dt>
              <dd className="font-medium">{payment.gateway === 'FAKE' ? 'Test gateway' : 'Razorpay'}</dd>
            </div>
            <div className="flex justify-between px-3 py-2">
              <dt className="text-slate-600 dark:text-slate-300">Amount</dt>
              <dd className="font-semibold">{money(payment.amount)}</dd>
            </div>
            <div className="flex justify-between gap-4 px-3 py-2">
              <dt className="text-slate-600 dark:text-slate-300">Order</dt>
              <dd className="truncate font-mono text-xs">{payment.orderId}</dd>
            </div>
            <div className="flex justify-between px-3 py-2">
              <dt className="text-slate-600 dark:text-slate-300">Status</dt>
              <dd className="font-medium">{payment.status}</dd>
            </div>
          </dl>
        )}

        {usingFakeGateway && (
          <p className="text-xs text-slate-500 dark:text-slate-400">
            The API runs the test gateway, so no card details are needed. The signature is checked
            the same way as a live Razorpay payment.
          </p>
        )}
      </div>
    </Modal>
  );
}
