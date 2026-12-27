import { useState } from 'react';
import { Navigate, useNavigate } from 'react-router-dom';
import { ArrowRight, KeyRound, ShieldCheck } from 'lucide-react';
import { BrandMark } from '../components/BrandMark';
import { useBillSafe } from '../lib/store';
import { useToast } from '../components/ui/Toast';

type AuthMode = 'signin' | 'signup' | 'reset';

function mapAuthError(err: unknown): string {
  const msg = err instanceof Error ? err.message : String(err ?? '');
  if (/invalid login credentials/i.test(msg)) {
    return 'Incorrect email or password.';
  }
  if (/email not confirmed/i.test(msg)) {
    return 'Please confirm your email address from the link we sent before signing in.';
  }
  if (/user already registered|already been registered/i.test(msg)) {
    return 'An account with this email already exists. Try signing in instead.';
  }
  if (/password should be at least/i.test(msg)) {
    return 'Password should be at least 6 characters.';
  }
  if (/invalid email|unable to validate email/i.test(msg)) {
    return 'Please enter a valid email address.';
  }
  if (/rate limit|too many requests/i.test(msg)) {
    return 'Too many attempts. Please wait a moment and try again.';
  }
  return msg || 'Authentication failed. Please try again.';
}

export function AuthPage() {
  const {
    isAuthenticated,
    enterDemoMode,
    signInWithEmail,
    signUpWithEmail,
    resetPassword,
  } = useBillSafe();
  const navigate = useNavigate();
  const { showToast } = useToast();

  const [mode, setMode] = useState<AuthMode>('signin');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [resetSent, setResetSent] = useState(false);
  const [submitting, setSubmitting] = useState(false);

  if (isAuthenticated) {
    return <Navigate to="/app" replace />;
  }

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setResetSent(false);
    setSubmitting(true);
    try {
      if (mode === 'reset') {
        await resetPassword(email);
        setResetSent(true);
        showToast('Password reset link sent');
      } else if (mode === 'signup') {
        await signUpWithEmail(email, password);
        showToast('Account created');
        navigate('/app');
      } else {
        await signInWithEmail(email, password);
        showToast('Signed in');
        navigate('/app');
      }
    } catch (err) {
      const msg = mapAuthError(err);
      setError(msg);
      showToast({ message: msg, tone: 'error' });
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="bg-canvas py-10 sm:py-16 px-4">
      <div className="mx-auto max-w-4xl grid lg:grid-cols-12 rounded-[6px] border border-dark overflow-hidden bg-surface">
        {/* Dark Editorial Brand Column (moodboard Welcome screen) */}
        <div className="lg:col-span-5 bg-dark text-ink-on-dark p-7 sm:p-9 flex flex-col justify-between gap-10">
          <div>
            <BrandMark variant="bare" className="h-12 w-12" />
            <h1 className="mt-7 font-display text-3xl sm:text-[34px] font-bold tracking-[-0.035em] leading-[1.06]">
              Your home has a story.{' '}
              <span className="text-vermilion">Keep it safe.</span>
            </h1>
            <p className="mt-4 text-sm text-[#B7B2A8] leading-relaxed">
              Every invoice, warranty date, serial number, and service contact — organized calmly in one private file.
            </p>
          </div>
          <div className="space-y-3 border-t border-dark-border pt-5 text-xs text-[#D9D6CE]">
            <div className="flex items-center gap-2">
              <span className="h-1.5 w-1.5 rounded-full bg-vermilion shrink-0" aria-hidden="true" />
              <span>Offline-first Android companion</span>
            </div>
            <div className="flex items-center gap-2">
              <span className="h-1.5 w-1.5 rounded-full bg-vermilion shrink-0" aria-hidden="true" />
              <span>Full ZIP export with real invoice files</span>
            </div>
            <div className="flex items-center gap-2">
              <span className="h-1.5 w-1.5 rounded-full bg-vermilion shrink-0" aria-hidden="true" />
              <span>Zero ads, zero tracking SDKs</span>
            </div>
          </div>
        </div>

        {/* Clean Soft White Auth Form */}
        <div className="lg:col-span-7 p-7 sm:p-10">
          <div className="border-b border-line pb-5">
            <p className="bs-eyebrow">Web Vault Access</p>
            <h2 className="mt-1.5 font-display text-2xl font-bold tracking-[-0.025em] text-ink">
              {mode === 'signup'
                ? 'Create account'
                : mode === 'reset'
                  ? 'Reset password'
                  : 'Sign in to BillSafe'}
            </h2>
            <p className="mt-1 text-sm text-ink-muted">
              Access your synced household bills, warranty dates, and claim documents.
            </p>
          </div>

          {mode !== 'reset' && (
            <div className="mt-6 grid grid-cols-2 border-b border-line">
              <button
                type="button"
                onClick={() => {
                  setMode('signin');
                  setError(null);
                }}
                className={`pb-2.5 text-xs font-semibold uppercase tracking-[0.08em] border-b-2 transition-colors ${
                  mode === 'signin'
                    ? 'border-vermilion text-ink'
                    : 'border-transparent text-ink-muted hover:text-ink'
                }`}
              >
                Sign in
              </button>
              <button
                type="button"
                onClick={() => {
                  setMode('signup');
                  setError(null);
                }}
                className={`pb-2.5 text-xs font-semibold uppercase tracking-[0.08em] border-b-2 transition-colors ${
                  mode === 'signup'
                    ? 'border-vermilion text-ink'
                    : 'border-transparent text-ink-muted hover:text-ink'
                }`}
              >
                Create account
              </button>
            </div>
          )}

          {resetSent ? (
            <div className="mt-6 rounded-[4px] border border-line bg-surface-subtle p-5 space-y-3">
              <div className="flex items-center gap-2 text-ink">
                <KeyRound className="h-4 w-4 shrink-0" />
                <p className="font-display text-sm font-semibold">Check your inbox</p>
              </div>
              <p className="text-xs text-ink-muted leading-relaxed">
                We sent a password reset link to <strong className="text-ink">{email}</strong>.
              </p>
              <button
                type="button"
                onClick={() => {
                  setMode('signin');
                  setResetSent(false);
                }}
                className="bs-btn-secondary w-full !text-xs"
              >
                Back to sign in
              </button>
            </div>
          ) : (
            <form onSubmit={handleSubmit} className="mt-6 space-y-4">
              <div>
                <label htmlFor="auth-email" className="block text-xs font-semibold text-ink mb-1.5">
                  Email address
                </label>
                <input
                  id="auth-email"
                  type="email"
                  required
                  autoComplete="email"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="you@example.com"
                  className="bs-input"
                />
              </div>

              {mode !== 'reset' && (
                <div>
                  <div className="flex items-center justify-between mb-1.5">
                    <label htmlFor="auth-password" className="block text-xs font-semibold text-ink">
                      Password
                    </label>
                    {mode === 'signin' && (
                      <button
                        type="button"
                        onClick={() => {
                          setMode('reset');
                          setError(null);
                        }}
                        className="text-xs font-medium text-ink-muted underline underline-offset-4 hover:text-ink"
                      >
                        Forgot password?
                      </button>
                    )}
                  </div>
                  <input
                    id="auth-password"
                    type="password"
                    required
                    minLength={6}
                    autoComplete={mode === 'signup' ? 'new-password' : 'current-password'}
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    placeholder="Minimum 6 characters"
                    className="bs-input"
                  />
                </div>
              )}

              {error && (
                <p
                  role="alert"
                  className="rounded-[4px] border border-vermilion-border bg-vermilion-soft px-3.5 py-2.5 text-xs font-medium text-vermilion-text"
                >
                  {error}
                </p>
              )}

              <button type="submit" disabled={submitting} className="bs-btn-accent w-full">
                {submitting
                  ? 'Please wait…'
                  : mode === 'signup'
                    ? 'Create account'
                    : mode === 'reset'
                      ? 'Send reset link'
                      : 'Sign in'}
                <ArrowRight className="h-4 w-4" />
              </button>

              {mode === 'reset' && (
                <button
                  type="button"
                  onClick={() => {
                    setMode('signin');
                    setError(null);
                  }}
                  className="bs-btn-secondary w-full !text-xs"
                >
                  Back to sign in
                </button>
              )}
            </form>
          )}

          <div className="mt-7 border-t border-line pt-5 space-y-3">
            <button
              type="button"
              onClick={() => {
                enterDemoMode();
                showToast('Demo vault loaded (5 sample items)');
                navigate('/app');
              }}
              className="bs-btn-secondary w-full !text-xs"
            >
              Explore local demo vault (5 sample items)
            </button>
            <p className="flex items-center justify-center gap-1.5 text-[11px] text-ink-muted">
              <ShieldCheck className="h-3.5 w-3.5 shrink-0" />
              Supabase Auth with row-level security
            </p>
          </div>
        </div>
      </div>
    </div>
  );
}
