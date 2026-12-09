import { useState } from 'react';
import { useAdminMutations, useAdminPricing } from '../../api/hooks';
import type { PricingRule, PricingRuleInput } from '../../api/types';
import { humanise } from '../../lib/format';
import { Badge } from '../../ui/Badge';
import { Button } from '../../ui/Button';
import { Checkbox, SelectInput, TextInput } from '../../ui/Field';
import { Modal } from '../../ui/Modal';
import { PageHeader } from '../../ui/PageHeader';
import { EmptyState, ErrorState, LoadingPanel } from '../../ui/States';
import { useToast } from '../../ui/Toast';

const DAYS = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];
const KINDS = ['PEAK', 'OFF_PEAK', 'WEEKEND', 'HOLIDAY'];

const EMPTY: PricingRuleInput = {
  name: '',
  kind: 'PEAK',
  daysOfWeek: [1, 2, 3, 4, 5],
  startTime: '18:00',
  endTime: '22:00',
  multiplier: 1.5,
  priority: 10,
  active: true,
};

/** Pricing rules that turn the base court price into peak, off-peak or weekend prices. */
export function AdminPricingPage() {
  const rules = useAdminPricing();
  const { createRule, updateRule, deleteRule } = useAdminMutations();
  const toast = useToast();
  const [open, setOpen] = useState(false);
  const [editingId, setEditingId] = useState<string | null>(null);
  const [draft, setDraft] = useState<PricingRuleInput>(EMPTY);
  const [errors, setErrors] = useState<Record<string, string>>({});

  function startCreate() {
    setEditingId(null);
    setDraft(EMPTY);
    setErrors({});
    setOpen(true);
  }

  function startEdit(rule: PricingRule) {
    setEditingId(rule.id);
    setDraft({
      name: rule.name,
      kind: rule.kind,
      daysOfWeek: rule.daysOfWeek,
      startTime: rule.startTime ?? '',
      endTime: rule.endTime ?? '',
      multiplier: rule.multiplier,
      priority: rule.priority,
      active: rule.active,
    });
    setErrors({});
    setOpen(true);
  }

  function save() {
    const nextErrors: Record<string, string> = {};
    if (draft.name.trim().length < 2) nextErrors.name = 'Give the rule a name.';
    if (!(draft.multiplier >= 0.01)) nextErrors.multiplier = 'Multiplier must be at least 0.01.';
    if (draft.daysOfWeek.length === 0) nextErrors.days = 'Pick at least one day.';
    if (
      draft.startTime &&
      draft.endTime &&
      draft.startTime.length === 5 &&
      draft.endTime.length === 5 &&
      draft.endTime <= draft.startTime
    ) {
      nextErrors.time = 'The end time must be after the start time.';
    }
    if (Object.keys(nextErrors).length > 0) {
      setErrors(nextErrors);
      return;
    }

    const payload: PricingRuleInput = {
      ...draft,
      name: draft.name.trim(),
      startTime: draft.startTime || null,
      endTime: draft.endTime || null,
    };

    const onSuccess = () => {
      toast.show(editingId ? 'Rule updated.' : 'Rule created.', 'success');
      setOpen(false);
    };
    const onError = (error: Error) => toast.show(error.message, 'error');

    if (editingId) {
      updateRule.mutate({ id: editingId, values: payload }, { onSuccess, onError });
    } else {
      createRule.mutate(payload, { onSuccess, onError });
    }
  }

  return (
    <div>
      <PageHeader
        eyebrow="Admin"
        title="Pricing rules"
        description="The rule with the highest priority that matches the slot sets the multiplier."
        actions={
          <Button size="sm" onClick={startCreate}>
            New rule
          </Button>
        }
      />

      {rules.isPending && <LoadingPanel lines={3} />}
      {rules.isError && (
        <ErrorState message="Rules did not load." onRetry={() => void rules.refetch()} />
      )}
      {rules.data && rules.data.length === 0 && (
        <EmptyState title="No pricing rules" description="Add a rule to change the base price." />
      )}

      <div className="space-y-3">
        {(rules.data ?? []).map((rule) => (
          <section key={rule.id} className="surface flex flex-col gap-3 p-4 sm:flex-row sm:items-center">
            <div className="flex-1">
              <div className="flex flex-wrap items-center gap-2">
                <h2 className="text-base font-semibold">{rule.name}</h2>
                <Badge tone="brand">{humanise(rule.kind)}</Badge>
                {rule.active ? <Badge tone="ok">Active</Badge> : <Badge tone="muted">Paused</Badge>}
              </div>
              <p className="mt-1 text-sm text-slate-600 dark:text-slate-300">
                ×{rule.multiplier} · priority {rule.priority} ·{' '}
                {rule.daysOfWeek.map((day) => DAYS[day - 1]).join(', ')}
                {rule.startTime && rule.endTime
                  ? ` · ${rule.startTime}–${rule.endTime}`
                  : ' · all day'}
              </p>
            </div>
            <div className="flex gap-2">
              <Button variant="secondary" size="sm" onClick={() => startEdit(rule)}>
                Edit
              </Button>
              <Button
                variant="ghost"
                size="sm"
                loading={deleteRule.isPending}
                onClick={() =>
                  deleteRule.mutate(rule.id, {
                    onSuccess: () => toast.show('Rule deleted.', 'info'),
                    onError: (error: Error) => toast.show(error.message, 'error'),
                  })
                }
              >
                Delete
              </Button>
            </div>
          </section>
        ))}
      </div>

      <Modal
        open={open}
        onClose={() => setOpen(false)}
        title={editingId ? 'Edit pricing rule' : 'New pricing rule'}
        footer={
          <>
            <Button variant="ghost" onClick={() => setOpen(false)}>
              Cancel
            </Button>
            <Button loading={createRule.isPending || updateRule.isPending} onClick={save}>
              Save rule
            </Button>
          </>
        }
      >
        <div className="space-y-3">
          <TextInput
            label="Rule name"
            value={draft.name}
            onChange={(event) => setDraft({ ...draft, name: event.target.value })}
            error={errors.name}
          />
          <div className="grid gap-3 sm:grid-cols-2">
            <SelectInput
              label="Kind"
              options={KINDS.map((kind) => ({ value: kind, label: humanise(kind) }))}
              value={draft.kind}
              onChange={(event) => setDraft({ ...draft, kind: event.target.value })}
            />
            <TextInput
              label="Multiplier"
              type="number"
              step="0.05"
              min={0.01}
              value={String(draft.multiplier)}
              onChange={(event) =>
                setDraft({ ...draft, multiplier: Number(event.target.value) })
              }
              error={errors.multiplier}
            />
            <TextInput
              label="Start time"
              type="time"
              value={draft.startTime ?? ''}
              onChange={(event) => setDraft({ ...draft, startTime: event.target.value })}
              hint="Leave both times empty for all day."
            />
            <TextInput
              label="End time"
              type="time"
              value={draft.endTime ?? ''}
              onChange={(event) => setDraft({ ...draft, endTime: event.target.value })}
              error={errors.time}
            />
            <TextInput
              label="Priority"
              type="number"
              min={0}
              value={String(draft.priority)}
              onChange={(event) => setDraft({ ...draft, priority: Number(event.target.value) })}
            />
          </div>

          <fieldset>
            <legend className="label">Days</legend>
            <div className="flex flex-wrap gap-2">
              {DAYS.map((day, index) => {
                const value = index + 1;
                const checked = draft.daysOfWeek.includes(value);
                return (
                  <button
                    key={day}
                    type="button"
                    aria-pressed={checked}
                    onClick={() =>
                      setDraft({
                        ...draft,
                        daysOfWeek: checked
                          ? draft.daysOfWeek.filter((item) => item !== value)
                          : [...draft.daysOfWeek, value].sort((a, b) => a - b),
                      })
                    }
                    className={`rounded-full px-3 py-1 text-sm font-medium ring-1 ring-inset ${
                      checked
                        ? 'bg-brand-600 text-white ring-brand-600'
                        : 'bg-white text-slate-700 ring-slate-300 dark:bg-slate-900 dark:text-slate-200 dark:ring-slate-700'
                    }`}
                  >
                    {day}
                  </button>
                );
              })}
            </div>
            {errors.days && <p className="mt-1 text-xs text-rose-600">{errors.days}</p>}
          </fieldset>

          <Checkbox
            label="Active"
            description="Paused rules keep their settings but do not change prices."
            checked={draft.active}
            onChange={(next) => setDraft({ ...draft, active: next })}
          />
        </div>
      </Modal>
    </div>
  );
}
