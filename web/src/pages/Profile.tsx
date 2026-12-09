import { useEffect, useState } from 'react';
import { useProfile, useProfileMutations } from '../api/hooks';
import { useAuth } from '../auth/AuthProvider';
import { formatDate, humanise } from '../lib/format';
import { Badge } from '../ui/Badge';
import { Button } from '../ui/Button';
import { Checkbox, TextInput } from '../ui/Field';
import { PageHeader } from '../ui/PageHeader';
import { ErrorState, LoadingPanel } from '../ui/States';
import { useToast } from '../ui/Toast';

/** Profile details, notification channels and membership summary. */
export function ProfilePage() {
  const profile = useProfile(true);
  const { updatePhone, updatePreferences } = useProfileMutations();
  const { session, logout } = useAuth();
  const toast = useToast();
  const [phone, setPhone] = useState('');
  const [channelError, setChannelError] = useState<string | undefined>();

  useEffect(() => {
    if (profile.data) setPhone(profile.data.phone ?? '');
  }, [profile.data]);

  return (
    <div className="mx-auto max-w-3xl">
      <PageHeader
        title="Profile"
        description="Your contact details and how SlotSnap reaches you."
        actions={<Badge tone="brand">{humanise(session?.role ?? 'MEMBER')}</Badge>}
      />

      {profile.isPending && <LoadingPanel lines={2} />}
      {profile.isError && (
        <ErrorState message="Your profile did not load." onRetry={() => void profile.refetch()} />
      )}

      {profile.data && (
        <div className="space-y-5">
          <section className="surface p-5" aria-labelledby="details-heading">
            <h2 id="details-heading" className="text-base font-semibold">
              Details
            </h2>
            <dl className="mt-3 grid gap-3 sm:grid-cols-2">
              <div>
                <dt className="text-xs uppercase tracking-wide text-slate-500 dark:text-slate-400">
                  Name
                </dt>
                <dd className="font-medium">{profile.data.fullName}</dd>
              </div>
              <div>
                <dt className="text-xs uppercase tracking-wide text-slate-500 dark:text-slate-400">
                  Email
                </dt>
                <dd className="flex items-center gap-2 font-medium">
                  {profile.data.email}
                  <Badge tone={profile.data.emailVerified ? 'ok' : 'warn'}>
                    {profile.data.emailVerified ? 'Verified' : 'Not verified'}
                  </Badge>
                </dd>
              </div>
              <div>
                <dt className="text-xs uppercase tracking-wide text-slate-500 dark:text-slate-400">
                  Time zone
                </dt>
                <dd className="font-medium">{profile.data.timezone}</dd>
              </div>
              <div>
                <dt className="text-xs uppercase tracking-wide text-slate-500 dark:text-slate-400">
                  Plan
                </dt>
                <dd className="font-medium">
                  {profile.data.membership.active
                    ? `${humanise(profile.data.membership.tier)} until ${formatDate(
                        profile.data.membership.expiresAt ?? '',
                      )}`
                    : 'No active plan'}
                </dd>
              </div>
            </dl>

            <form
              className="mt-4 flex flex-wrap items-end gap-3"
              onSubmit={(event) => {
                event.preventDefault();
                updatePhone.mutate(phone, {
                  onSuccess: () => toast.show('Phone number saved.', 'success'),
                  onError: (error: Error) => toast.show(error.message, 'error'),
                });
              }}
            >
              <TextInput
                label="Phone"
                inputMode="tel"
                autoComplete="tel"
                value={phone}
                onChange={(event) => setPhone(event.target.value)}
                hint="Used for booking reminders. Optional."
                className="w-full sm:w-56"
              />
              <Button type="submit" variant="secondary" loading={updatePhone.isPending}>
                Save
              </Button>
            </form>
          </section>

          <section className="surface p-5" aria-labelledby="channels-heading">
            <h2 id="channels-heading" className="text-base font-semibold">
              Notification channels
            </h2>
            <p className="mt-1 text-sm text-slate-600 dark:text-slate-300">
              In-app messages are always on. Choose whether email and push copies are sent too.
            </p>
            <div className="mt-3 space-y-3">
              <Checkbox
                label="Email"
                description="Booking confirmations, receipts and waitlist offers."
                checked={profile.data.emailOptIn}
                onChange={(next) => {
                  setChannelError(undefined);
                  updatePreferences.mutate(
                    { emailOptIn: next, pushOptIn: profile.data.pushOptIn },
                    {
                      onSuccess: () => toast.show('Email preference saved.', 'success'),
                      onError: (error: Error) => setChannelError(error.message),
                    },
                  );
                }}
              />
              <Checkbox
                label="Push"
                description="Mobile app alerts for holds and promotions."
                checked={profile.data.pushOptIn}
                onChange={(next) => {
                  setChannelError(undefined);
                  updatePreferences.mutate(
                    { emailOptIn: profile.data.emailOptIn, pushOptIn: next },
                    {
                      onSuccess: () => toast.show('Push preference saved.', 'success'),
                      onError: (error: Error) => setChannelError(error.message),
                    },
                  );
                }}
              />
              {channelError && (
                <p role="alert" className="text-sm text-rose-600">
                  {channelError}
                </p>
              )}
            </div>
          </section>

          <section className="surface p-5" aria-labelledby="session-heading">
            <h2 id="session-heading" className="text-base font-semibold">
              Session
            </h2>
            <p className="mt-1 text-sm text-slate-600 dark:text-slate-300">
              You are signed in as {profile.data.email}.
            </p>
            <Button
              variant="secondary"
              className="mt-3"
              onClick={() => {
                void logout();
              }}
            >
              Sign out
            </Button>
          </section>
        </div>
      )}
    </div>
  );
}
