import React, { useEffect, useState } from 'react';
import { Link, NavLink, useLocation } from 'react-router-dom';
import {
  ArrowUpRight,
  FileText,
  Home,
  Moon,
  Inbox,
  Plus,
  Scale,
  Settings,
  ShieldCheck,
  Sun,
  Wallet,
} from 'lucide-react';
import { BrandMark } from './BrandMark';
import { PageTransition } from './ui/MotionPrimitives';
import { useBillSafe } from '../lib/store';

// Primary public navigation stays focused; GSTIN Check & Repair vs Replace remain
// accessible contextually inside Add Bill / Asset Detail and via the footer.
const PUBLIC_LINKS = [
  { to: '/guides/warranties', label: 'Brand Guides', shortLabel: 'Brand Guides' },
  { to: '/tools/complaint-letter', label: 'Complaint PDF', shortLabel: 'Complaint PDF' },
];

function ThemeToggle() {
  const [dark, setDark] = useState(() => typeof document !== 'undefined' && document.documentElement.dataset.theme === 'dark');
  useEffect(() => {
    const observer = new MutationObserver(() => setDark(document.documentElement.dataset.theme === 'dark'));
    observer.observe(document.documentElement, { attributes: true, attributeFilter: ['data-theme'] });
    return () => observer.disconnect();
  }, []);
  return <button type="button" className="bs-theme-toggle" aria-label={dark ? 'Switch to light theme' : 'Switch to dark theme'} onClick={() => {
    const next = !dark;
    if (next) document.documentElement.dataset.theme = 'dark';
    else delete document.documentElement.dataset.theme;
    try { localStorage.setItem('billsafe_theme', next ? 'dark' : 'light'); } catch { /* storage is optional */ }
    setDark(next);
  }}>{dark ? <Sun size={17}/> : <Moon size={17}/>}</button>;
}

export function PublicLayout({ children }: { children: React.ReactNode }) {
  const { isAuthenticated } = useBillSafe();
  const location = useLocation();
  const isLanding = location.pathname === '/';

  return (
    <div className="min-h-screen flex flex-col bg-canvas text-ink">
      <a className="bs-skip-link" href="#main-content">Skip to content</a>
      <header className="sticky top-0 z-30 bs-header-band">
        <div className="mx-auto flex h-16 max-w-6xl items-center justify-between px-4 sm:px-6 lg:px-8">
          <Link to="/" className="flex items-center gap-3 shrink-0 group">
            <BrandMark className="h-8 w-8 transition-transform duration-200 group-hover:scale-[1.03]" />
            <div className="leading-none">
              <span className="font-display block text-[17px] font-bold tracking-[-0.03em] text-ink">
                BillSafe
              </span>
              <span className="hidden sm:block mt-0.5 text-[10px] font-semibold uppercase tracking-[0.14em] text-ink-muted">
                Household File · India
              </span>
            </div>
          </Link>

          <nav aria-label="Primary navigation" className="hidden md:flex items-center gap-7">
            {isLanding && <a className="text-xs font-semibold text-ink-muted hover:text-ink" href="#features">Features</a>}
            {PUBLIC_LINKS.map((link) => (
              <NavLink
                key={link.to}
                to={link.to}
                className={({ isActive }) =>
                  `relative py-1 text-xs font-semibold tracking-[0.02em] transition-colors ${
                    isActive
                      ? 'text-ink after:absolute after:inset-x-0 after:-bottom-[21px] after:h-[2px] after:bg-vermilion'
                      : 'text-ink-muted hover:text-ink'
                  }`
                }
              >
                {link.label}
              </NavLink>
            ))}
          </nav>

          <div className="flex items-center gap-2">
          <ThemeToggle />
          <Link
            to={isAuthenticated ? '/app' : '/auth'}
            className="bs-btn-accent !min-h-[38px] !px-4 !py-1.5 !text-xs sm:!text-[13px]"
          >
            {isAuthenticated ? 'Open Vault' : 'Open Web App'}
            <ArrowUpRight className="h-3.5 w-3.5" />
          </Link>
          </div>
        </div>

        {/* Mobile sub-navigation tuned to fit cleanly at 390px without clipping */}
        <nav
          aria-label="Mobile tools navigation"
          className="md:hidden border-t border-line px-4 py-2 flex items-center justify-between gap-2 overflow-x-auto no-scrollbar"
        >
          {PUBLIC_LINKS.map((link) => (
            <NavLink
              key={link.to}
              to={link.to}
              className={({ isActive }) =>
                `shrink-0 whitespace-nowrap pb-0.5 text-[11px] font-semibold tracking-[0.02em] border-b-2 transition-colors ${
                  isActive
                    ? 'text-ink border-vermilion'
                    : 'text-ink-muted border-transparent hover:text-ink'
                }`
              }
            >
              {link.shortLabel}
            </NavLink>
          ))}
        </nav>
      </header>

      <main id="main-content" tabIndex={-1} className="flex-1">
        <PageTransition key={location.pathname}>{children}</PageTransition>
      </main>

      <footer className={`${isLanding ? '' : 'mt-16'} border-t border-dark bg-dark text-ink-on-dark`}>
        <div className="mx-auto max-w-6xl px-4 py-14 sm:px-6 lg:px-8">
          <div className="grid gap-10 sm:grid-cols-12">
            <div className="sm:col-span-5">
              <div className="flex items-center gap-3">
                <BrandMark variant="bare" className="h-8 w-8" />
                <span className="font-display text-lg font-bold tracking-[-0.03em] text-ink-on-dark">
                  BillSafe
                </span>
              </div>
              <p className="mt-4 max-w-xs text-sm text-[#B7B2A8] leading-relaxed">
                Household ownership and warranty records for India. Quiet structure for bills,
                deadlines, and consumer claims.
              </p>
              <div className="mt-5 inline-flex items-center gap-2 font-mono text-[11px] uppercase tracking-[0.12em] text-[#B7B2A8]">
                <span className="h-1.5 w-1.5 rounded-full bg-vermilion" aria-hidden="true" />
                Zero ads · Offline-first
              </div>
            </div>
            <div className="sm:col-span-4">
              <h3 className="bs-eyebrow-dark">Reference &amp; Tools</h3>
              <ul className="mt-4 space-y-2.5 text-sm text-[#D9D6CE]">
                <li>
                  <Link to="/tools/complaint-letter" className="hover:text-white hover:underline underline-offset-4">
                    Complaint Letter PDF Builder
                  </Link>
                </li>
                <li>
                  <Link to="/tools/lifespan-analyzer" className="hover:text-white hover:underline underline-offset-4">
                    Repair vs. Replace Calculator
                  </Link>
                </li>
                <li>
                  <Link to="/tools/gstin-check" className="hover:text-white hover:underline underline-offset-4">
                    GSTIN Checksum Validator
                  </Link>
                </li>
                <li>
                  <Link to="/guides/warranties" className="hover:text-white hover:underline underline-offset-4">
                    Brand Warranty Guides (16 Brands)
                  </Link>
                </li>
              </ul>
            </div>
            <div className="sm:col-span-3">
              <h3 className="bs-eyebrow-dark">Privacy &amp; Info</h3>
              <ul className="mt-4 space-y-2.5 text-sm text-[#D9D6CE]">
                <li>
                  <Link to="/privacy" className="hover:text-white hover:underline underline-offset-4">
                    Privacy Notice
                  </Link>
                </li>
                <li>
                  <Link to="/guides/warranties" className="hover:text-white hover:underline underline-offset-4">
                    Support Contacts
                  </Link>
                </li>
                <li>
                  <Link to="/tools/complaint-letter" className="hover:text-white hover:underline underline-offset-4">
                    Service Request Builder
                  </Link>
                </li>
              </ul>
            </div>
          </div>
          <div className="mt-12 border-t border-dark-border pt-5 text-xs text-[#B7B2A8] flex flex-col sm:flex-row gap-2 justify-between">
            <span>© {new Date().getFullYear()} BillSafe. Informational guidance only — not legal advice.</span>
            <span className="font-mono text-[11px] uppercase tracking-[0.08em] text-ink-on-dark">
              en-IN · INR · IST
            </span>
          </div>
        </div>
      </footer>
    </div>
  );
}

const APP_NAV = [
  { to: '/app', label: 'Overview', icon: Home, end: true },
  { to: '/app/inbox', label: 'Inbox', icon: Inbox, end: false },
  { to: '/app/vault', label: 'Vault', icon: Wallet, end: false },
  { to: '/app/add', label: 'Add Bill', icon: Plus, end: false, isPrimary: true },
  { to: '/app/claims', label: 'Claims', icon: Scale, end: false },
  { to: '/app/settings', label: 'Settings', icon: Settings, end: false },
];

const MOBILE_NAV = APP_NAV.filter((item) => item.to !== '/app/inbox');

export function AppLayout({ children }: { children: React.ReactNode }) {
  const { mode, syncState, pendingOutboxCount, pendingAttachmentCount, assets, profile } = useBillSafe();
  const location = useLocation();
  const [online, setOnline] = useState(() =>
    typeof navigator === 'undefined' ? true : navigator.onLine
  );

  useEffect(() => {
    const onOnline = () => setOnline(true);
    const onOffline = () => setOnline(false);
    window.addEventListener('online', onOnline);
    window.addEventListener('offline', onOffline);
    return () => {
      window.removeEventListener('online', onOnline);
      window.removeEventListener('offline', onOffline);
    };
  }, []);

  const totalPending = pendingOutboxCount + pendingAttachmentCount;
  const tzLabel = profile?.timezone === 'Asia/Kolkata' || !profile?.timezone ? 'IST' : profile.timezone;
  const syncDotClass =
    !online || syncState === 'error'
      ? 'bg-vermilion'
      : syncState === 'pending' || syncState === 'syncing' || totalPending > 0
        ? 'bg-status-warn-text'
        : mode === 'demo'
          ? 'bg-warm-grey'
          : 'bg-ink';
  const syncStatusLabel = !online
    ? totalPending > 0
      ? `Waiting (${totalPending}) · Offline`
      : 'Offline · Local copy'
    : mode === 'demo'
      ? `Local demo · ${tzLabel}`
      : syncState === 'syncing'
        ? 'Backup in progress…'
        : syncState === 'pending' || totalPending > 0
          ? `Waiting (${totalPending})`
          : syncState === 'error'
            ? 'Backup failed'
            : syncState === 'synced'
              ? `Backed up · ${tzLabel}`
              : `Saved local · ${tzLabel}`;

  return (
    <div className="bs-app-shell min-h-screen bg-canvas text-ink pb-20 md:pb-0">
      <a className="bs-skip-link" href="#main-content">Skip to content</a>
      <div className="md:flex min-h-screen">
        {/* Desktop Swiss Navigation Rail */}
        <aside className="bs-app-sidebar hidden md:flex md:w-60 md:flex-col md:border-r md:border-line md:bg-surface md:sticky md:top-0 md:h-screen shrink-0">
          <div className="flex h-16 items-center gap-3 px-5 border-b border-line">
            <Link to="/" className="flex items-center gap-2.5 group">
              <BrandMark className="h-7 w-7" />
              <div className="leading-none">
                <div className="font-display text-[15px] font-bold tracking-[-0.02em] text-ink">
                  BillSafe
                </div>
                <div className="mt-0.5 text-[10px] font-semibold uppercase tracking-[0.12em] text-ink-muted">
                  Household File
                </div>
              </div>
            </Link>
          </div>

          <nav className="flex-1 p-3 space-y-0.5" aria-label="App navigation">
            {APP_NAV.map((item) => {
              const Icon = item.icon;
              const active = item.end
                ? location.pathname === item.to
                : location.pathname.startsWith(item.to) || (item.to === '/app/vault' && location.pathname.startsWith('/app/assets/')) || (item.to === '/app/claims' && location.pathname === '/app/something-broke');
              if (item.isPrimary) {
                return (
                  <NavLink
                    key={item.to}
                    to={item.to}
                    className="my-3 bs-btn-accent w-full justify-start !px-3.5"
                  >
                    <Icon className="h-4 w-4 shrink-0" strokeWidth={2.2} />
                    {item.label}
                  </NavLink>
                );
              }
              return (
                <NavLink
                  key={item.to}
                  to={item.to}
                  end={item.end}
                  aria-current={active ? 'page' : undefined}
                  className={`relative flex items-center justify-between gap-3 rounded-[4px] px-3.5 py-2.5 text-[13px] min-h-[42px] transition-colors ${
                    active
                      ? 'bg-surface-muted text-ink font-semibold before:absolute before:left-0 before:top-2 before:bottom-2 before:w-[2.5px] before:bg-vermilion'
                      : 'text-ink-muted font-medium hover:bg-surface-subtle hover:text-ink'
                  }`}
                >
                  <span className="flex items-center gap-3 min-w-0">
                    <Icon className="h-4 w-4 shrink-0" strokeWidth={active ? 2.1 : 1.75} />
                    <span className="truncate">{item.label}</span>
                  </span>
                  {active && (
                    <span className="h-1.5 w-1.5 rounded-full bg-vermilion shrink-0" aria-hidden="true" />
                  )}
                </NavLink>
              );
            })}

            <div className="pt-5 mt-5 border-t border-line space-y-0.5">
              <div className="px-3.5 pb-1.5 bs-eyebrow">Reference</div>
              <Link
                to="/guides/warranties"
                className="flex items-center gap-2.5 rounded-[4px] px-3.5 py-2 text-xs font-medium text-ink-muted hover:bg-surface-subtle hover:text-ink transition-colors"
              >
                <ShieldCheck className="h-3.5 w-3.5 shrink-0" /> Brand Guides (16)
              </Link>
              <Link
                to="/tools/complaint-letter"
                className="flex items-center gap-2.5 rounded-[4px] px-3.5 py-2 text-xs font-medium text-ink-muted hover:bg-surface-subtle hover:text-ink transition-colors"
              >
                <FileText className="h-3.5 w-3.5 shrink-0" /> Complaint PDF
              </Link>
            </div>
          </nav>

          <div className="px-5 py-4 border-t border-line flex items-center justify-between gap-2">
            <div className="flex items-center gap-2 text-[11px] font-mono text-ink-muted">
              <span
                className={`h-1.5 w-1.5 rounded-full shrink-0 ${syncDotClass}`}
                aria-hidden="true"
              />
              <span className="truncate">{syncStatusLabel}</span>
            </div>
            <ThemeToggle/>
          </div>
        </aside>

        {/* Mobile Top Bar */}
        <header className="md:hidden sticky top-0 z-30 bs-header-band flex h-14 items-center justify-between px-4">
          <Link to="/app" className="flex items-center gap-2.5">
            <BrandMark className="h-7 w-7" />
            <span className="font-display text-base font-bold text-ink tracking-[-0.02em]">
              BillSafe
            </span>
          </Link>
          <div className="flex items-center gap-3">
            <ThemeToggle/>
            <Link
              to="/app/inbox"
              className="text-xs font-medium text-ink-muted hover:text-ink"
            >
              Inbox
            </Link>
            <Link
              to="/guides/warranties"
              className="text-xs font-medium text-ink-muted hover:text-ink"
            >
              Guides
            </Link>
            {mode === 'demo' && (
              <span className="inline-flex items-center rounded-[3px] border border-status-warn-border bg-status-warn-bg px-1.5 py-0.5 text-[10px] font-semibold uppercase tracking-[0.06em] text-status-warn-text">
                Demo
              </span>
            )}
          </div>
        </header>

        {/* Main Content Column */}
        <div className="flex-1 min-w-0">
          {!online && (
            <div
              role="status"
              aria-live="polite"
              className="border-b border-vermilion-border bg-vermilion-soft px-4 py-2 text-xs font-medium text-vermilion-text"
            >
              Offline · Showing {assets.length} saved bill{assets.length === 1 ? '' : 's'}. Changes sync when connected.
            </div>
          )}
          <main id="main-content" tabIndex={-1} className="mx-auto max-w-5xl px-4 py-7 sm:px-6 lg:px-10 lg:py-10">
            <PageTransition key={location.pathname}>{children}</PageTransition>
          </main>
        </div>
      </div>

      {/* Mobile Bottom Navigation — flat geometric bar with crisp 2px Vermilion top active indicator */}
      <nav
        aria-label="Mobile navigation"
        className="md:hidden fixed inset-x-0 bottom-0 z-40 grid grid-cols-5 bs-bottom-bar pb-[env(safe-area-inset-bottom)]"
      >
        {MOBILE_NAV.map((item) => {
          const Icon = item.icon;
          const active = item.end
            ? location.pathname === item.to
            : location.pathname.startsWith(item.to) || (item.to === '/app/vault' && location.pathname.startsWith('/app/assets/')) || (item.to === '/app/claims' && location.pathname === '/app/something-broke');

          return (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.end}
              aria-current={active ? 'page' : undefined}
              className={`relative flex flex-col items-center justify-center gap-1 min-h-[58px] py-1.5 text-[10px] uppercase tracking-[0.05em] transition-colors ${
                active
                  ? 'text-ink font-semibold before:absolute before:inset-x-3 before:top-0 before:h-[2px] before:bg-vermilion'
                  : 'text-ink-muted font-medium'
              }`}
            >
              <Icon className="h-[18px] w-[18px]" strokeWidth={active ? 2.1 : 1.7} />
              <span className="truncate">
                {item.to === '/app' ? 'Home' : item.to === '/app/add' ? 'Add' : item.label}
              </span>
            </NavLink>
          );
        })}
      </nav>
    </div>
  );
}
