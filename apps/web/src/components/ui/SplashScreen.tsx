import { useEffect, useState } from 'react';
import { AnimatePresence, m } from 'framer-motion';
import { BrandMark } from '../BrandMark';

const SESSION_KEY = 'billsafe:splash_seen';

export function SplashScreen({ ready = true }: { ready?: boolean }) {
  const [visible, setVisible] = useState(() => {
    try {
      return !sessionStorage.getItem(SESSION_KEY);
    } catch {
      return false;
    }
  });

  useEffect(() => {
    if (!visible) return;
    if (ready) {
      const t = window.setTimeout(() => {
        setVisible(false);
        try {
          sessionStorage.setItem(SESSION_KEY, '1');
        } catch {
          // ignore
        }
      }, 220);
      return () => window.clearTimeout(t);
    }
  }, [visible, ready]);

  useEffect(() => {
    if (!visible) return;
    const cap = window.setTimeout(() => {
      setVisible(false);
      try {
        sessionStorage.setItem(SESSION_KEY, '1');
      } catch {
        // ignore
      }
    }, 480);
    return () => window.clearTimeout(cap);
  }, [visible]);

  return (
    <AnimatePresence>
      {visible && (
        <m.div
          key="bs-splash"
          initial={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          transition={{ duration: 0.16 }}
          aria-live="polite"
          aria-label="Loading BillSafe"
          className="fixed inset-0 z-[100] flex flex-col items-center justify-center bg-[#07222E] text-white"
        >
          <BrandMark className="h-14 w-14" />
          <div className="mt-4 font-display text-xl font-bold tracking-tight text-white">
            BillSafe
          </div>
          <div className="mt-1 text-xs font-medium text-[#00FFFF]">
            Household warranty &amp; bill file
          </div>
        </m.div>
      )}
    </AnimatePresence>
  );
}
