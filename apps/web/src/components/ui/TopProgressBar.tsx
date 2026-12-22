import { useEffect, useState } from 'react';
import { useLocation } from 'react-router-dom';
import { AnimatePresence, m } from 'framer-motion';

export function TopProgressBar({ active = false }: { active?: boolean }) {
  const location = useLocation();
  const [routePulse, setRoutePulse] = useState(false);

  useEffect(() => {
    setRoutePulse(true);
    const t = window.setTimeout(() => setRoutePulse(false), 320);
    return () => window.clearTimeout(t);
  }, [location.pathname]);

  const show = active || routePulse;

  return (
    <div
      aria-hidden="true"
      className="pointer-events-none fixed inset-x-0 top-0 z-[90] h-[3px] overflow-hidden"
    >
      <AnimatePresence>
        {show && (
          <m.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.16 }}
            className="h-full w-full bg-brand-100/40"
          >
            <div className="animate-bs-progress h-full w-full bg-gradient-to-r from-brand-600 via-mint to-brand-500" />
          </m.div>
        )}
      </AnimatePresence>
    </div>
  );
}
