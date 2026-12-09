import { Link } from 'react-router-dom';
import { ButtonLink } from '../ui/Button';

export function NotFoundPage() {
  return (
    <div className="surface mx-auto max-w-lg p-8 text-center">
      <p className="text-5xl font-black text-brand-600 dark:text-brand-300">404</p>
      <h1 className="mt-2 text-xl font-bold">This page does not exist</h1>
      <p className="mt-1 text-sm text-slate-600 dark:text-slate-300">
        The link may be old. Start again from the court catalogue.
      </p>
      <div className="mt-5 flex justify-center gap-2">
        <ButtonLink to="/">Book a court</ButtonLink>
        <ButtonLink to="/classes" variant="secondary">
          See classes
        </ButtonLink>
      </div>
      <p className="mt-4 text-xs text-slate-500 dark:text-slate-400">
        You can also <Link to="/login" className="underline">sign in</Link>.
      </p>
    </div>
  );
}
