import { useState } from 'react';
import { useAdminMutations, useAdminTiers } from '../../api/hooks';
import type { TierInfo } from '../../api/types';
import { money } from '../../lib/format';
import { Button } from '../../ui/Button';
import { Checkbox, TextInput } from '../../ui/Field';
import { Modal } from '../../ui/Modal';
import { PageHeader } from '../../ui/PageHeader';
import { ErrorState, LoadingPanel } from '../../ui/States';
import { useToast } from '../../ui/Toast';

interface Draft {
  bookingWindowDays: string;
  discountPercent: string;
  monthlyCredits: string;
  maxActiveBookings: string;
  monthlyPrice: string;
  allowsPersonalTraining: boolean;
}

function draftOf(tier: TierInfo): Draft {
  return {
    bookingWindowDays: String(tier.bookingWindowDays),
    discountPercent: String(tier.discountPercent),
    monthlyCredits: String(tier.monthlyCredits),
    maxActiveBookings: String(tier.maxActiveBookings),
    monthlyPrice: String(tier.monthlyPrice.amount),
    allowsPersonalTraining: tier.allowsPersonalTraining,
  };
}

/** Editable membership tiers. Changes apply to new subscriptions only. */
export function AdminTiersPage() {
  const tiers = useAdminTiers();
  const { updateTier } = useAdminMutations();
  const toast = useToast();
  const [editing, setEditing] = useState<TierInfo | null>(null);
  const [draft, setDraft] = useState<Draft | null>(null);
  const [errors, setErrors] = useState<Record<string, string>>({});

  function open(tier: TierInfo) {
    setEditing(tier);
    setDraft(draftOf(tier));
    setErrors({});
  }

  function save() {
    if (!editing || !draft) return;
    const values = {
      bookingWindowDays: Number(draft.bookingWindowDays),
      discountPercent: Number(draft.discountPercent),
      monthlyCredits: Number(draft.monthlyCredits),
      maxActiveBookings: Number(draft.maxActiveBookings),
      allowsPersonalTraining: draft.allowsPersonalTraining,
      monthlyPrice: Number(draft.monthlyPrice),
    };
    const nextErrors: Record<string, string> = {};
    if (!Number.isInteger(values.bookingWindowDays) || values.bookingWindowDays < 1)
      nextErrors.bookingWindowDays = 'Use a whole number of days, at least 1.';
    if (!Number.isInteger(values.maxActiveBookings) || values.maxActiveBookings < 1)
      nextErrors.maxActiveBookings = 'Use a whole number, at least 1.';
    if (!Number.isFinite(values.monthlyPrice) || values.monthlyPrice < 0)
      nextErrors.monthlyPrice = 'Use a price of zero or more.';
    if (Object.keys(nextErrors).length > 0) {
      setErrors(nextErrors);
      return;
    }
    updateTier.mutate(
      { code: editing.code, values },
      {
        onSuccess: () => {
          toast.show(`${editing.displayName} updated.`, 'success');
          setEditing(null);
        },
        onError: (error: Error) => toast.show(error.message, 'error'),
      },
    );
  }

  return (
    <div>
      <PageHeader
        eyebrow="Admin"
        title="Membership tiers"
        description="Booking window, discount, credits and price for each plan. Existing subscriptions keep their terms."
      />

      {tiers.isPending && <LoadingPanel lines={3} />}
      {tiers.isError && (
        <ErrorState message="Tiers did not load." onRetry={() => void tiers.refetch()} />
      )}

      <div className="grid gap-4 md:grid-cols-3">
        {(tiers.data ?? []).map((tier) => (
          <section key={tier.code} className="surface p-5" aria-labelledby={`tier-${tier.code}`}>
            <h2 id={`tier-${tier.code}`} className="text-lg font-bold">
              {tier.displayName}
            </h2>
            <p className="text-2xl font-black">{money(tier.monthlyPrice)}</p>
            <ul className="mt-2 space-y-1 text-sm text-slate-600 dark:text-slate-300">
              <li>{tier.discountPercent}% discount</li>
              <li>{tier.bookingWindowDays}-day booking window</li>
              <li>{tier.monthlyCredits} credits a month</li>
              <li>{tier.maxActiveBookings} active bookings</li>
            </ul>
            <Button variant="secondary" size="sm" className="mt-3" onClick={() => open(tier)}>
              Edit {tier.displayName}
            </Button>
          </section>
        ))}
      </div>

      <Modal
        open={editing !== null && draft !== null}
        onClose={() => setEditing(null)}
        title={editing ? `Edit ${editing.displayName}` : 'Edit tier'}
        footer={
          <>
            <Button variant="ghost" onClick={() => setEditing(null)}>
              Cancel
            </Button>
            <Button loading={updateTier.isPending} onClick={save}>
              Save tier
            </Button>
          </>
        }
      >
        {draft && (
          <div className="grid gap-3 sm:grid-cols-2">
            <TextInput
              label="Booking window (days)"
              type="number"
              min={1}
              value={draft.bookingWindowDays}
              onChange={(event) => setDraft({ ...draft, bookingWindowDays: event.target.value })}
              error={errors.bookingWindowDays}
            />
            <TextInput
              label="Discount (%)"
              type="number"
              min={0}
              max={100}
              value={draft.discountPercent}
              onChange={(event) => setDraft({ ...draft, discountPercent: event.target.value })}
            />
            <TextInput
              label="Credits each month"
              type="number"
              min={0}
              value={draft.monthlyCredits}
              onChange={(event) => setDraft({ ...draft, monthlyCredits: event.target.value })}
            />
            <TextInput
              label="Max active bookings"
              type="number"
              min={1}
              value={draft.maxActiveBookings}
              onChange={(event) => setDraft({ ...draft, maxActiveBookings: event.target.value })}
              error={errors.maxActiveBookings}
            />
            <TextInput
              label="Monthly price (₹)"
              type="number"
              min={0}
              step="0.01"
              value={draft.monthlyPrice}
              onChange={(event) => setDraft({ ...draft, monthlyPrice: event.target.value })}
              error={errors.monthlyPrice}
            />
            <div className="flex items-end pb-2">
              <Checkbox
                label="Personal training included"
                checked={draft.allowsPersonalTraining}
                onChange={(next) => setDraft({ ...draft, allowsPersonalTraining: next })}
              />
            </div>
          </div>
        )}
      </Modal>
    </div>
  );
}
