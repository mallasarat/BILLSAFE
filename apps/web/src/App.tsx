import { lazy, Suspense, useState } from 'react';
import { Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { domAnimation, LazyMotion, MotionConfig } from 'framer-motion';
import { Lock } from 'lucide-react';
import { AppLayout, PublicLayout } from './components/Layout';
import { ErrorBoundary } from './components/ErrorBoundary';
import { RouteSkeleton } from './components/ui/Skeleton';
import { SplashScreen } from './components/ui/SplashScreen';
import { ToastProvider } from './components/ui/Toast';
import { TopProgressBar } from './components/ui/TopProgressBar';
import { useBillSafe } from './lib/store';
import { I18nProvider } from './lib/i18n';
import { isAppLockEnabled, verifyAppLockPin } from './lib/appLock';
import { LandingPage } from './pages/LandingPage';

const GstinToolPage = lazy(() => import('./pages/GstinToolPage').then((m) => ({ default: m.GstinToolPage })));
const LifespanToolPage = lazy(() => import('./pages/LifespanToolPage').then((m) => ({ default: m.LifespanToolPage })));
const ComplaintToolPage = lazy(() => import('./pages/ComplaintToolPage').then((m) => ({ default: m.ComplaintToolPage })));
const BrandGuideListPage = lazy(() => import('./pages/BrandGuideListPage').then((m) => ({ default: m.BrandGuideListPage })));
const BrandGuidePage = lazy(() => import('./pages/BrandGuidePage').then((m) => ({ default: m.BrandGuidePage })));
const PrivacyPage = lazy(() => import('./pages/PrivacyPage').then((m) => ({ default: m.PrivacyPage })));
const AuthPage = lazy(() => import('./pages/AuthPage').then((m) => ({ default: m.AuthPage })));
const HomePage = lazy(() => import('./pages/HomePage').then((m) => ({ default: m.HomePage })));
const InboxPage = lazy(() => import('./pages/InboxPage').then((m) => ({ default: m.InboxPage })));
const VaultPage = lazy(() => import('./pages/VaultPage').then((m) => ({ default: m.VaultPage })));
const AddAssetPage = lazy(() => import('./pages/AddAssetPage').then((m) => ({ default: m.AddAssetPage })));
const AssetDetailPage = lazy(() => import('./pages/AssetDetailPage').then((m) => ({ default: m.AssetDetailPage })));
const ClaimsPage = lazy(() => import('./pages/ClaimsPage').then((m) => ({ default: m.ClaimsPage })));
const SettingsPage = lazy(() => import('./pages/SettingsPage').then((m) => ({ default: m.SettingsPage })));
const SomethingBrokePage = lazy(() => import('./pages/SomethingBrokePage').then((m) => ({ default: m.SomethingBrokePage })));

function AppLockGate({ children }: { children: React.ReactNode }) {
  const [locked, setLocked] = useState(() => isAppLockEnabled());
  const [pin, setPin] = useState('');
  const [error, setError] = useState<string | null>(null);

  if (!locked) return <>{children}</>;

  const handleUnlock = async (e: React.FormEvent) => {
    e.preventDefault();
    const ok = await verifyAppLockPin(pin);
    if (ok) {
      setLocked(false);
      setPin('');
      setError(null);
    } else {
      setError('Incorrect PIN. Please try again.');
    }
  };

  return (
    <div className="mx-auto my-20 max-w-sm rounded-[6px] border border-ink bg-surface p-7 space-y-4">
      <div className="flex items-center gap-2.5 text-ink">
        <Lock className="h-4 w-4 shrink-0" />
        <h1 className="font-display text-lg font-bold">BillSafe is locked</h1>
      </div>
      <p className="text-xs text-ink-muted leading-relaxed">
        Enter your local PIN to open your household vault.
      </p>
      <form onSubmit={(e) => void handleUnlock(e)} className="space-y-3">
        <input
          type="password"
          inputMode="numeric"
          autoComplete="off"
          value={pin}
          onChange={(e) => setPin(e.target.value)}
          placeholder="4–8 digit PIN"
          className="bs-input tabular-nums"
        />
        {error && <p className="text-xs font-medium text-vermilion-text">{error}</p>}
        <button type="submit" className="bs-btn-primary w-full">Unlock</button>
      </form>
    </div>
  );
}

function ProtectedApp({ children }: { children: React.ReactNode }) {
  const { loading, isAuthenticated, vaultLoadError, refreshData, signOut } = useBillSafe();
  const location = useLocation();

  if (loading) {
    return (
      <AppLayout>
        <RouteSkeleton pathname={location.pathname} />
      </AppLayout>
    );
  }
  if (!isAuthenticated) {
    return <Navigate to="/auth" replace />;
  }
  if (vaultLoadError) {
    return (
      <AppLayout>
        <div
          role="alert"
          className="mx-auto my-12 max-w-lg rounded-[6px] border border-vermilion-border bg-surface p-7 space-y-4"
        >
          <div className="space-y-1.5">
            <p className="bs-eyebrow text-vermilion-text">Sync error</p>
            <h1 className="font-display text-xl font-bold text-ink">
              Could not load your vault
            </h1>
            <p className="text-sm leading-relaxed text-ink-muted">{vaultLoadError}</p>
          </div>
          <div className="flex flex-wrap gap-2.5">
            <button type="button" onClick={() => void refreshData()} className="bs-btn-primary">
              Retry loading
            </button>
            <button type="button" onClick={() => void signOut()} className="bs-btn-secondary">
              Sign out
            </button>
          </div>
        </div>
      </AppLayout>
    );
  }
  return <AppLayout>{children}</AppLayout>;
}

function LazyFallback() {
  const location = useLocation();
  return <RouteSkeleton pathname={location.pathname} />;
}

function AppShell() {
  const { loading } = useBillSafe();

  return (
    <>
      <TopProgressBar active={loading} />
      <SplashScreen ready={!loading} />
      <Suspense fallback={<LazyFallback />}>
        <Routes>
          {/* Public SEO & micro-tool routes (no login required) */}
          <Route path="/" element={<PublicLayout><LandingPage /></PublicLayout>} />
          <Route path="/tools/gstin-check" element={<PublicLayout><GstinToolPage /></PublicLayout>} />
          <Route path="/tools/lifespan-analyzer" element={<PublicLayout><LifespanToolPage /></PublicLayout>} />
          <Route path="/tools/complaint-letter" element={<PublicLayout><ComplaintToolPage /></PublicLayout>} />
          <Route path="/guides/warranties" element={<PublicLayout><BrandGuideListPage /></PublicLayout>} />
          <Route path="/guides/warranties/:brand" element={<PublicLayout><BrandGuidePage /></PublicLayout>} />
          <Route path="/privacy" element={<PublicLayout><PrivacyPage /></PublicLayout>} />
          <Route path="/auth" element={<PublicLayout><AuthPage /></PublicLayout>} />

          {/* Authenticated App Routes */}
          <Route path="/app" element={<AppLockGate><ProtectedApp><HomePage /></ProtectedApp></AppLockGate>} />
          <Route path="/app/inbox" element={<AppLockGate><ProtectedApp><InboxPage /></ProtectedApp></AppLockGate>} />
          <Route path="/app/vault" element={<AppLockGate><ProtectedApp><VaultPage /></ProtectedApp></AppLockGate>} />
          <Route path="/app/add" element={<AppLockGate><ProtectedApp><AddAssetPage /></ProtectedApp></AppLockGate>} />
          <Route path="/app/assets/:id" element={<AppLockGate><ProtectedApp><AssetDetailPage /></ProtectedApp></AppLockGate>} />
          <Route path="/app/something-broke" element={<AppLockGate><ProtectedApp><SomethingBrokePage /></ProtectedApp></AppLockGate>} />
          <Route path="/app/claims" element={<AppLockGate><ProtectedApp><ClaimsPage /></ProtectedApp></AppLockGate>} />
          <Route path="/app/settings" element={<AppLockGate><ProtectedApp><SettingsPage /></ProtectedApp></AppLockGate>} />

          {/* Fallback */}
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </Suspense>
    </>
  );
}

export function App() {
  return (
    <I18nProvider>
      <MotionConfig reducedMotion="user">
        <LazyMotion features={domAnimation}>
          <ToastProvider>
            <ErrorBoundary>
              <AppShell />
            </ErrorBoundary>
          </ToastProvider>
        </LazyMotion>
      </MotionConfig>
    </I18nProvider>
  );
}
