import { useState } from 'react';
import { api } from '../../api/client';
import { useAdminDashboard } from '../../api/hooks';
import { money } from '../../lib/format';
import { Button } from '../../ui/Button';
import { BarChart, Heatmap, MeterBar } from '../../ui/charts';
import { PageHeader } from '../../ui/PageHeader';
import { ErrorState, LoadingPanel } from '../../ui/States';
import { useToast } from '../../ui/Toast';

function Kpi({ label, value, hint }: { label: string; value: string; hint?: string }) {
  return (
    <div className="surface p-4">
      <p className="text-xs font-semibold uppercase tracking-wide text-slate-500 dark:text-slate-400">
        {label}
      </p>
      <p className="mt-1 text-2xl font-black tabular-nums">{value}</p>
      {hint && <p className="text-xs text-slate-500 dark:text-slate-400">{hint}</p>}
    </div>
  );
}

/** Operational dashboard: today's numbers, revenue trend, utilisation and peak hours. */
export function AdminDashboardPage() {
  const dashboard = useAdminDashboard(true);
  const toast = useToast();
  const [exporting, setExporting] = useState(false);

  async function exportCsv() {
    setExporting(true);
    try {
      await api.admin.exportBookings();
      toast.show('Bookings CSV downloaded.', 'success');
    } catch (error) {
      toast.show((error as Error).message, 'error');
    } finally {
      setExporting(false);
    }
  }

  return (
    <div>
      <PageHeader
        eyebrow="Admin"
        title="Overview"
        description="Live view of bookings, revenue, court use and the waitlist. Figures refresh every minute."
        actions={
          <Button variant="secondary" size="sm" loading={exporting} onClick={exportCsv}>
            Export bookings CSV
          </Button>
        }
      />

      {dashboard.isPending && <LoadingPanel lines={3} />}
      {dashboard.isError && (
        <ErrorState
          message="The dashboard did not load."
          onRetry={() => void dashboard.refetch()}
        />
      )}

      {dashboard.data && (
        <div className="space-y-6">
          <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
            <Kpi label="Bookings today" value={String(dashboard.data.kpis.bookingsToday)} />
            <Kpi label="Revenue today" value={money(dashboard.data.kpis.revenueToday)} />
            <Kpi label="Active members" value={String(dashboard.data.kpis.activeMembers)} />
            <Kpi label="On waitlists" value={String(dashboard.data.kpis.waitlistedNow)} />
            <Kpi
              label="Cancellation rate"
              value={`${dashboard.data.kpis.cancellationRate}%`}
              hint="last 30 days"
            />
            <Kpi
              label="Court use"
              value={`${dashboard.data.kpis.utilisation}%`}
              hint="last 7 days"
            />
            <Kpi label="Outbox pending" value={String(dashboard.data.kpis.outboxPending)} />
            <Kpi
              label="Waitlist fill rate"
              value={`${dashboard.data.waitlist.fillRatePercent}%`}
              hint={`${dashboard.data.waitlist.promoted} of ${dashboard.data.waitlist.total} promoted`}
            />
          </div>

          <div className="grid gap-4 lg:grid-cols-2">
            <section className="surface p-5" aria-labelledby="revenue-heading">
              <h2 id="revenue-heading" className="text-base font-semibold">
                Revenue, last 14 days
              </h2>
              <div className="mt-3">
                <BarChart
                  caption="Captured revenue per day for the last 14 days"
                  data={dashboard.data.revenue.map((point) => ({
                    label: point.day.slice(5),
                    value: point.revenue,
                  }))}
                />
              </div>
              {dashboard.data.revenue.length === 0 && (
                <p className="text-sm text-slate-500 dark:text-slate-400">
                  No payments captured in this window.
                </p>
              )}
            </section>

            <section className="surface p-5" aria-labelledby="utilisation-heading">
              <h2 id="utilisation-heading" className="text-base font-semibold">
                Court utilisation
              </h2>
              <p className="mb-3 text-xs text-slate-500 dark:text-slate-400">
                Booked minutes against a 12-hour day, last 7 days.
              </p>
              <div className="space-y-3">
                {dashboard.data.utilisation.slice(0, 8).map((row) => (
                  <MeterBar
                    key={`${row.facility}-${row.court}`}
                    label={`${row.court} · ${row.facility}`}
                    value={row.utilisationPercent}
                    tone={row.utilisationPercent > 60 ? 'ok' : 'brand'}
                  />
                ))}
              </div>
            </section>
          </div>

          <section className="surface p-5" aria-labelledby="peak-heading">
            <h2 id="peak-heading" className="text-base font-semibold">
              Peak hours, last 30 days
            </h2>
            <div className="mt-3">
              <Heatmap cells={dashboard.data.peakHours} />
            </div>
          </section>

          <div className="grid gap-4 sm:grid-cols-2">
            <section className="surface p-5" aria-labelledby="cancel-heading">
              <h2 id="cancel-heading" className="text-base font-semibold">
                Cancellations
              </h2>
              <p className="mt-2 text-sm text-slate-600 dark:text-slate-300">
                {dashboard.data.cancellations.cancelled} cancelled of{' '}
                {dashboard.data.cancellations.total} bookings in 30 days (
                {dashboard.data.cancellations.ratePercent}%).
              </p>
              <div className="mt-3">
                <MeterBar
                  label="Cancellation rate"
                  value={dashboard.data.cancellations.ratePercent}
                  tone="warn"
                />
              </div>
            </section>
            <section className="surface p-5" aria-labelledby="waitlist-heading">
              <h2 id="waitlist-heading" className="text-base font-semibold">
                Waitlist health
              </h2>
              <p className="mt-2 text-sm text-slate-600 dark:text-slate-300">
                {dashboard.data.waitlist.promoted} seats passed to waitlisted members ·{' '}
                {dashboard.data.waitlist.skipped} offers skipped.
              </p>
              <div className="mt-3">
                <MeterBar
                  label="Fill rate"
                  value={dashboard.data.waitlist.fillRatePercent}
                  tone="ok"
                />
              </div>
            </section>
          </div>
        </div>
      )}
    </div>
  );
}
