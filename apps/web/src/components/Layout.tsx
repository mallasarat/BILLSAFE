import React, { useEffect, useState } from 'react';
import { Link, NavLink, useLocation } from 'react-router-dom';
import {
  ArrowUpRight,
  FileText,
  Home,
  Plus,
  Scale,
  Settings,
  ShieldCheck,
  Wallet,
} from 'lucide-react';
import { BrandMark } from './BrandMark';
import { PageTransition } from './ui/MotionPrimitives';
import { useBillSafe } from '../lib/store';

const PUBLIC_LINKS = [
  { to: '/guides/warranties', label: 'Brand Guides' },
  { to: '/tools/complaint-letter', label: 'Complaint PDF' },
  { to: '/tools/lifespan-analyzer', label: 'Repair vs Replace' },
  { to: '/tools/gstin-check', label: 'GSTIN Check' },
];

export function PublicLayout({ children }: { children: React.ReactNode }) {
  const { isAuthenticated } = useBillSafe();
  const location = useLocation();

  return (
    <div className="min-h-screen flex flex-col text-ink">
      <header className="sticky top-0 z-30 bs-header-band">
        <div className="mx-auto flex h-16 max-w-5xl items-center justify-between px-4 sm:px-6">
          <Link to="/" className="flex items-center gap-2.5">
            <BrandMark className="h-8 w-8" />
            <div className="leading-tight">
              <span className="font-display block text-lg font-bold tracking-tight text-ink">
                BillSafe
              </span>
              <span className="hidden sm:block text-[10px] font-bold uppercase tracking-widest text-ink-muted">
                Household File · India
              </span>
            </div>
          </Link>

          <nav aria-label="Primary navigation" className="hidden md:flex items-center gap-1">
            {PUBLIC_LINKS.map((link) => (
              <NavLink
                key={link.to}
                to={link.to}
                className={({ isActive }) =>
                  `rounded-lg px-3 py-1.5 text-xs font-bold transition-colors ${
                    isActive
                      ? 'bg-primary text-ink border border-control-border'
                      : 'text-ink-muted hover:text-ink hover:bg-surface/60 border border-transparent'
                  }`
                }
              >
                {link.label}
              </NavLink>
            ))}
          </nav>

          <Link
            to={isAuthenticated ? '/app' : '/auth'}
            className="bs-btn-primary !min-h-[44px] !px-4 !py-1.5 !text-xs sm:!text-sm"
          >
            {isAuthenticated ? 'Open Vault' : 'Open Web App'}
            <ArrowUpRight className="h-3.5 w-3.5" />
          </Link>
        </div>

        <nav
          aria-label="Mobile tools navigation"
          className="md:hidden border-t border-line px-4 py-2 overflow-x-auto no-scrollbar flex items-center gap-2"
        >
          {PUBLIC_LINKS.map((link) => (
            <NavLink
              key={link.to}
              to={link.to}
              className={({ isActive }) =>
                `shrink-0 rounded-md px-2.5 py-1 text-[11px] font-bold transition-colors ${
                  isActive
                    ? 'bg-primary text-ink border border-control-border'
                    : 'text-ink-muted hover:text-ink border border-transparent'
                }`
              }
            >
              {link.label}
            </NavLink>
          ))}
        </nav>
      </header>

      <main className="flex-1">
        <PageTransition key={location.pathname}>{children}</PageTransition>
      </main>

      <footer className="mt-10 border-t border-line bg-surface/90">
        <div className="mx-auto max-w-5xl px-4 py-10 sm:px-6">
          <div className="grid gap-8 sm:grid-cols-3">
            <div>
              <div className="flex items-center gap-2.5">
                <BrandMark className="h-7 w-7" />
                <span className="font-display text-base font-bold text-ink">BillSafe</span>
              </div>
              <p className="mt-3 text-sm text-ink-muted leading-relaxed">
                Keep household bills, warranties, and complaint drafts in one calm, private file.
              </p>
            </div>
            <div>
              <h3 className="text-[11px] font-bold uppercase tracking-widest text-ink-muted">
                Tools
              </h3>
              <ul className="mt-3 space-y-2 text-sm text-ink-muted">
                <li>
                  <Link to="/tools/complaint-letter" className="hover:text-ink hover:underline">
                    Complaint Letter PDF &amp; CPA 2019 Fees
                  </Link>
                </li>
                <li>
                  <Link to="/tools/lifespan-analyzer" className="hover:text-ink hover:underline">
                    Repair vs. Replace Check
                  </Link>
                </li>
                <li>
                  <Link to="/tools/gstin-check" className="hover:text-ink hover:underline">
                    GSTIN Checksum Validator
                  </Link>
                </li>
                <li>
                  <Link to="/guides/warranties" className="hover:text-ink hover:underline">
                    Brand Warranty Guides (16 Brands)
                  </Link>
                </li>
              </ul>
            </div>
            <div>
              <h3 className="text-[11px] font-bold uppercase tracking-widest text-ink-muted">
                Official Portals
              </h3>
              <ul className="mt-3 space-y-2 text-sm text-ink-muted">
                <li>
                  <Link to="/privacy" className="hover:text-ink hover:underline">
                    Privacy Notice (DPDP Act 2023)
                  </Link>
                </li>
                <li>
                  <a
                    href="https://consumerhelpline.gov.in"
                    target="_blank"
                    rel="noreferrer"
                    className="hover:text-ink hover:underline"
                  >
                    National Consumer Helpline (1915)
                  </a>
                </li>
                <li>
                  <a
                    href="https://e-jagriti.gov.in"
                    target="_blank"
                    rel="noreferrer"
                    className="hover:text-ink hover:underline"
                  >
                    e-Jagriti Consumer Commission Portal
                  </a>
                </li>
              </ul>
            </div>
          </div>
          <div className="mt-8 border-t border-line pt-4 text-xs text-ink-muted flex flex-col sm:flex-row gap-2 justify-between">
            <span>© {new Date().getFullYear()} BillSafe. Informational guidance only — not legal advice.</span>
            <span className="font-semibold text-ink">India · en-IN · INR · IST</span>
          </div>
        </div>
      </footer>
    </div>
  );
}

const APP_NAV = [
  { to: '/app', label: 'Home', icon: Home, end: true },
  { to: '/app/vault', label: 'Bills', icon: Wallet, end: false },
  { to: '/app/add', label: 'Add bill', icon: Plus, end: false, isPrimary: true },
  { to: '/app/claims', label: 'Claims', icon: Scale, end: false },
  { to: '/app/settings', label: 'Settings', icon: Settings, end: false },
];

export function AppLayout({ children }: { children: React.ReactNode }) {
  const { mode, assets } = useBillSafe();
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

  return (
    <div className="min-h-screen text-ink pb-20 md:pb-0">
      <div className="md:flex min-h-screen">
        {/* Desktop Sidebar */}
        <aside className="hidden md:flex md:w-64 md:flex-col md:border-r md:border-line md:bg-surface/95 md:sticky md:top-0 md:h-screen shrink-0">
          <div className="bs-header-band flex h-16 items-center gap-2.5 px-5">
            <Link to="/" className="flex items-center gap-2.5">
              <BrandMark className="h-8 w-8" />
              <div>
                <div className="font-display text-base font-bold leading-none text-ink">
                  BillSafe
                </div>
                <div className="text-[10px] font-bold text-ink-muted uppercase tracking-widest mt-0.5">
                  Household File
                </div>
              </div>
            </Link>
          </div>

          <nav className="flex-1 p-3 space-y-1" aria-label="App navigation">
            {APP_NAV.map((item) => {
              const Icon = item.icon;
              const active = item.end
                ? location.pathname === item.to
                : location.pathname.startsWith(item.to);
              if (item.isPrimary) {
                return (
                  <NavLink
                    key={item.to}
                    to={item.to}
                    className="my-2 bs-btn-primary w-full justify-start !px-3.5"
                  >
                    <Icon className="h-4 w-4 shrink-0" strokeWidth={2.5} />
                    {item.label}
                  </NavLink>
                );
              }
              return (
                <NavLink
                  key={item.to}
                  to={item.to}
                  end={item.end}
                  className={`relative flex items-center gap-3 rounded-lg px-3.5 py-2.5 text-sm font-semibold min-h-[44px] transition-colors ${
                    active
                      ? 'bg-primary text-ink border border-control-border font-bold'
                      : 'text-ink-muted hover:bg-header/60 hover:text-ink border border-transparent'
                  }`}
                >
                  <Icon className="h-4 w-4 shrink-0" strokeWidth={active ? 2.5 : 2} />
                  {item.label}
                </NavLink>
              );
            })}

            <div className="pt-4 mt-4 border-t border-line space-y-1">
              <div className="px-3 pb-1 text-[10px] font-bold uppercase tracking-widest text-ink-muted">
                Reference
              </div>
              <Link
                to="/guides/warranties"
                className="flex items-center gap-2.5 rounded-lg px-3 py-2 text-xs font-semibold text-ink-muted hover:bg-header/60 hover:text-ink"
              >
                <ShieldCheck className="h-4 w-4 text-ink" /> Brand Guides (16)
              </Link>
              <Link
                to="/tools/complaint-letter"
                className="flex items-center gap-2.5 rounded-lg px-3 py-2 text-xs font-semibold text-ink-muted hover:bg-header/60 hover:text-ink"
              >
                <FileText className="h-4 w-4 text-ink" /> Complaint PDF
              </Link>
            </div>
          </nav>

          <div className="p-3.5 border-t border-line">
            <div className="flex items-center gap-2 text-xs font-semibold text-ink-muted">
              <span
                className={`h-2 w-2 rounded-full shrink-0 ${
                  !online
                    ? 'bg-status-warn-text'
                    : mode === 'demo'
                    ? 'bg-control-border'
                    : 'bg-status-ok-text'
                }`}
                aria-hidden="true"
              />
              <span>
                {!online
                  ? 'Offline · Saved copy'
                  : mode === 'demo'
                  ? 'Local demo file'
                  : 'Synced · IST'}
              </span>
            </div>
          </div>
        </aside>

        {/* Mobile Glass Top Bar */}
        <header className="md:hidden sticky top-0 z-30 bs-header-band flex h-14 items-center justify-between px-4">
          <Link to="/app" className="flex items-center gap-2">
            <BrandMark className="h-7 w-7" />
            <span className="font-display text-base font-bold text-ink tracking-tight">
              BillSafe
            </span>
          </Link>
          <div className="flex items-center gap-2.5">
            <Link
              to="/guides/warranties"
              className="rounded-md px-2 py-1 text-xs font-semibold text-ink-muted hover:text-ink"
            >
              Guides
            </Link>
            {mode === 'demo' && (
              <span className="inline-flex items-center rounded-md border border-status-warn-border bg-status-warn-bg px-2 py-0.5 text-[10.5px] font-bold text-status-warn-text">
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
              className="border-b border-status-warn-border bg-status-warn-bg px-4 py-2 text-xs font-semibold text-status-warn-text"
            >
              Offline · Showing {assets.length} saved bill{assets.length === 1 ? '' : 's'}. Edits will sync when back online.
            </div>
          )}
          <div className="mx-auto max-w-6xl px-4 py-6 sm:px-6 lg:px-8">
            <PageTransition key={location.pathname}>{children}</PageTransition>
          </div>
        </div>
      </div>

      {/* Glass Mobile Bottom Navigation with primary pill active state */}
      <nav
        aria-label="Mobile navigation"
        className="md:hidden fixed inset-x-0 bottom-0 z-40 grid grid-cols-5 bs-bottom-bar pb-[env(safe-area-inset-bottom)]"
      >
        {APP_NAV.map((item) => {
          const Icon = item.icon;
          const active = item.end
            ? location.pathname === item.to
            : location.pathname.startsWith(item.to);

          return (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.end}
              className={`flex flex-col items-center justify-center gap-0.5 min-h-[58px] py-1.5 text-[11px] transition-transform duration-100 active:scale-[0.97] ${
                active ? 'text-ink font-bold' : 'text-ink-muted font-semibold'
              }`}
            >
              <span
                className={`flex h-[26px] w-11 items-center justify-center rounded-full ${
                  active ? 'bg-primary border border-control-border' : ''
                }`}
              >
                <Icon className="h-4 w-4" strokeWidth={active ? 2.4 : 2} />
              </span>
              <span className="truncate">{item.to === '/app/add' ? 'Add' : item.label}</span>
            </NavLink>
          );
        })}
      </nav>
    </div>
  );
}
