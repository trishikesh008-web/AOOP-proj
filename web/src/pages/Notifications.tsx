import { useInbox, useNotificationMutations } from '../api/hooks';
import { formatDateTime, humanise } from '../lib/format';
import { Badge } from '../ui/Badge';
import { Button, ButtonLink } from '../ui/Button';
import { PageHeader } from '../ui/PageHeader';
import { EmptyState, ErrorState, LoadingPanel } from '../ui/States';
import { useToast } from '../ui/Toast';

/** In-app notification centre. */
export function NotificationsPage() {
  const inbox = useInbox(true);
  const { markRead, markAllRead } = useNotificationMutations();
  const toast = useToast();
  const unread = inbox.data?.unread ?? 0;

  return (
    <div>
      <PageHeader
        title="Notifications"
        description="Booking, waitlist, payment and membership messages. Email and push copies follow your profile preferences."
        actions={
          <>
            <ButtonLink to="/profile" variant="secondary" size="sm">
              Preferences
            </ButtonLink>
            <Button
              size="sm"
              disabled={unread === 0}
              loading={markAllRead.isPending}
              onClick={() =>
                markAllRead.mutate(undefined, {
                  onSuccess: () => toast.show('All messages are marked as read.', 'info'),
                })
              }
            >
              Mark all read {unread > 0 ? `(${unread})` : ''}
            </Button>
          </>
        }
      />

      {inbox.isPending && <LoadingPanel lines={3} />}
      {inbox.isError && (
        <ErrorState
          message="Your notifications did not load."
          onRetry={() => void inbox.refetch()}
        />
      )}
      {inbox.data && inbox.data.items.length === 0 && (
        <EmptyState
          title="No messages yet"
          description="Book a court or join a waitlist and the updates land here."
          icon="🔔"
        />
      )}

      <ul className="space-y-2">
        {(inbox.data?.items ?? []).map((item) => {
          const unreadItem = !item.readAt;
          return (
            <li
              key={item.id}
              className={`surface p-4 ${unreadItem ? 'border-l-4 border-l-brand-500' : ''}`}
            >
              <div className="flex flex-wrap items-center gap-2">
                <Badge tone={unreadItem ? 'brand' : 'muted'}>{humanise(item.template)}</Badge>
                <span className="text-xs text-slate-500 dark:text-slate-400">
                  {formatDateTime(item.createdAt)}
                </span>
                {unreadItem && <span className="sr-only">Unread</span>}
              </div>
              <h2 className="mt-1 text-base font-semibold">{item.subject}</h2>
              <p className="mt-1 whitespace-pre-line text-sm text-slate-600 dark:text-slate-300">
                {item.body}
              </p>
              {unreadItem && (
                <Button
                  variant="ghost"
                  size="sm"
                  className="mt-2"
                  loading={markRead.isPending}
                  onClick={() => markRead.mutate(item.id)}
                >
                  Mark as read
                </Button>
              )}
            </li>
          );
        })}
      </ul>
    </div>
  );
}
