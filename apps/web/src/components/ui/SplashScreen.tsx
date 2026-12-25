import { useEffect, useState } from 'react';
import { BrandMark } from '../BrandMark';

/**
 * Quiet, fast launch splash screen matching the Light Glass palette.
 * Auto-dismisses immediately on hydration (max ~650ms).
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
      return;
    }
    const t = window.setTimeout(() => setMinElapsed(true), 220);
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
      className={`fixed inset-0 z-[100] flex flex-col items-center justify-center bg-canvas text-ink transition-opacity duration-200 ${
        phase === 'out' ? 'opacity-0 pointer-events-none' : 'opacity-100'
      }`}
    >
      <BrandMark className="h-14 w-14" />
      <div className="mt-4 font-display text-xl font-bold tracking-tight text-ink">
        BillSafe
      </div>
      <div className="mt-1 text-xs font-medium text-ink-muted">
        Household Warranty &amp; Bill File
      </div>
    </div>
  );
}
