import { useEffect, useState } from 'react';
import { BrandMark } from '../BrandMark';

/**
 * Editorial Deep Charcoal launch splash inspired by the BillSafe moodboard.
 * Auto-dismisses immediately on hydration (<= 460ms; instant on reduced motion).
 */
export function SplashScreen({ ready = true }: { ready?: boolean }) {
  const [phase, setPhase] = useState<'in' | 'out' | 'done'>('in');
  const [minElapsed, setMinElapsed] = useState(false);

  useEffect(() => {
    const reduced =
      typeof window !== 'undefined' &&
      window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
    if (reduced) {
      setMinElapsed(true);
      setPhase('done');
      return;
    }
    const t = window.setTimeout(() => setMinElapsed(true), 240);
    return () => window.clearTimeout(t);
  }, []);

  useEffect(() => {
    if (!ready || !minElapsed || phase !== 'in') return;
    setPhase('out');
    const t = window.setTimeout(() => setPhase('done'), 200);
    return () => window.clearTimeout(t);
  }, [ready, minElapsed, phase]);

  if (phase === 'done') return null;

  return (
    <div
      role="status"
      aria-label="Loading BillSafe"
      className={`fixed inset-0 z-[100] flex flex-col items-center justify-center bg-dark text-ink-on-dark transition-opacity duration-200 ${
        phase === 'out' ? 'opacity-0 pointer-events-none' : 'opacity-100'
      }`}
    >
      <BrandMark variant="bare" className="h-16 w-16" />
      <div className="mt-4 font-display text-2xl font-bold tracking-[-0.03em] text-ink-on-dark">
        BillSafe
      </div>
      <div className="mt-2 flex items-center gap-2 text-[11px] font-medium uppercase tracking-[0.14em] text-[#B7B2A8]">
        <span className="h-1.5 w-1.5 rounded-full bg-vermilion" aria-hidden="true" />
        Own it · Track it · Protect it
      </div>
    </div>
  );
}
