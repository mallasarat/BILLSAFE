import React, { createContext, useCallback, useContext, useMemo, useRef, useState } from 'react';
import { AnimatePresence, m } from 'framer-motion';
import { AlertCircle, Check, Info, X } from 'lucide-react';
import { BS_EASE } from './MotionPrimitives';

export type ToastTone = 'success' | 'info' | 'error';

export interface ToastInput {
  message: string;
  tone?: ToastTone;
  durationMs?: number;
  actionLabel?: string;
  onAction?: () => void;
}

interface ToastItem extends ToastInput {
  id: number;
  tone: ToastTone;
}

interface ToastContextValue {
  showToast: (input: ToastInput | string) => void;
  dismissToast: (id: number) => void;
}

const ToastContext = createContext<ToastContextValue | null>(null);

export function ToastProvider({ children }: { children: React.ReactNode }) {
  const [toasts, setToasts] = useState<ToastItem[]>([]);
  const idRef = useRef(1);
  const timersRef = useRef<Record<number, number>>({});

  const dismissToast = useCallback((id: number) => {
    if (timersRef.current[id]) {
      window.clearTimeout(timersRef.current[id]);
      delete timersRef.current[id];
    }
    setToasts((prev) => prev.filter((t) => t.id !== id));
  }, []);

  const showToast = useCallback(
    (input: ToastInput | string) => {
      const opts: ToastInput = typeof input === 'string' ? { message: input } : input;
      const id = idRef.current++;
      const item: ToastItem = {
        ...opts,
        id,
        tone: opts.tone ?? 'success',
        durationMs: opts.durationMs ?? 3200,
      };
      setToasts((prev) => [...prev.slice(-2), item]);
      timersRef.current[id] = window.setTimeout(() => dismissToast(id), item.durationMs);
    },
    [dismissToast]
  );

  const value = useMemo(() => ({ showToast, dismissToast }), [showToast, dismissToast]);

  return (
    <ToastContext.Provider value={value}>
      {children}
      <div
        aria-live="polite"
        aria-atomic="true"
        className="pointer-events-none fixed inset-x-0 bottom-20 md:bottom-6 z-[80] flex flex-col items-center gap-2 px-4"
      >
        <AnimatePresence>
          {toasts.map((toast) => {
            const Icon =
              toast.tone === 'error'
                ? AlertCircle
                : toast.tone === 'info'
                  ? Info
                  : Check;
            const accentClass =
              toast.tone === 'error'
                ? 'border-l-vermilion'
                : toast.tone === 'info'
                  ? 'border-l-stone'
                  : 'border-l-vermilion';

            return (
              <m.div
                key={toast.id}
                initial={{ opacity: 0, y: 12 }}
                animate={{ opacity: 1, y: 0 }}
                exit={{ opacity: 0, y: 8 }}
                transition={{ duration: 0.2, ease: BS_EASE }}
                className={`pointer-events-auto flex max-w-md items-center gap-3 rounded-[4px] border border-dark border-l-4 ${accentClass} bg-dark px-4 py-3 text-sm font-medium text-ink-on-dark`}
              >
                <Icon
                  className={`h-4 w-4 shrink-0 ${
                    toast.tone === 'error' ? 'text-vermilion' : 'text-stone'
                  }`}
                />
                <span className="max-w-[260px] sm:max-w-[320px] leading-snug">{toast.message}</span>
                {toast.actionLabel && toast.onAction && (
                  <button
                    type="button"
                    onClick={() => {
                      toast.onAction?.();
                      dismissToast(toast.id);
                    }}
                    className="ml-1 shrink-0 rounded-[2px] border border-white/30 px-2.5 py-1 text-xs font-semibold text-white hover:bg-white/10 transition-colors"
                  >
                    {toast.actionLabel}
                  </button>
                )}
                <button
                  type="button"
                  onClick={() => dismissToast(toast.id)}
                  aria-label="Dismiss notification"
                  className="ml-0.5 shrink-0 p-0.5 text-white/60 hover:text-white transition-colors"
                >
                  <X className="h-3.5 w-3.5" />
                </button>
              </m.div>
            );
          })}
        </AnimatePresence>
      </div>
    </ToastContext.Provider>
  );
}

export function useToast() {
  const ctx = useContext(ToastContext);
  if (!ctx) {
    return {
      showToast: (_input: ToastInput | string) => {},
      dismissToast: (_id: number) => {},
    };
  }
  return ctx;
}
