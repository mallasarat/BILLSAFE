import React, { useEffect, useRef, useState } from 'react';
import { Link, NavLink, useLocation } from 'react-router-dom';
import {
  ArrowUpRight,
  FileText,
  Home,
  Plus,
  Scale,
  Settings,
  ShieldCheck,
  Sparkles,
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
    <div className="min-h-screen flex flex-col bg-canvas text-ink">
      {/* Light blur only on the compact sticky top bar */}
      <header className="sticky top-0 z-30 border-b border-line/70 bg-canvas/90 backdrop-blur-sm">
        <div className="mx-auto flex h-16 max-w-6xl items-center justify-between px-4 sm:px-6">
          <Link to="/" className="flex items-center gap-2.5 group">
            <BrandMark className="h-9 w-9 transition-transform duration-200 group-hover:scale-105 group-hover:-rotate-3" />
            <div className="leading-tight">
              <span className="font-display block text-lg font-extrabold tracking-tight text-ink">
                Bill<span className="text-brand-600">Safe</span>
                <span className="text-pop-orange">.</span>
              </span>
              <span className="hidden sm:block text-[10px] font-bold uppercase tracking-widest text-ink-muted">
                India Ownership OS
              </span>
            </div>
          </Link>

          <nav
            aria-label="Primary navigation"
            className="hidden md:flex items-center gap-1 rounded-2xl border-[1.5px] border-line-strong bg-white p-1"
          >
            {PUBLIC_LINKS.map((link) => (
              <NavLink
                key={link.to}
                to={link.to}
                className={({ isActive }) =>
                  `rounded-xl px-3.5 py-1.5 text-xs font-bold transition-colors ${
                    isActive
                      ? 'bg-ink text-pop-lime'
                      : 'text-ink-muted hover:bg-tint-lime hover:text-ink'
                  }`
                }
              >
                {link.label}
              </NavLink>
            ))}
          </nav>

          <div className="flex items-center gap-2">
            <Link
              to={isAuthenticated ? '/app' : '/auth'}
              className="bs-btn-dark !rounded-2xl !px-4 !py-2 !text-xs sm:!text-sm"
            >
              {isAuthenticated ? 'Open Vault' : 'Start Free'}
              <ArrowUpRight className="h-3.5 w-3.5 text-pop-lime" />
            </Link>
          </div>
        </div>
        {/* Compact mobile public nav strip */}
        <nav
          aria-label="Mobile tools navigation"
          className="md:hidden border-t border-line/70 px-4 py-2 overflow-x-auto no-scrollbar flex items-center gap-2"
        >
          {PUBLIC_LINKS.map((link) => (
            <NavLink
              key={link.to}
              to={link.to}
              className={({ isActive }) =>
                `shrink-0 rounded-full border px-3 py-1 text-[11px] font-bold transition-colors ${
                  isActive
                    ? 'border-ink bg-ink text-pop-lime'
                    : 'border-line-strong bg-white text-ink-muted'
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

      <footer className="mt-10 border-t border-line bg-white">
        <div className="mx-auto max-w-6xl px-4 py-12 sm:px-6">
          <div className="grid gap-8 sm:grid-cols-3">
            <div>
              <div className="flex items-center gap-2.5">
                <BrandMark className="h-8 w-8" />
                <span className="font-display text-lg font-extrabold text-ink">
                  Bill<span className="text-brand-600">Safe</span>
                  <span className="text-pop-orange">.</span>
                </span>
              </div>
              <p className="mt-3 text-sm text-ink-muted leading-relaxed">
                Protect What You Buy. Win Every Claim. Built for Indian households — zero ads, zero
                tracking SDKs, DPDP-aligned privacy.
              </p>
              <div className="mt-4 inline-flex items-center gap-1.5 rounded-full bg-tint-mint border border-brand-200/80 px-3 py-1 text-[11px] font-bold text-brand-800">
                <Sparkles className="h-3 w-3" /> 100% Private & Local-First
              </div>
            </div>
            <div>
              <h3 className="text-xs font-bold uppercase tracking-widest text-ink-muted">
                Free Public Tools
              </h3>
              <ul className="mt-3 space-y-2.5 text-sm font-medium text-ink-muted">
                <li>
                  <Link to="/tools/complaint-letter" className="hover:text-brand-700 transition-colors">
                    Complaint Letter PDF & CPA 2019 Fees
                  </Link>
                </li>
                <li>
                  <Link to="/tools/lifespan-analyzer" className="hover:text-brand-700 transition-colors">
                    Repair vs. Replace & Cost-Per-Day
                  </Link>
                </li>
                <li>
                  <Link to="/tools/gstin-check" className="hover:text-brand-700 transition-colors">
                    GSTIN Checksum Validator
                  </Link>
                </li>
                <li>
                  <Link to="/guides/warranties" className="hover:text-brand-700 transition-colors">
                    Brand Warranty Guides (16 Brands)
                  </Link>
                </li>
              </ul>
            </div>
            <div>
              <h3 className="text-xs font-bold uppercase tracking-widest text-ink-muted">
                Trust & Escalation
              </h3>
              <ul className="mt-3 space-y-2.5 text-sm font-medium text-ink-muted">
                <li>
                  <Link to="/privacy" className="hover:text-brand-700 transition-colors">
                    Privacy Notice (DPDP Act 2023)
                  </Link>
                </li>
                <li>
                  <a
                    href="https://consumerhelpline.gov.in"
                    target="_blank"
                    rel="noreferrer"
                    className="hover:text-brand-700 transition-colors"
                  >
                    National Consumer Helpline (1915)
                  </a>
                </li>
                <li>
                  <a
                    href="https://e-jagriti.gov.in"
                    target="_blank"
                    rel="noreferrer"
                    className="hover:text-brand-700 transition-colors"
                  >
                    e-Jagriti Consumer Commission Portal
                  </a>
                </li>
              </ul>
            </div>
          </div>
          <div className="mt-8 border-t border-line pt-5 text-xs text-ink-muted flex flex-col sm:flex-row gap-2 justify-between">
            <span>© {new Date().getFullYear()} BillSafe. Informational guidance only — not legal advice.</span>
            <span className="font-semibold text-ink">India · en-IN · INR</span>
          </div>
        </div>
      </footer>
    </div>
  );
}

const APP_NAV = [
  { to: '/app', label: 'Home', icon: Home, end: true },
  { to: '/app/vault', label: 'Vault', icon: Wallet, end: false },
  { to: '/app/add', label: 'Add', icon: Plus, end: false, isFab: true },
  { to: '/app/claims', label: 'Claims', icon: Scale, end: false },
  { to: '/app/settings', label: 'Settings', icon: Settings, end: false },
];

export function AppLayout({ children }: { children: React.ReactNode }) {
  const { mode } = useBillSafe();
  const location = useLocation();
  const sidebarNavRef = useRef<HTMLDivElement>(null);
  const sidebarLinksRef = useRef<Record<string, HTMLAnchorElement | null>>({});
  const [sidebarPill, setSidebarPill] = useState({ top: 0, bottom: 0, ready: false });

  const activeRouteKey =
    APP_NAV.find((item) =>
      item.end ? location.pathname === item.to : location.pathname.startsWith(item.to)
    )?.to ?? '';

  // GPU clip-path vertical pill slider for desktop sidebar (zero corner squishing)
  useEffect(() => {
    const measure = () => {
      const container = sidebarNavRef.current;
      const el = sidebarLinksRef.current[activeRouteKey];
      if (!container || !el) {
        setSidebarPill((p) => ({ ...p, ready: false }));
        return;
      }
      const cHeight = container.offsetHeight;
      const top = el.offsetTop;
      const bottom = Math.max(0, cHeight - (top + el.offsetHeight));
      setSidebarPill({ top, bottom, ready: true });
    };
    measure();
    window.addEventListener('resize', measure);
    return () => window.removeEventListener('resize', measure);
  }, [activeRouteKey]);

  return (
    <div className="min-h-screen bg-canvas text-ink pb-28 md:pb-0">
      <div className="md:flex min-h-screen">
        {/* Desktop Sidebar */}
        <aside className="hidden md:flex md:w-64 md:flex-col md:border-r md:border-line md:bg-white md:sticky md:top-0 md:h-screen shrink-0">
          <div className="flex h-16 items-center gap-3 px-5 border-b border-line/80">
            <Link to="/" className="flex items-center gap-2.5 group">
              <BrandMark className="h-9 w-9 transition-transform duration-200 group-hover:scale-105 group-hover:-rotate-3" />
              <div>
                <div className="font-display text-lg font-extrabold leading-none text-ink">
                  Bill<span className="text-brand-600">Safe</span>
                  <span className="text-pop-orange">.</span>
                </div>
                <div className="text-[10px] font-bold text-ink-muted uppercase tracking-widest mt-0.5">
                  Ownership OS
                </div>
              </div>
            </Link>
          </div>

          <nav className="flex-1 p-3.5" aria-label="App navigation">
            <div ref={sidebarNavRef} className="relative space-y-1">
              {/* Sliding active background pill (pure GPU clip-path, crisp corners) */}
              <span
                aria-hidden="true"
                style={{
                  clipPath: `inset(${sidebarPill.top}px 0px ${sidebarPill.bottom}px 0px round 16px)`,
                  opacity: sidebarPill.ready ? 1 : 0,
                  transition: sidebarPill.ready
                    ? 'clip-path 260ms cubic-bezier(0.22, 1, 0.36, 1), opacity 160ms ease'
                    : 'none',
                }}
                className="pointer-events-none absolute inset-0 bg-ink"
              />
              {APP_NAV.map((item) => {
                const Icon = item.icon;
                const active = item.end
                  ? location.pathname === item.to
                  : location.pathname.startsWith(item.to);
                const label = item.to === '/app/add' ? 'Add Bill' : item.label;
                return (
                  <NavLink
                    key={item.to}
                    ref={(el) => {
                      sidebarLinksRef.current[item.to] = el;
                    }}
                    to={item.to}
                    end={item.end}
                    className={`relative z-10 flex items-center gap-3 rounded-2xl px-3.5 py-2.5 text-sm font-bold transition-colors duration-150 ${
                      active ? 'text-white' : 'text-ink-muted hover:text-ink hover:bg-tint-lime/60'
                    }`}
                  >
                    <span
                      className={`inline-flex h-7 w-7 items-center justify-center rounded-xl transition-colors ${
                        active
                          ? 'bg-pop-lime text-ink'
                          : item.isFab
                          ? 'bg-brand-50 text-brand-700'
                          : 'bg-canvas text-ink-muted'
                      }`}
                    >
                      <Icon className="h-4 w-4 shrink-0" strokeWidth={active ? 2.5 : 2} />
                    </span>
                    {label}
                  </NavLink>
                );
              })}
            </div>

            <div className="pt-5 mt-5 border-t border-line/80">
              <div className="px-3 pb-2 text-[10px] font-bold uppercase tracking-widest text-ink-subtle">
                Public Tools
              </div>
              <Link
                to="/guides/warranties"
                className="flex items-center gap-2.5 rounded-2xl px-3 py-2 text-xs font-semibold text-ink-muted hover:bg-tint-mint hover:text-ink transition-colors"
              >
                <ShieldCheck className="h-4 w-4 text-brand-600" /> Brand Guides (16)
              </Link>
              <Link
                to="/tools/complaint-letter"
                className="flex items-center gap-2.5 rounded-2xl px-3 py-2 text-xs font-semibold text-ink-muted hover:bg-tint-mint hover:text-ink transition-colors"
              >
                <FileText className="h-4 w-4 text-pop-violet" /> Complaint PDF
              </Link>
            </div>
          </nav>

          <div className="p-4 border-t border-line/80">
            <div
              className={`rounded-2xl px-3.5 py-2.5 text-[11px] font-medium leading-snug border ${
                mode === 'demo'
                  ? 'bg-tint-cream text-amber-900 border-amber-300/70'
                  : 'bg-tint-mint text-brand-800 border-brand-200'
              }`}
            >
              <div className="flex items-center gap-1.5 font-bold mb-0.5">
                <span
                  className={`h-1.5 w-1.5 rounded-full ${
                    mode === 'demo' ? 'bg-pop-butter' : 'bg-brand-600'
                  }`}
                />
                {mode === 'demo' ? 'Local Demo Mode' : 'Firebase Cloud Sync'}
              </div>
              {mode === 'demo'
                ? 'Stored safely in this browser. Zero server needed.'
                : 'Synced privately via Firebase Auth & Firestore.'}
            </div>
          </div>
        </aside>

        {/* Mobile Top Bar */}
        <header className="md:hidden sticky top-0 z-30 flex h-14 items-center justify-between border-b border-line/70 bg-canvas/90 px-4 backdrop-blur-sm">
          <Link to="/app" className="flex items-center gap-2">
            <BrandMark className="h-8 w-8" />
            <span className="font-display text-base font-extrabold text-ink tracking-tight">
              Bill<span className="text-brand-600">Safe</span>
              <span className="text-pop-orange">.</span>
            </span>
          </Link>
          <div className="flex items-center gap-2">
            <Link
              to="/guides/warranties"
              className="rounded-full border border-line bg-white px-2.5 py-1 text-[11px] font-bold text-ink-muted hover:text-ink"
            >
              Guides
            </Link>
            {mode === 'demo' && (
              <span className="inline-flex items-center gap-1 rounded-full bg-tint-cream border border-amber-300/80 px-2.5 py-1 text-[11px] font-bold text-amber-900">
                <span className="h-1.5 w-1.5 rounded-full bg-pop-butter" />
                Demo
              </span>
            )}
          </div>
        </header>

        {/* Content */}
        <div className="flex-1 min-w-0">
          <div className="mx-auto max-w-5xl px-4 py-5 sm:px-6 lg:px-8">
            <PageTransition key={location.pathname}>{children}</PageTransition>
          </div>
        </div>
      </div>

      {/* Mobile Floating Pill Bottom Nav */}
      <div className="md:hidden fixed inset-x-0 bottom-0 z-40 pointer-events-none px-3 pb-[max(0.75rem,env(safe-area-inset-bottom))]">
        <nav
          aria-label="Mobile navigation"
          className="pointer-events-auto mx-auto grid max-w-md grid-cols-5 items-center rounded-3xl border border-white/10 bg-ink px-2 py-2 shadow-2xl"
        >
          {APP_NAV.map((item) => {
            const Icon = item.icon;
            const active = item.end
              ? location.pathname === item.to
              : location.pathname.startsWith(item.to);

            if (item.isFab) {
              return (
                <NavLink
                  key={item.to}
                  to={item.to}
                  aria-label="Add Bill"
                  className="flex flex-col items-center justify-center"
                >
                  <span
                    className={`flex h-12 w-12 -mt-5 items-center justify-center rounded-2xl border-[1.5px] border-ink shadow-[0_3px_0_#0B1A18] ring-4 ring-canvas transition-all duration-200 active:scale-95 ${
                      active
                        ? 'bg-pop-lime text-ink scale-105'
                        : 'bg-brand-500 text-ink hover:bg-mint'
                    }`}
                  >
                    <Plus
                      className={`h-6 w-6 transition-transform duration-200 ${active ? 'rotate-45' : ''}`}
                      strokeWidth={2.75}
                    />
                  </span>
                </NavLink>
              );
            }

            return (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.end}
                className={`relative flex flex-col items-center justify-center gap-0.5 rounded-2xl py-1.5 text-[10px] font-bold transition-colors duration-150 ${
                  active ? 'text-pop-lime' : 'text-white/60 active:text-white'
                }`}
              >
                <span
                  className={`flex h-7 w-10 items-center justify-center rounded-xl transition-colors duration-150 ${
                    active ? 'bg-pop-lime/15' : 'bg-transparent'
                  }`}
                >
                  <Icon className="h-4 w-4" strokeWidth={active ? 2.5 : 2} />
                </span>
                <span>{item.label}</span>
              </NavLink>
            );
          })}
        </nav>
      </div>
    </div>
  );
}
