import { useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { ApiError } from '../api/http';
import { useAuth } from '../auth/AuthProvider';
import { Button } from '../ui/Button';
import { TextInput } from '../ui/Field';
import { useToast } from '../ui/Toast';

const DEMO_ACCOUNTS = [
  { label: 'Member (Elite)', email: 'priya@slotsnap.local', password: 'Member@12345' },
  { label: 'Member (Premium)', email: 'arjun@slotsnap.local', password: 'Member@12345' },
  { label: 'Trainer', email: 'trainer@slotsnap.local', password: 'Trainer@12345' },
  { label: 'Admin', email: 'admin@slotsnap.local', password: 'Admin@12345' },
];

/** Sign in or create an account. The demo accounts fill the form in one click. */
export function LoginPage() {
  const [params] = useSearchParams();
  const [mode, setMode] = useState<'login' | 'register'>(
    params.get('mode') === 'register' ? 'register' : 'login',
  );
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [fullName, setFullName] = useState('');
  const [phone, setPhone] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [busy, setBusy] = useState(false);
  const { login, register } = useAuth();
  const navigate = useNavigate();
  const toast = useToast();

  const next = params.get('next') ?? '/';

  async function submit(event: React.FormEvent) {
    event.preventDefault();
    setError(null);
    setFieldErrors({});
    setBusy(true);
    try {
      const session =
        mode === 'login'
          ? await login(email.trim(), password)
          : await register({ email: email.trim(), password, fullName: fullName.trim(), phone });
      toast.show(`Welcome, ${session.fullName || 'player'}.`, 'success');
      navigate(next, { replace: true });
    } catch (caught) {
      if (caught instanceof ApiError) {
        setError(caught.message);
        const map: Record<string, string> = {};
        caught.fieldErrors.forEach((entry) => {
          map[entry.field] = entry.message;
        });
        setFieldErrors(map);
      } else {
        setError('We could not reach the server. Check that the API is running.');
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="mx-auto grid max-w-4xl gap-6 md:grid-cols-[1.1fr_0.9fr] md:items-start">
      <section className="surface p-6">
        <h1 className="text-2xl font-bold">
          {mode === 'login' ? 'Sign in to SlotSnap' : 'Create your SlotSnap account'}
        </h1>
        <p className="mt-1 text-sm text-slate-600 dark:text-slate-300">
          Book courts and classes, join waitlists and pay online.
        </p>

        <div className="mt-4 flex gap-1 rounded-xl bg-slate-100 p-1 dark:bg-slate-800">
          {(['login', 'register'] as const).map((option) => (
            <button
              key={option}
              type="button"
              onClick={() => setMode(option)}
              aria-pressed={mode === option}
              className={`flex-1 rounded-lg px-3 py-2 text-sm font-semibold ${
                mode === option
                  ? 'bg-white text-slate-900 shadow-sm dark:bg-slate-900 dark:text-white'
                  : 'text-slate-600 hover:text-slate-900 dark:text-slate-300 dark:hover:text-white'
              }`}
            >
              {option === 'login' ? 'Sign in' : 'Register'}
            </button>
          ))}
        </div>

        <form className="mt-5 space-y-4" onSubmit={submit} noValidate>
          {mode === 'register' && (
            <>
              <TextInput
                label="Full name"
                autoComplete="name"
                required
                value={fullName}
                onChange={(event) => setFullName(event.target.value)}
                error={fieldErrors.fullName}
              />
              <TextInput
                label="Phone (optional)"
                autoComplete="tel"
                inputMode="tel"
                value={phone}
                onChange={(event) => setPhone(event.target.value)}
                error={fieldErrors.phone}
              />
            </>
          )}
          <TextInput
            label="Email"
            type="email"
            autoComplete="email"
            required
            value={email}
            onChange={(event) => setEmail(event.target.value)}
            error={fieldErrors.email}
          />
          <TextInput
            label="Password"
            type="password"
            autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
            required
            minLength={8}
            value={password}
            onChange={(event) => setPassword(event.target.value)}
            hint={
              mode === 'register'
                ? 'At least 8 characters, with one letter and one digit.'
                : undefined
            }
            error={fieldErrors.password}
          />

          {error && (
            <p role="alert" className="rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-800 dark:bg-rose-950/40 dark:text-rose-200">
              {error}
            </p>
          )}

          <Button type="submit" loading={busy} className="w-full">
            {mode === 'login' ? 'Sign in' : 'Create account'}
          </Button>
        </form>
      </section>

      <section className="surface p-6">
        <h2 className="text-sm font-semibold uppercase tracking-wide text-slate-500 dark:text-slate-400">
          Demo accounts
        </h2>
        <p className="mt-1 text-sm text-slate-600 dark:text-slate-300">
          This build runs the seeded demo data. Pick an account to fill the form.
        </p>
        <ul className="mt-4 space-y-2">
          {DEMO_ACCOUNTS.map((account) => (
            <li key={account.email}>
              <button
                type="button"
                onClick={() => {
                  setMode('login');
                  setEmail(account.email);
                  setPassword(account.password);
                }}
                className="w-full rounded-xl border border-slate-200 px-3 py-2 text-left text-sm hover:border-brand-400 hover:bg-brand-50 dark:border-slate-700 dark:hover:border-brand-500 dark:hover:bg-brand-500/10"
              >
                <span className="block font-semibold">{account.label}</span>
                <span className="block text-xs text-slate-500 dark:text-slate-400">
                  {account.email}
                </span>
              </button>
            </li>
          ))}
        </ul>
        <p className="mt-4 text-xs text-slate-500 dark:text-slate-400">
          New accounts start without a membership. You can join Basic, Premium or Elite from the{' '}
          <Link to="/membership" className="underline">
            membership page
          </Link>
          .
        </p>
      </section>
    </div>
  );
}
