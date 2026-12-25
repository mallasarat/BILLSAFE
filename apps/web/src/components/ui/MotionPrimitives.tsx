import React, { useEffect, useRef, useState } from 'react';
import { m } from 'framer-motion';
import { Check, Loader2 } from 'lucide-react';

export const BS_EASE = [0.22, 1, 0.36, 1] as const;

export const BS_TRANSITION = {
  duration: 0.22,
  ease: BS_EASE,
};

export const BS_FAST = {
  duration: 0.16,
  ease: BS_EASE,
};

/** Subtle vertical lift + fade for route switches (GPU transform + opacity only). */
export function PageTransition({
  children,
  className = '',
}: {
  children: React.ReactNode;
  className?: string;
}) {
  return (
    <m.div
      initial={{ opacity: 0 }}
      animate={{ opacity: 1 }}
      exit={{ opacity: 0 }}
      transition={{ duration: 0.2, ease: BS_EASE }}
      className={className}
    >
      {children}
    </m.div>
  );
}

/** Stagger container capped so long lists never feel sluggish (<240ms total delay). */
export function StaggerItem({
  children,
  index = 0,
  className = '',
}: {
  children: React.ReactNode;
  index?: number;
  className?: string;
}) {
  const delay = Math.min(index * 0.03, 0.21);
  return (
    <m.div
      initial={{ opacity: 0, y: 10 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.24, delay, ease: BS_EASE }}
      className={className}
    >
      {children}
    </m.div>
  );
}

/** Tactile button with crisp press scale (transform only). */
export function Pressable({
  children,
  className = '',
  disabled,
  ...props
}: React.ButtonHTMLAttributes<HTMLButtonElement>) {
  return (
    <m.button
      whileTap={disabled ? undefined : { scale: 0.97 }}
      transition={{ duration: 0.1, ease: BS_EASE }}
      disabled={disabled}
      className={className}
      {...(props as Omit<React.ComponentProps<typeof m.button>, 'children' | 'className' | 'disabled'>)}
    >
      {children}
    </m.button>
  );
}

export type MorphStatus = 'idle' | 'loading' | 'success';

/** Button that morphs smoothly between idle -> loading -> checkmark success. */
export function MorphButton({
  status,
  idleLabel,
  loadingLabel = 'Working…',
  successLabel = 'Done!',
  idleIcon,
  className = 'bs-btn-primary',
  disabled,
  onClick,
  type = 'button',
}: {
  status: MorphStatus;
  idleLabel: string;
  loadingLabel?: string;
  successLabel?: string;
  idleIcon?: React.ReactNode;
  className?: string;
  disabled?: boolean;
  onClick?: () => void;
  type?: 'button' | 'submit';
}) {
  return (
    <m.button
      type={type}
      disabled={disabled || status === 'loading'}
      whileTap={disabled || status === 'loading' ? undefined : { scale: 0.97 }}
      transition={{ duration: 0.1, ease: BS_EASE }}
      onClick={onClick}
      className={`inline-grid place-items-center ${className} ${
        status === 'success' ? '!bg-primary !text-ink !border-control-border' : ''
      }`}
    >
      <span
        aria-hidden={status !== 'idle'}
        className={`col-start-1 row-start-1 inline-flex items-center justify-center gap-2 transition-opacity duration-150 ${
          status === 'idle' ? 'opacity-100' : 'opacity-0 pointer-events-none'
        }`}
      >
        {idleIcon}
        <span>{idleLabel}</span>
      </span>
      <span
        aria-hidden={status !== 'loading'}
        className={`col-start-1 row-start-1 inline-flex items-center justify-center gap-2 transition-opacity duration-150 ${
          status === 'loading' ? 'opacity-100' : 'opacity-0 pointer-events-none'
        }`}
      >
        <Loader2 className="h-4 w-4 animate-spin" />
        <span>{loadingLabel}</span>
      </span>
      <span
        aria-hidden={status !== 'success'}
        className={`col-start-1 row-start-1 inline-flex items-center justify-center gap-1.5 transition-opacity duration-150 ${
          status === 'success' ? 'opacity-100' : 'opacity-0 pointer-events-none'
        }`}
      >
        <Check className="h-4 w-4" strokeWidth={2.75} />
        <span>{successLabel}</span>
      </span>
    </m.button>
  );
}

/** GPU-only horizontal progress bar using transform: scaleX() (never animates width). */
export function ScaleBar({
  percent,
  colorClass = 'bg-brand-600',
  trackClass = 'bg-brand-100',
  heightClass = 'h-2',
  delay = 0.08,
}: {
  percent: number;
  colorClass?: string;
  trackClass?: string;
  heightClass?: string;
  delay?: number;
}) {
  const clamped = Math.max(0, Math.min(100, percent)) / 100;
  return (
    <div className={`w-full overflow-hidden rounded-full ${trackClass} ${heightClass}`}>
      <m.div
        initial={{ scaleX: 0 }}
        animate={{ scaleX: clamped }}
        transition={{ duration: 0.52, delay, ease: BS_EASE }}
        style={{ transformOrigin: '0% 50%' }}
        className={`h-full w-full rounded-full ${colorClass}`}
      />
    </div>
  );
}

/**
 * Silky 60fps sliding pill selector using pure GPU translate3d + scaleX
 * (works with lightweight domAnimation — zero layout-projection bloat).
 */
export function SlidingPillGroup<T extends string>({
  items,
  value,
  onChange,
  ariaLabel,
  className = '',
  pillClassName = 'bg-primary border border-control-border',
  activeTextClass = 'text-ink',
  inactiveTextClass = 'text-ink-muted hover:text-ink',
  size = 'sm',
}: {
  items: ReadonlyArray<{ value: T; label: string; count?: number; icon?: React.ReactNode }>;
  value: T;
  onChange: (val: T) => void;
  ariaLabel?: string;
  className?: string;
  pillClassName?: string;
  activeTextClass?: string;
  inactiveTextClass?: string;
  size?: 'xs' | 'sm';
}) {
  const containerRef = useRef<HTMLDivElement>(null);
  const btnRefs = useRef<Record<string, HTMLButtonElement | null>>({});
  const [indicator, setIndicator] = useState<{
    left: number;
    right: number;
    ready: boolean;
  }>({
    left: 0,
    right: 0,
    ready: false,
  });

  useEffect(() => {
    const measure = () => {
      const container = containerRef.current;
      const activeBtn = btnRefs.current[value];
      if (!container || !activeBtn) return;
      const cWidth = container.scrollWidth;
      const left = activeBtn.offsetLeft;
      const right = Math.max(0, cWidth - (left + activeBtn.offsetWidth));
      setIndicator({ left, right, ready: true });
    };

    measure();
    const ro = typeof ResizeObserver !== 'undefined' ? new ResizeObserver(measure) : null;
    if (ro && containerRef.current) ro.observe(containerRef.current);
    window.addEventListener('resize', measure);
    return () => {
      ro?.disconnect();
      window.removeEventListener('resize', measure);
    };
  }, [value, items.length]);

  const pad = size === 'xs' ? 'px-2.5 py-1.5 text-[11px]' : 'px-3.5 py-2 text-xs';

  return (
    <div className={`max-w-full overflow-x-auto no-scrollbar ${className}`}>
      <div
        ref={containerRef}
        role="tablist"
        aria-label={ariaLabel}
        className="relative inline-flex min-w-full sm:min-w-0 items-center gap-0.5 rounded-2xl border-[1.5px] border-line-strong bg-white p-1"
      >
        {/* GPU clip-path sliding indicator — crisp circular corners at every width */}
        <span
          aria-hidden="true"
          style={{
            clipPath: `inset(4px ${indicator.right}px 4px ${indicator.left}px round 12px)`,
            opacity: indicator.ready ? 1 : 0,
            transition: indicator.ready
              ? 'clip-path 260ms cubic-bezier(0.22, 1, 0.36, 1), opacity 160ms ease'
              : 'none',
          }}
          className={`pointer-events-none absolute inset-0 ${pillClassName}`}
        />
        {items.map((item) => {
          const active = item.value === value;
          return (
            <button
              key={item.value}
              ref={(el) => {
                btnRefs.current[item.value] = el;
              }}
              type="button"
              role="tab"
              aria-selected={active}
              onClick={() => onChange(item.value)}
              className={`relative z-10 inline-flex shrink-0 items-center justify-center gap-1.5 rounded-xl font-bold whitespace-nowrap transition-colors duration-150 ${pad} ${
                active ? activeTextClass : inactiveTextClass
              }`}
            >
              {item.icon}
              <span>{item.label}</span>
              {typeof item.count === 'number' && (
                <span
                  className={`tabular-nums rounded-full px-1.5 py-0.2 text-[10px] ${
                    active ? 'bg-ink/10 text-ink' : 'bg-canvas text-ink-muted'
                  }`}
                >
                  {item.count}
                </span>
              )}
            </button>
          );
        })}
      </div>
    </div>
  );
}
