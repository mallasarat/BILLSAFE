import React, { useEffect } from 'react';
import { AnimatePresence, m } from 'framer-motion';
import { X } from 'lucide-react';
import { BS_EASE } from './MotionPrimitives';

export function Modal({
  open,
  onClose,
  title,
  description,
  children,
  footer,
}: {
  open: boolean;
  onClose: () => void;
  title: string;
  description?: string;
  children?: React.ReactNode;
  footer?: React.ReactNode;
}) {
  useEffect(() => {
    if (!open) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [open, onClose]);

  return (
    <AnimatePresence>
      {open && (
        <div
          className="fixed inset-0 z-[85] flex items-end sm:items-center justify-center p-0 sm:p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="bs-modal-title"
        >
          <m.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.16 }}
            onClick={onClose}
            className="absolute inset-0 bg-ink/45"
          />

          <m.div
            initial={{ opacity: 0, y: 16 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: 10 }}
            transition={{ duration: 0.2, ease: BS_EASE }}
            className="relative z-10 w-full sm:max-w-md rounded-t-[6px] sm:rounded-[6px] border border-ink bg-surface p-6 pb-safe"
          >
            <div className="flex items-start justify-between gap-4 border-b border-line pb-4">
              <div>
                <h2 id="bs-modal-title" className="font-display text-lg font-semibold text-ink">
                  {title}
                </h2>
                {description && (
                  <p className="mt-1.5 text-sm leading-relaxed text-ink-muted">{description}</p>
                )}
              </div>
              <button
                type="button"
                onClick={onClose}
                aria-label="Close dialog"
                className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-[4px] border border-transparent text-ink-muted hover:border-line hover:text-ink transition-colors"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            {children && <div className="mt-4">{children}</div>}

            {footer && (
              <div className="mt-6 flex flex-col-reverse sm:flex-row sm:justify-end gap-2">
                {footer}
              </div>
            )}
          </m.div>
        </div>
      )}
    </AnimatePresence>
  );
}

export function ConfirmModal({
  open,
  onClose,
  onConfirm,
  title,
  description,
  confirmLabel = 'Confirm',
  cancelLabel = 'Cancel',
  destructive = false,
}: {
  open: boolean;
  onClose: () => void;
  onConfirm: () => void;
  title: string;
  description: string;
  confirmLabel?: string;
  cancelLabel?: string;
  destructive?: boolean;
}) {
  return (
    <Modal
      open={open}
      onClose={onClose}
      title={title}
      description={description}
      footer={
        <>
          <button type="button" onClick={onClose} className="bs-btn-secondary">
            {cancelLabel}
          </button>
          <button
            type="button"
            onClick={() => {
              onConfirm();
              onClose();
            }}
            className={destructive ? 'bs-btn-danger' : 'bs-btn-primary'}
          >
            {confirmLabel}
          </button>
        </>
      }
    />
  );
}
