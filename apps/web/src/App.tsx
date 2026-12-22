import { Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { domAnimation, LazyMotion, MotionConfig } from 'framer-motion';
import { AppLayout, PublicLayout } from './components/Layout';
import { RouteSkeleton } from './components/ui/Skeleton';
import { SplashScreen } from './components/ui/SplashScreen';
import { ToastProvider } from './components/ui/Toast';
import { TopProgressBar } from './components/ui/TopProgressBar';
import { useBillSafe } from './lib/store';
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

function ProtectedApp({ children }: { children: React.ReactNode }) {
  const { loading, isAuthenticated } = useBillSafe();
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
        <Route path="/app" element={<ProtectedApp><HomePage /></ProtectedApp>} />
        <Route path="/app/vault" element={<ProtectedApp><VaultPage /></ProtectedApp>} />
        <Route path="/app/add" element={<ProtectedApp><AddAssetPage /></ProtectedApp>} />
        <Route path="/app/assets/:id" element={<ProtectedApp><AssetDetailPage /></ProtectedApp>} />
        <Route path="/app/claims" element={<ProtectedApp><ClaimsPage /></ProtectedApp>} />
        <Route path="/app/settings" element={<ProtectedApp><SettingsPage /></ProtectedApp>} />

        {/* Fallback */}
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </>
  );
}

export function App() {
  return (
    <MotionConfig reducedMotion="user">
      <LazyMotion features={domAnimation}>
        <ToastProvider>
          <AppShell />
        </ToastProvider>
      </LazyMotion>
    </MotionConfig>
  );
}
