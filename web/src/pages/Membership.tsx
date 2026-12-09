import { useState } from 'react';
import { useCredits, useMembership, useMembershipMutations, useSavedMethods, useTiers } from '../api/hooks';
import type { Subscription, TierInfo } from '../api/types';
import { formatDate, formatDateTime, humanise, money } from '../lib/format';
import { Badge } from '../ui/Badge';
import { Button } from '../ui/Button';
import { TextInput } from '../ui/Field';
import { Modal } from '../ui/Modal';
import { PageHeader } from '../ui/PageHeader';
import { EmptyState, ErrorState, LoadingPanel } from '../ui/States';
import { useToast } from '../ui/Toast';

/** Current plan, credits, plan comparison and the saved card used for renewals. */
export function MembershipPage() {
  const membership = useMembership(true);
  const tiers = useTiers();
  const credits = useCredits(true);
  const savedMethods = useSavedMethods(true);
  const { subscribe, cancel, saveMethod, removeMethod } = useMembershipMutations();
  const toast = useToast();
  const [chosen, setChosen] = useState<TierInfo | null>(null);
  const [card, setCard] = useState({ last4: '', brand: 'VISA' });
  const [cardError, setCardError] = useState<string | undefined>();

  const current = membership.data;
  const subscription =
    current && 'tier' in current.subscription ? (current.subscription as Subscription) : null;

  function confirmSubscribe() {
    if (!chosen) return;
    subscribe.mutate(chosen.code, {
      onSuccess: () => {
        toast.show(`You are on ${chosen.displayName}.`, 'success');
        setChosen(null);
      },
      onError: (error: Error) => toast.show(error.message, 'error'),
    });
  }

  function saveCard(event: React.FormEvent) {
    event.preventDefault();
    if (!/^\d{4}$/.test(card.last4)) {
      setCardError('Enter the last four digits.');
      return;
    }
    setCardError(undefined);
    saveMethod.mutate(
      { token: `tok_demo_${card.last4}`, brand: card.brand, last4: card.last4 },
      {
        onSuccess: () => {
          toast.show('Card saved for renewals.', 'success');
          setCard({ last4: '', brand: 'VISA' });
        },
        onError: (error: Error) => toast.show(error.message, 'error'),
      },
    );
  }

  return (
    <div>
      <PageHeader
        title="Membership"
        description="Plans change your booking window, discount, monthly class credits and how many bookings you can hold."
      />

      {membership.isPending && <LoadingPanel lines={2} />}
      {membership.isError && (
        <ErrorState
          message="Your membership did not load."
          onRetry={() => void membership.refetch()}
        />
      )}

      {current && (
        <div className="mb-6 grid gap-4 lg:grid-cols-[1.4fr_1fr]">
          <section className="surface p-5" aria-labelledby="plan-heading">
            <h2 id="plan-heading" className="text-base font-semibold">
              Your plan
            </h2>
            <div className="mt-3 flex flex-wrap items-center gap-3">
              <p className="text-3xl font-black">
                {current.entitlement.active ? humanise(current.entitlement.tier) : 'No plan'}
              </p>
              <Badge tone={current.entitlement.active ? 'ok' : 'muted'}>
                {current.entitlement.active ? 'Active' : 'Inactive'}
              </Badge>
            </div>
            {current.entitlement.expiresAt && (
              <p className="mt-1 text-sm text-slate-600 dark:text-slate-300">
                Renews or ends on {formatDate(current.entitlement.expiresAt)}
                {subscription ? ` · ${subscription.daysRemaining} days left` : ''}
              </p>
            )}

            <dl className="mt-4 grid grid-cols-2 gap-3 text-sm sm:grid-cols-4">
              <div className="rounded-xl bg-slate-100 p-3 dark:bg-slate-800">
                <dt className="text-xs text-slate-500 dark:text-slate-400">Discount</dt>
                <dd className="text-lg font-bold">{current.entitlement.discountPercent}%</dd>
              </div>
              <div className="rounded-xl bg-slate-100 p-3 dark:bg-slate-800">
                <dt className="text-xs text-slate-500 dark:text-slate-400">Booking window</dt>
                <dd className="text-lg font-bold">{current.entitlement.bookingWindowDays} days</dd>
              </div>
              <div className="rounded-xl bg-slate-100 p-3 dark:bg-slate-800">
                <dt className="text-xs text-slate-500 dark:text-slate-400">Credits left</dt>
                <dd className="text-lg font-bold">{current.entitlement.creditBalance}</dd>
              </div>
              <div className="rounded-xl bg-slate-100 p-3 dark:bg-slate-800">
                <dt className="text-xs text-slate-500 dark:text-slate-400">Active bookings</dt>
                <dd className="text-lg font-bold">
                  {current.entitlement.maxActiveBookings} max
                </dd>
              </div>
            </dl>

            {subscription && (
              <div className="mt-4 flex flex-wrap items-center gap-3 text-sm">
                <span className="text-slate-600 dark:text-slate-300">
                  Paid {money(subscription.pricePaid)} on {formatDate(subscription.startedAt)}
                </span>
                <Button
                  variant="ghost"
                  size="sm"
                  loading={cancel.isPending}
                  onClick={() =>
                    cancel.mutate(undefined, {
                      onSuccess: () => toast.show('Your plan is cancelled.', 'info'),
                      onError: (error: Error) => toast.show(error.message, 'error'),
                    })
                  }
                >
                  Cancel plan
                </Button>
              </div>
            )}
          </section>

          <section className="surface p-5" aria-labelledby="credits-heading">
            <h2 id="credits-heading" className="text-base font-semibold">
              Class credits
            </h2>
            {credits.isPending && <p className="mt-2 text-sm">Loading…</p>}
            {credits.data && (
              <>
                <p className="mt-1 text-2xl font-black">{credits.data.balance}</p>
                <p className="text-xs text-slate-500 dark:text-slate-400">
                  A credit covers one class. A free class is booked with a credit automatically.
                </p>
                <ul className="mt-3 max-h-48 space-y-1 overflow-y-auto text-sm">
                  {credits.data.entries.length === 0 && (
                    <li className="text-slate-500 dark:text-slate-400">No credit entries yet.</li>
                  )}
                  {credits.data.entries.map((entry) => (
                    <li
                      key={entry.id}
                      className="flex items-center justify-between gap-2 border-b border-slate-100 py-1 last:border-0 dark:border-slate-800"
                    >
                      <span className="text-slate-600 dark:text-slate-300">
                        {humanise(entry.reason)}
                      </span>
                      <span
                        className={
                          entry.delta >= 0
                            ? 'font-semibold text-court-600 dark:text-court-500'
                            : 'font-semibold text-rose-600 dark:text-rose-400'
                        }
                      >
                        {entry.delta > 0 ? '+' : ''}
                        {entry.delta}
                      </span>
                      <span className="text-xs text-slate-400">
                        {formatDateTime(entry.createdAt)}
                      </span>
                    </li>
                  ))}
                </ul>
              </>
            )}
          </section>
        </div>
      )}

      <h2 className="mb-3 text-lg font-bold">Compare plans</h2>
      {tiers.isPending && <LoadingPanel lines={2} />}
      {tiers.isError && (
        <ErrorState message="Plans did not load." onRetry={() => void tiers.refetch()} />
      )}
      {tiers.data && tiers.data.length === 0 && <EmptyState title="No plans are published" />}

      <div className="grid gap-4 md:grid-cols-3">
        {(tiers.data ?? []).map((tier) => {
          const isCurrent = current?.entitlement.active && current.entitlement.tier === tier.code;
          return (
            <section
              key={tier.code}
              className={`surface flex flex-col p-5 ${
                isCurrent ? 'ring-2 ring-brand-500' : ''
              }`}
              aria-labelledby={`tier-${tier.code}`}
            >
              <div className="flex items-center justify-between">
                <h3 id={`tier-${tier.code}`} className="text-lg font-bold">
                  {tier.displayName}
                </h3>
                {isCurrent && <Badge tone="brand">Current</Badge>}
              </div>
              <p className="mt-1 text-2xl font-black">
                {money(tier.monthlyPrice)}
                <span className="text-sm font-medium text-slate-500 dark:text-slate-400"> / month</span>
              </p>
              <ul className="mt-3 flex-1 space-y-1 text-sm text-slate-600 dark:text-slate-300">
                <li>{tier.discountPercent}% off court and class prices</li>
                <li>Book {tier.bookingWindowDays} days ahead</li>
                <li>
                  {tier.monthlyCredits > 0
                    ? `${tier.monthlyCredits} free class credits each month`
                    : 'No class credits'}
                </li>
                <li>Up to {tier.maxActiveBookings} active bookings</li>
                <li>
                  {tier.allowsPersonalTraining
                    ? 'Personal training included'
                    : 'Personal training not included'}
                </li>
              </ul>
              <Button
                className="mt-4"
                variant={isCurrent ? 'secondary' : 'primary'}
                onClick={() => setChosen(tier)}
              >
                {isCurrent ? 'Extend or change plan' : `Choose ${tier.displayName}`}
              </Button>
            </section>
          );
        })}
      </div>

      <section className="surface mt-6 p-5" aria-labelledby="card-heading">
        <h2 id="card-heading" className="text-base font-semibold">
          Saved card
        </h2>
        <p className="mt-1 text-sm text-slate-600 dark:text-slate-300">
          Renewals and upgrades need a saved card. Only the last four digits are stored; the card
          number never reaches the server.
        </p>
        {savedMethods.data && savedMethods.data.length > 0 ? (
          <div className="mt-3 flex flex-wrap items-center gap-3">
            {savedMethods.data.map((method) => (
              <span
                key={`${method.brand}-${method.last4}`}
                className="rounded-xl border border-slate-200 px-3 py-2 text-sm dark:border-slate-700"
              >
                {method.brand} ···· {method.last4}
              </span>
            ))}
            <Button
              variant="ghost"
              size="sm"
              loading={removeMethod.isPending}
              onClick={() =>
                removeMethod.mutate(undefined, {
                  onSuccess: () => toast.show('Card removed.', 'info'),
                })
              }
            >
              Remove card
            </Button>
          </div>
        ) : (
          <form className="mt-3 flex flex-wrap items-end gap-3" onSubmit={saveCard}>
            <TextInput
              label="Brand"
              value={card.brand}
              onChange={(event) => setCard({ ...card, brand: event.target.value })}
              className="w-32"
            />
            <TextInput
              label="Last four digits"
              inputMode="numeric"
              maxLength={4}
              value={card.last4}
              onChange={(event) => setCard({ ...card, last4: event.target.value })}
              error={cardError}
              className="w-36"
            />
            <Button type="submit" variant="secondary" loading={saveMethod.isPending}>
              Save card
            </Button>
          </form>
        )}
      </section>

      <Modal
        open={chosen !== null}
        onClose={() => setChosen(null)}
        title={chosen ? `Choose ${chosen.displayName}` : 'Change plan'}
        description={
          chosen
            ? `${money(chosen.monthlyPrice)} per month. Upgrades are charged pro rata for the rest of the period.`
            : undefined
        }
        footer={
          <>
            <Button variant="ghost" onClick={() => setChosen(null)}>
              Not now
            </Button>
            <Button loading={subscribe.isPending} onClick={confirmSubscribe}>
              Confirm and pay
            </Button>
          </>
        }
      >
        <ul className="list-disc space-y-1 pl-5 text-sm text-slate-600 dark:text-slate-300">
          <li>{chosen?.discountPercent}% off every booking</li>
          <li>Book up to {chosen?.bookingWindowDays} days ahead</li>
          <li>{chosen?.monthlyCredits} class credits added each month</li>
          <li>Payment is taken from your saved card</li>
        </ul>
      </Modal>
    </div>
  );
}
