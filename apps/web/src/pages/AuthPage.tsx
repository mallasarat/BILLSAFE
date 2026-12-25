import { useState } from 'react';
import { Navigate, useNavigate } from 'react-router-dom';
import { ArrowRight, KeyRound, ShieldCheck, Sparkles } from 'lucide-react';
import { BrandMark } from '../components/BrandMark';
import { useBillSafe } from '../lib/store';
import { useToast } from '../components/ui/Toast';

type AuthMode = 'signin' | 'signup' | 'reset';

function mapFirebaseAuthError(err: unknown): string {
  const code =
    typeof err === 'object' && err !== null && 'code' in err
      ? String((err as { code?: string }).code)
      : '';
  switch (code) {
    case 'auth/invalid-credential':
    case 'auth/wrong-password':
    case 'auth/user-not-found':
      return 'Incorrect email or password.';
    case 'auth/email-already-in-use':
      return 'An account with this email already exists. Try signing in instead.';
    case 'auth/weak-password':
      return 'Password should be at least 6 characters.';
    case 'auth/invalid-email':
      return 'Please enter a valid email address.';
    case 'auth/too-many-requests':
      return 'Too many attempts. Please wait a moment and try again.';
    case 'auth/popup-closed-by-user':
      return 'Google sign-in popup was closed before finishing.';
    case 'auth/popup-blocked':
      return 'Popup was blocked by your browser. Please allow popups and try again.';
    case 'auth/unauthorized-domain':
      return 'This domain is not authorized in Firebase Auth yet. Add it under Authentication → Settings → Authorized domains.';
    default:
      return err instanceof Error ? err.message : 'Authentication failed. Please try again.';
  }
}

export function AuthPage() {
  const {
    isAuthenticated,
    enterDemoMode,
    signInWithEmail,
    signUpWithEmail,
    signInWithGoogle,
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

  const handleGoogleSignIn = async () => {
    setError(null);
    setResetSent(false);
    setSubmitting(true);
    try {
      await signInWithGoogle();
      showToast('Signed in with Google!');
      navigate('/app');
    } catch (err) {
      const msg = mapFirebaseAuthError(err);
      setError(msg);
      showToast({ message: msg, tone: 'error' });
    } finally {
      setSubmitting(false);
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setResetSent(false);
    setSubmitting(true);
    try {
      if (mode === 'reset') {
        await resetPassword(email);
        setResetSent(true);
        showToast('Password reset link sent to your inbox!');
      } else if (mode === 'signup') {
        await signUpWithEmail(email, password);
        showToast('Account created — synced with Cloudflare!');
        navigate('/app');
      } else {
        await signInWithEmail(email, password);
        showToast('Signed in — synced with Cloudflare!');
        navigate('/app');
      }
    } catch (err) {
      const msg = mapFirebaseAuthError(err);
      setError(msg);
      showToast({ message: msg, tone: 'error' });
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="dot-grid py-12 sm:py-20 px-4">
      <div className="mx-auto max-w-md">
        <div className="bento-card-pop p-6 sm:p-8">
          <div className="flex flex-col items-center text-center">
            <BrandMark className="h-14 w-14" />
            <h1 className="mt-4 font-display text-2xl font-extrabold tracking-tight text-ink">
              {mode === 'signup' ? 'Create Account' : mode === 'reset' ? 'Reset Password' : 'Sign in to Bill'}
              {mode === 'signin' && (
                <>
                  <span className="text-brand-600">Safe</span>
                  <span className="text-pop-orange">.</span>
                </>
              )}
            </h1>
            <p className="mt-1.5 text-sm text-ink-muted">
              Sign in with Firebase Auth. Your bills sync securely to Cloudflare D1 &amp; R2. Zero ads.
            </p>
          </div>

          {mode !== 'reset' && (
            <div className="mt-6 grid grid-cols-2 rounded-2xl bg-canvas p-1 border border-line">
              <button
                type="button"
                onClick={() => {
                  setMode('signin');
                  setError(null);
                }}
                className={`rounded-xl py-2 text-xs font-bold transition-all ${
                  mode === 'signin' ? 'bg-white text-ink shadow-sm' : 'text-ink-muted hover:text-ink'
                }`}
              >
                Sign In
              </button>
              <button
                type="button"
                onClick={() => {
                  setMode('signup');
                  setError(null);
                }}
                className={`rounded-xl py-2 text-xs font-bold transition-all ${
                  mode === 'signup' ? 'bg-white text-ink shadow-sm' : 'text-ink-muted hover:text-ink'
                }`}
              >
                Create Account
              </button>
            </div>
          )}

          {resetSent ? (
            <div className="mt-6 rounded-2xl border border-brand-200 bg-tint-mint p-5 text-center text-sm text-brand-900">
              <span className="mx-auto flex h-11 w-11 items-center justify-center rounded-2xl bg-brand-600/15 text-brand-700">
                <KeyRound className="h-5 w-5" />
              </span>
              <p className="mt-3 font-display font-extrabold text-ink">Check your inbox</p>
              <p className="mt-1 text-xs text-ink-muted">
                We sent a password reset link to <strong className="text-ink">{email}</strong>.
              </p>
              <button
                type="button"
                onClick={() => {
                  setMode('signin');
                  setResetSent(false);
                }}
                className="mt-4 bs-btn-secondary w-full !py-2.5 !text-xs"
              >
                Back to Sign In
              </button>
            </div>
          ) : (
            <form onSubmit={handleSubmit} className="mt-5 space-y-4">
              <div>
                <label htmlFor="auth-email" className="block text-xs font-bold text-ink mb-1.5">
                  Email Address
                </label>
                <input
                  id="auth-email"
                  type="email"
                  required
                  autoComplete="email"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="you@gmail.com"
                  className="bs-input"
                />
              </div>

              {mode !== 'reset' && (
                <div>
                  <div className="flex items-center justify-between mb-1.5">
                    <label htmlFor="auth-password" className="block text-xs font-bold text-ink">
                      Password
                    </label>
                    {mode === 'signin' && (
                      <button
                        type="button"
                        onClick={() => {
                          setMode('reset');
                          setError(null);
                        }}
                        className="text-[11px] font-bold text-brand-700 hover:underline"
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
                <p className="rounded-xl bg-tint-coral border border-rose-200 px-3 py-2 text-xs font-medium text-rose-800">
                  {error}
                </p>
              )}

              <button type="submit" disabled={submitting} className="bs-btn-dark w-full !py-3">
                {submitting
                  ? 'Please wait…'
                  : mode === 'signup'
                    ? 'Create Account & Open Vault'
                    : mode === 'reset'
                      ? 'Send Reset Link'
                      : 'Sign In & Open Vault'}
                <ArrowRight className="h-4 w-4 text-mint" />
              </button>

              {mode === 'reset' && (
                <button
                  type="button"
                  onClick={() => {
                    setMode('signin');
                    setError(null);
                  }}
                  className="bs-btn-secondary w-full !py-2.5 !text-xs"
                >
                  Back to Sign In
                </button>
              )}
            </form>
          )}

          <div className="mt-6 space-y-3 border-t border-line pt-5">
            {mode !== 'reset' && (
              <button
                type="button"
                disabled={submitting}
                onClick={() => void handleGoogleSignIn()}
                className="bs-btn-secondary w-full !py-3 !text-xs font-bold flex items-center justify-center gap-2"
              >
                <svg className="h-4 w-4 shrink-0" viewBox="0 0 24 24" aria-hidden="true">
                  <path
                    fill="#4285F4"
                    d="M22.56 12.25c0-.78-.07-1.53-.2-2.25H12v4.26h5.92c-.26 1.37-1.04 2.53-2.21 3.31v2.77h3.57c2.08-1.92 3.28-4.74 3.28-8.09z"
                  />
                  <path
                    fill="#34A853"
                    d="M12 23c2.97 0 5.46-.98 7.28-2.66l-3.57-2.77c-.98.66-2.23 1.06-3.71 1.06-2.86 0-5.29-1.93-6.16-4.53H2.18v2.84C3.99 20.53 7.7 23 12 23z"
                  />
                  <path
                    fill="#FBBC05"
                    d="M5.84 14.09c-.22-.66-.35-1.36-.35-2.09s.13-1.43.35-2.09V7.07H2.18C1.43 8.55 1 10.22 1 12s.43 3.45 1.18 4.93l2.85-2.22.81-.62z"
                  />
                  <path
                    fill="#EA4335"
                    d="M12 5.38c1.62 0 3.06.56 4.21 1.64l3.15-3.15C17.45 2.09 14.97 1 12 1 7.7 1 3.99 3.47 2.18 7.07l3.66 2.84c.87-2.6 3.3-4.53 6.16-4.53z"
                  />
                </svg>
                Continue with Google
              </button>
            )}
            <button
              type="button"
              onClick={() => {
                enterDemoMode();
                showToast('Demo vault loaded (5 sample assets)');
                navigate('/app');
              }}
              className="bs-btn-lime w-full !py-3 !text-xs"
            >
              <Sparkles className="h-3.5 w-3.5 text-ink" />
              Explore Local Demo Vault (5 Sample Assets)
            </button>
            <p className="mt-1 flex items-center justify-center gap-1.5 text-[11px] font-medium text-ink-muted">
              <ShieldCheck className="h-3.5 w-3.5 text-brand-600 shrink-0" />
              Secured with Firebase Auth + Cloudflare D1 &amp; R2 isolation
            </p>
          </div>
        </div>
      </div>
    </div>
  );
}
