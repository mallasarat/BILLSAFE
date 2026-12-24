import { Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { domAnimation, LazyMotion, MotionConfig } from 'framer-motion';
import { AppLayout, PublicLayout } from './components/Layout';
import { RouteSkeleton } from './components/ui/Skeleton';
import { SplashScreen } from './components/ui/SplashScreen';
import { ToastProvider } from './components/ui/Toast';
import { TopProgressBar } from './components/ui/TopProgressBar';
import { useState } from 'react';
import { Lock } from 'lucide-react';
import { useBillSafe } from './lib/store';
import { I18nProvider } from './lib/i18n';
import { isAppLockEnabled, verifyAppLockPin } from './lib/appLock';
import { LandingPage } from './pages/LandingPage';
import { GstinToolPage } from './pages/GstinToolPage';
import { LifespanToolPage } from './pages/LifespanToolPage';
import { ComplaintToolPage } from './pages/ComplaintToolPage';
import { BrandGuideListPage } from './pages/BrandGuideListPage';
import { BrandGuidePage } from './pages/BrandGuidePage';
import { PrivacyPage } from './pages/PrivacyPage';
import { AuthPage } from './pages/AuthPage';
import { HomePage } from './pages/HomePage';
import { VaultPage } from './pages/VaultPage';
import { AddAssetPage } from './pages/AddAssetPage';
import { AssetDetailPage } from './pages/AssetDetailPage';
import { ClaimsPage } from './pages/ClaimsPage';
import { SettingsPage } from './pages/SettingsPage';
import { SomethingBrokePage } from './pages/SomethingBrokePage';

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
    <div className="mx-auto my-20 max-w-sm rounded-3xl border border-line bg-white p-6 shadow-sm space-y-4">
      <div className="flex items-center gap-2 text-ink">
        <Lock className="h-5 w-5" />
        <h1 className="font-display text-lg font-extrabold">BillSafe is locked</h1>
      </div>
      <p className="text-xs text-ink-muted">Enter your local PIN to open your household vault.</p>
      <form onSubmit={(e) => void handleUnlock(e)} className="space-y-3">
        <input
          type="password"
          inputMode="numeric"
          autoComplete="off"
          value={pin}
          onChange={(e) => setPin(e.target.value)}
          placeholder="4–8 digit PIN"
          className="bs-input"
        />
        {error && <p className="text-xs font-semibold text-rose-700">{error}</p>}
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
          className="mx-auto my-12 max-w-lg rounded-3xl border border-rose-200 bg-white p-6 shadow-sm space-y-4"
        >
          <div className="space-y-1">
            <h1 className="font-display text-xl font-extrabold text-ink">
              Could not load your vault
            </h1>
            <p className="text-sm leading-relaxed text-ink-muted">{vaultLoadError}</p>
          </div>
          <div className="flex flex-wrap gap-2.5">
            <button type="button" onClick={() => void refreshData()} className="bs-btn-primary">
              Retry Loading
            </button>
            <button type="button" onClick={() => void signOut()} className="bs-btn-secondary">
              Sign Out
            </button>
          </div>
        </div>
      </AppLayout>
    );
  }
  return <AppLayout>{children}</AppLayout>;
}

function AppShell() {
  const { loading } = useBillSafe();

  return (
    <>
      <TopProgressBar active={loading} />
      <SplashScreen ready={!loading} />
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
        <Route path="/app/vault" element={<AppLockGate><ProtectedApp><VaultPage /></ProtectedApp></AppLockGate>} />
        <Route path="/app/add" element={<AppLockGate><ProtectedApp><AddAssetPage /></ProtectedApp></AppLockGate>} />
        <Route path="/app/assets/:id" element={<AppLockGate><ProtectedApp><AssetDetailPage /></ProtectedApp></AppLockGate>} />
        <Route path="/app/something-broke" element={<AppLockGate><ProtectedApp><SomethingBrokePage /></ProtectedApp></AppLockGate>} />
        <Route path="/app/claims" element={<AppLockGate><ProtectedApp><ClaimsPage /></ProtectedApp></AppLockGate>} />
        <Route path="/app/settings" element={<AppLockGate><ProtectedApp><SettingsPage /></ProtectedApp></AppLockGate>} />

        {/* Fallback */}
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </>
  );
}

export function App() {
  return (
    <I18nProvider>
      <MotionConfig reducedMotion="user">
        <LazyMotion features={domAnimation}>
          <ToastProvider>
            <AppShell />
          </ToastProvider>
        </LazyMotion>
      </MotionConfig>
    </I18nProvider>
  );
}
