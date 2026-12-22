import { useEffect, useState } from 'react';
import { AnimatePresence, m } from 'framer-motion';
import { BrandMark } from '../BrandMark';
import { BS_EASE } from './MotionPrimitives';

const SESSION_KEY = 'billsafe:splash_seen';

export function SplashScreen({ ready = true }: { ready?: boolean }) {
  const [visible, setVisible] = useState(() => {
    try {
      return !sessionStorage.getItem(SESSION_KEY);
    } catch {
      return false;
    }
  });
  const [minElapsed, setMinElapsed] = useState(false);

  useEffect(() => {
    if (!visible) return;
    const t = window.setTimeout(() => {
      setMinElapsed(true);
    }, 620);
    return () => window.clearTimeout(t);
  }, [visible]);

  useEffect(() => {
    if (visible && ready && minElapsed) {
      setVisible(false);
      try {
        sessionStorage.setItem(SESSION_KEY, '1');
      } catch {
        // ignore storage errors
      }
    }
  }, [visible, ready, minElapsed]);

  // Safety cap so splash never hangs past 850ms even if data is slow
  useEffect(() => {
    if (!visible) return;
    const cap = window.setTimeout(() => {
      setVisible(false);
      try {
        sessionStorage.setItem(SESSION_KEY, '1');
      } catch {
        // ignore
      }
    }, 850);
    return () => window.clearTimeout(cap);
  }, [visible]);

  return (
    <AnimatePresence>
      {visible && (
        <m.div
          key="bs-splash"
          initial={{ opacity: 1 }}
          exit={{ opacity: 0, scale: 1.03 }}
          transition={{ duration: 0.24, ease: BS_EASE }}
          aria-live="polite"
          aria-label="Loading BillSafe"
          className="fixed inset-0 z-[100] flex flex-col items-center justify-center bg-ink text-white"
        >
          <div className="relative flex items-center justify-center">
            <span
              aria-hidden="true"
              className="animate-bs-splash-ring absolute h-24 w-24 rounded-3xl border-2 border-mint/60"
            />
            <m.div
              initial={{ scale: 0.72, opacity: 0 }}
              animate={{ scale: 1, opacity: 1 }}
              transition={{ duration: 0.34, ease: BS_EASE }}
            >
              <BrandMark className="h-16 w-16 shadow-lg" />
            </m.div>
          </div>

          <m.div
            initial={{ opacity: 0, y: 10 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.28, delay: 0.14, ease: BS_EASE }}
            className="mt-5 text-center"
          >
            <div className="font-display text-2xl font-extrabold tracking-tight text-white">
              BillSafe
            </div>
            <div className="mt-1 text-xs font-medium tracking-wide text-mint-soft/85">
              Protect what you buy. Win every claim.
            </div>
          </m.div>
        </m.div>
      )}
    </AnimatePresence>
  );
}
