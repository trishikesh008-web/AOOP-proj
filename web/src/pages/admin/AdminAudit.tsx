import { useAdminAudit } from '../../api/hooks';
import { formatDateTime } from '../../lib/format';
import { PageHeader } from '../../ui/PageHeader';
import { EmptyState, ErrorState, LoadingPanel } from '../../ui/States';

/** Append-only audit trail of admin and money-moving actions. */
export function AdminAuditPage() {
  const audit = useAdminAudit();

  return (
    <div>
      <PageHeader
        eyebrow="Admin"
        title="Audit log"
        description="The last 100 recorded actions, with the actor and the entity touched."
      />

      {audit.isPending && <LoadingPanel lines={4} />}
      {audit.isError && (
        <ErrorState message="The audit log did not load." onRetry={() => void audit.refetch()} />
      )}
      {audit.data && audit.data.length === 0 && <EmptyState title="No audit entries yet" />}

      {audit.data && audit.data.length > 0 && (
        <div className="surface overflow-x-auto">
          <table className="w-full min-w-[720px] text-left text-sm">
            <caption className="sr-only">Audit log entries</caption>
            <thead className="border-b border-slate-200 text-xs uppercase tracking-wide text-slate-500 dark:border-slate-800 dark:text-slate-400">
              <tr>
                <th scope="col" className="px-4 py-3">When</th>
                <th scope="col" className="px-4 py-3">Actor</th>
                <th scope="col" className="px-4 py-3">Action</th>
                <th scope="col" className="px-4 py-3">Entity</th>
                <th scope="col" className="px-4 py-3">Details</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {audit.data.map((entry) => (
                <tr key={entry.id}>
                  <td className="whitespace-nowrap px-4 py-2">{formatDateTime(entry.createdAt)}</td>
                  <td className="px-4 py-2">{entry.actorEmail ?? 'system'}</td>
                  <td className="px-4 py-2 font-medium">{entry.action}</td>
                  <td className="px-4 py-2 text-xs">
                    <span className="block">{entry.entityType}</span>
                    <span className="font-mono text-slate-500 dark:text-slate-400">
                      {entry.entityId}
                    </span>
                  </td>
                  <td className="max-w-xs truncate px-4 py-2 font-mono text-xs" title={entry.details}>
                    {entry.details}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
