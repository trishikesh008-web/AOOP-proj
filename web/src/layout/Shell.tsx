import { useEffect, useMemo, useState } from 'react';
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { useInbox } from '../api/hooks';
import { useAuth } from '../auth/AuthProvider';
import { useStream } from '../realtime/StreamProvider';
import { initials } from '../lib/format';
import { ButtonLink } from '../ui/Button';

const THEME_KEY = 'slotsnap.theme';

function useTheme() {
  const [theme, setTheme] = useState<'light' | 'dark'>(() => {
    const stored = window.localStorage.getItem(THEME_KEY);
    if (stored === 'light' || stored === 'dark') return stored;
    return window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
  });

  useEffect(() => {
    document.documentElement.classList.toggle('dark', theme === 'dark');
    window.localStorage.setItem(THEME_KEY, theme);
  }, [theme]);

  return { theme, toggle: () => setTheme((current) => (current === 'dark' ? 'light' : 'dark')) };
}

const MEMBER_LINKS = [
  { to: '/', label: 'Book a court', end: true },
  { to: '/classes', label: 'Classes' },
  { to: '/bookings', label: 'My bookings' },
  { to: '/waitlist', label: 'Waitlist' },
  { to: '/membership', label: 'Membership' },
];

/** App frame: skip link, header navigation, live-status chip and footer. */
export function Shell() {
  const { session, isAuthenticated, isAdmin, logout } = useAuth();
  const { state } = useStream();
  const { theme, toggle } = useTheme();
  const [menuOpen, setMenuOpen] = useState(false);
  const navigate = useNavigate();
  const location = useLocation();
  const inbox = useInbox(isAuthenticated);
  const unread = inbox.data?.unread ?? 0;

  useEffect(() => setMenuOpen(false), [location.pathname]);

  const links = useMemo(
    () => (isAdmin ? [...MEMBER_LINKS, { to: '/admin', label: 'Admin' }] : MEMBER_LINKS),
    [isAdmin],
  );

  const navClass = ({ isActive }: { isActive: boolean }) =>
    [
      'rounded-lg px-3 py-2 text-sm font-medium transition-colors',
      isActive
        ? 'bg-brand-50 text-brand-800 dark:bg-brand-500/15 dark:text-brand-200'
        : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900 dark:text-slate-300 dark:hover:bg-slate-800 dark:hover:text-white',
    ].join(' ');

  return (
    <div className="flex min-h-dvh flex-col">
      <a
        href="#main"
        className="sr-only focus:not-sr-only focus:absolute focus:left-3 focus:top-3 focus:z-50 focus:rounded-lg focus:bg-brand-600 focus:px-4 focus:py-2 focus:text-white"
      >
        Skip to content
      </a>

      <header className="sticky top-0 z-30 border-b border-slate-200 bg-white/85 backdrop-blur dark:border-slate-800 dark:bg-slate-950/85">
        <div className="mx-auto flex max-w-6xl items-center gap-3 px-4 py-3">
          <NavLink to="/" className="flex items-center gap-2 font-bold tracking-tight">
            <span
              aria-hidden="true"
              className="flex h-8 w-8 items-center justify-center rounded-xl bg-brand-600 text-sm font-black text-white"
            >
              S
            </span>
            <span className="text-lg">SlotSnap</span>
          </NavLink>

          <nav aria-label="Main" className="ml-4 hidden items-center gap-1 lg:flex">
            {links.map((link) => (
              <NavLink key={link.to} to={link.to} end={link.end} className={navClass}>
                {link.label}
              </NavLink>
            ))}
          </nav>

          <div className="ml-auto flex items-center gap-2">
            {isAuthenticated && (
              <span
                className="hidden items-center gap-1.5 rounded-full bg-slate-100 px-2.5 py-1 text-xs font-medium text-slate-600 sm:inline-flex dark:bg-slate-800 dark:text-slate-300"
                title={
                  state === 'live'
                    ? 'Live updates are connected'
                    : 'Live updates are reconnecting'
                }
              >
                <span
                  aria-hidden="true"
                  className={`h-2 w-2 rounded-full ${
                    state === 'live'
                      ? 'bg-court-500'
                      : state === 'connecting'
                        ? 'animate-pulse bg-amber-500'
                        : 'bg-slate-400'
                  }`}
                />
                {state === 'live' ? 'Live' : state === 'connecting' ? 'Connecting' : 'Offline'}
              </span>
            )}

            <button
              type="button"
              onClick={toggle}
              className="rounded-lg p-2 text-slate-600 hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-slate-800"
              aria-label={theme === 'dark' ? 'Switch to light theme' : 'Switch to dark theme'}
            >
              <span aria-hidden="true">{theme === 'dark' ? '☀' : '☾'}</span>
            </button>

            {isAuthenticated ? (
              <>
                <NavLink
                  to="/notifications"
                  className="relative rounded-lg p-2 text-slate-600 hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-slate-800"
                  aria-label={unread > 0 ? `Notifications, ${unread} unread` : 'Notifications'}
                >
                  <span aria-hidden="true">🔔</span>
                  {unread > 0 && (
                    <span className="absolute -right-0.5 -top-0.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-rose-600 px-1 text-[10px] font-bold text-white">
                      {unread > 9 ? '9+' : unread}
                    </span>
                  )}
                </NavLink>

                <NavLink
                  to="/profile"
                  className="hidden items-center gap-2 rounded-full border border-slate-200 py-1 pl-1 pr-3 text-sm font-medium hover:bg-slate-100 sm:flex dark:border-slate-700 dark:hover:bg-slate-800"
                  aria-label="Your profile"
                >
                  <span
                    aria-hidden="true"
                    className="flex h-6 w-6 items-center justify-center rounded-full bg-brand-600 text-[10px] font-bold text-white"
                  >
                    {initials(session?.fullName ?? 'S')}
                  </span>
                  <span className="max-w-24 truncate">{session?.fullName?.split(' ')[0]}</span>
                </NavLink>

                <button
                  type="button"
                  onClick={async () => {
                    await logout();
                    navigate('/login');
                  }}
                  className="hidden rounded-lg px-3 py-2 text-sm font-medium text-slate-600 hover:bg-slate-100 sm:block dark:text-slate-300 dark:hover:bg-slate-800"
                >
                  Sign out
                </button>
              </>
            ) : (
              <>
                <ButtonLink to="/login" variant="ghost" size="sm">
                  Sign in
                </ButtonLink>
                <ButtonLink to="/login?mode=register" size="sm">
                  Join
                </ButtonLink>
              </>
            )}

            <button
              type="button"
              onClick={() => setMenuOpen((open) => !open)}
              aria-expanded={menuOpen}
              aria-controls="mobile-nav"
              className="rounded-lg p-2 text-slate-700 hover:bg-slate-100 lg:hidden dark:text-slate-200 dark:hover:bg-slate-800"
            >
              <span aria-hidden="true">{menuOpen ? '✕' : '☰'}</span>
              <span className="sr-only">Menu</span>
            </button>
          </div>
        </div>

        {menuOpen && (
          <nav
            id="mobile-nav"
            aria-label="Mobile"
            className="border-t border-slate-200 px-4 py-2 lg:hidden dark:border-slate-800"
          >
            <ul className="flex flex-col">
              {links.map((link) => (
                <li key={link.to}>
                  <NavLink
                    to={link.to}
                    end={link.end}
                    className={({ isActive }) => `${navClass({ isActive })} block`}
                  >
                    {link.label}
                  </NavLink>
                </li>
              ))}
              {isAuthenticated && (
                <>
                  <li>
                    <NavLink to="/notifications" className={navClass}>
                      Notifications
                    </NavLink>
                  </li>
                  <li>
                    <NavLink to="/profile" className={navClass}>
                      Profile and preferences
                    </NavLink>
                  </li>
                  <li>
                    <button
                      type="button"
                      onClick={async () => {
                        await logout();
                        navigate('/login');
                      }}
                      className="w-full rounded-lg px-3 py-2 text-left text-sm font-medium text-slate-600 hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-slate-800"
                    >
                      Sign out
                    </button>
                  </li>
                </>
              )}
            </ul>
          </nav>
        )}
      </header>

      <main id="main" className="mx-auto w-full max-w-6xl flex-1 px-4 py-6 sm:py-8">
        <Outlet />
      </main>

      <footer className="border-t border-slate-200 px-4 py-6 text-sm text-slate-500 dark:border-slate-800 dark:text-slate-400">
        <div className="mx-auto flex max-w-6xl flex-col gap-1 sm:flex-row sm:items-center sm:justify-between">
          <p>SlotSnap · sports courts, classes and trainers in Bengaluru.</p>
          <p>Prices in INR. Times shown in Asia/Kolkata.</p>
        </div>
      </footer>
    </div>
  );
}
