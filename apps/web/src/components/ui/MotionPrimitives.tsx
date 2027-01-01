import React, { useEffect, useRef, useState } from 'react';
import { m, useInView, useReducedMotion } from 'framer-motion';
import { Check, Loader2 } from 'lucide-react';

/** Editorial Japanese-Swiss deceleration curve */
export const BS_EASE = [0.16, 1, 0.3, 1] as const;

export const BS_TRANSITION = {
  duration: 0.26,
  ease: BS_EASE,
};

export const BS_FAST = {
  duration: 0.16,
  ease: BS_EASE,
};

/** Subtle fade for route transitions (220ms). */
export function PageTransition({
  children,
  className = '',
}: {
  children: React.ReactNode;
  className?: string;
}) {
  const reduced = useReducedMotion();
  if (reduced) return <div className={className}>{children}</div>;
  return (
    <m.div
      initial={{ opacity: 0.65, y: 6 }}
      animate={{ opacity: 1, y: 0 }}
      exit={{ opacity: 0 }}
      transition={{ duration: 0.2, ease: BS_EASE }}
      className={className}
    >
      {children}
    </m.div>
  );
}

/** Clipping mask text reveal for editorial hero wordmarks & display lines. */
export function MaskRevealText({
  children,
  delay = 0,
  duration = 0.62,
  className = '',
}: {
  children: React.ReactNode;
  delay?: number;
  duration?: number;
  className?: string;
}) {
  const reduced = useReducedMotion();
  if (reduced) {
    return <span className={`inline-block ${className}`}>{children}</span>;
  }
  return (
    <span className={`inline-block overflow-hidden align-bottom ${className}`}>
      <m.span
        className="inline-block"
        initial={{ y: '105%', opacity: 0.9 }}
        animate={{ y: '0%', opacity: 1 }}
        transition={{ duration, delay, ease: BS_EASE }}
      >
        {children}
      </m.span>
    </span>
  );
}

/** Scroll-triggered editorial entrance (triggers once, GPU transform/opacity only). */
export function ScrollReveal({
  children,
  delay = 0,
  y = 18,
  className = '',
}: {
  children: React.ReactNode;
  delay?: number;
  y?: number;
  className?: string;
}) {
  const reduced = useReducedMotion();
  if (reduced) {
    return <div className={className}>{children}</div>;
  }
  return (
    <m.div
      initial={{ opacity: 0, y }}
      whileInView={{ opacity: 1, y: 0 }}
      viewport={{ once: true, amount: "some" }}
      transition={{ duration: 0.56, delay, ease: BS_EASE }}
      className={className}
    >
      {children}
    </m.div>
  );
}

/** Animated vertical odometer reel for the Day-300 editorial moment. */
export function DayReelCounter({
  digits = ['3', '0', '0'],
  className = '',
}: {
  digits?: string[];
  className?: string;
}) {
  const ref = useRef<HTMLDivElement>(null);
  const inView = useInView(ref, { once: true, amount: 0.4 });
  const reduced = useReducedMotion();

  return (
    <div
      ref={ref}
      aria-label={`Day ${digits.join('')}`}
      className={`inline-flex items-baseline gap-1 font-display font-bold tabular-nums leading-none ${className}`}
    >
      {digits.map((target, idx) => {
        const numeric = Math.max(0, Math.min(9, Number.parseInt(target, 10) || 0));
        const strip = Array.from({ length: 10 }, (_, n) => n);
        if (reduced) {
          return (
            <span key={idx} className="inline-block w-[0.64em] text-center">
              {target}
            </span>
          );
        }
        return (
          <span
            key={idx}
            className="relative inline-block h-[1em] w-[0.64em] overflow-hidden align-baseline"
          >
            <m.span
              className="flex flex-col items-center"
              initial={{ y: '0%' }}
              animate={inView ? { y: `-${numeric * 10}%` } : { y: '0%' }}
              transition={{
                duration: 0.85 + idx * 0.16,
                delay: idx * 0.08,
                ease: BS_EASE,
              }}
            >
              {strip.map((n) => (
                <span key={n} className="block h-[1em] leading-none">
                  {n}
                </span>
              ))}
            </m.span>
          </span>
        );
      })}
    </div>
  );
}

/** Infinite editorial ticker strip (respects prefers-reduced-motion in CSS). */
export function MarqueeStrip({
  items,
  reverse = false,
  className = '',
  itemClassName = '',
  separator,
}: {
  items: string[];
  reverse?: boolean;
  className?: string;
  itemClassName?: string;
  separator?: React.ReactNode;
}) {
  const repeated = [...items, ...items];
  return (
    <div className={`bs-marquee-wrap overflow-hidden select-none ${className}`}>
      <div className={reverse ? 'bs-marquee-track-reverse' : 'bs-marquee-track'}>
        {repeated.map((item, idx) => (
          <span
            key={`${item}-${idx}`}
            aria-hidden={idx >= items.length}
            className={`inline-flex items-center shrink-0 ${itemClassName}`}
          >
            <span>{item}</span>
            {separator}
          </span>
        ))}
      </div>
    </div>
  );
}

/** Restrained vertical reveal capped tightly so long lists stay crisp. */
export function StaggerItem({
  children,
  index = 0,
  className = '',
}: {
  children: React.ReactNode;
  index?: number;
  className?: string;
}) {
  const delay = Math.min(index * 0.03, 0.16);
  return (
    <m.div
      initial={{ opacity: 0, y: 6 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.22, delay, ease: BS_EASE }}
      className={className}
    >
      {children}
    </m.div>
  );
}

/** Tactile Swiss press feedback. */
export function Pressable({
  children,
  className = '',
  disabled,
  ...props
}: React.ButtonHTMLAttributes<HTMLButtonElement>) {
  return (
    <m.button
      whileTap={disabled ? undefined : { scale: 0.982 }}
      transition={{ duration: 0.12, ease: BS_EASE }}
      disabled={disabled}
      className={className}
      {...(props as Omit<React.ComponentProps<typeof m.button>, 'children' | 'className' | 'disabled'>)}
    >
      {children}
    </m.button>
  );
}

export type MorphStatus = 'idle' | 'loading' | 'success';

/** Button that smoothly transitions idle -> loading -> confirmed checkmark. */
export function MorphButton({
  status,
  idleLabel,
  loadingLabel = 'Saving…',
  successLabel = 'Done',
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
      whileTap={disabled || status === 'loading' ? undefined : { scale: 0.982 }}
      transition={{ duration: 0.12, ease: BS_EASE }}
      onClick={onClick}
      className={`inline-grid place-items-center ${className}`}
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
        <Check className="h-4 w-4" strokeWidth={2.5} />
        <span>{successLabel}</span>
      </span>
    </m.button>
  );
}

/** Flat geometric horizontal bar using GPU scaleX(). */
export function ScaleBar({
  percent,
  colorClass = 'bg-ink',
  trackClass = 'bg-surface-muted',
  heightClass = 'h-1.5',
  delay = 0.05,
  inView = false,
}: {
  percent: number;
  colorClass?: string;
  trackClass?: string;
  heightClass?: string;
  delay?: number;
  inView?: boolean;
}) {
  const clamped = Math.max(0, Math.min(100, percent)) / 100;
  const reduced = useReducedMotion();
  return (
    <div className={`w-full overflow-hidden rounded-[1px] ${trackClass} ${heightClass}`}>
      <m.div
        initial={{ scaleX: reduced ? clamped : 0 }}
        animate={inView ? undefined : { scaleX: clamped }}
        whileInView={inView ? { scaleX: clamped } : undefined}
        viewport={inView ? { once: true, amount: 0.4 } : undefined}
        transition={{ duration: reduced ? 0 : 0.48, delay: reduced ? 0 : delay, ease: BS_EASE }}
        style={{ transformOrigin: '0% 50%' }}
        className={`h-full w-full ${colorClass}`}
      />
    </div>
  );
}

/**
 * Swiss segmented tab bar with crisp 4px corners and a smooth charcoal block indicator.
 */
export function SlidingPillGroup<T extends string>({
  items,
  value,
  onChange,
  ariaLabel,
  className = '',
  pillClassName = 'bg-ink',
  activeTextClass = 'text-canvas',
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
  }>({ left: 0, right: 0, ready: false });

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
        role="group"
        aria-label={ariaLabel}
        className="relative inline-flex flex-wrap sm:flex-nowrap min-w-full sm:min-w-0 items-center rounded-[10px] border border-line bg-surface p-0.5"
      >
        <span
          aria-hidden="true"
          style={{
            clipPath: `inset(2px ${indicator.right}px 2px ${indicator.left}px round 2px)`,
            opacity: indicator.ready ? 1 : 0,
            transition: indicator.ready
              ? 'clip-path 200ms cubic-bezier(0.16, 1, 0.3, 1), opacity 140ms ease'
              : 'none',
          }}
          className={`pointer-events-none absolute inset-0 hidden sm:block ${pillClassName}`}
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
              aria-pressed={active}
              onClick={() => onChange(item.value)}
              className={`relative z-10 inline-flex shrink-0 items-center justify-center gap-1.5 rounded-[8px] font-semibold whitespace-nowrap transition-colors duration-150 ${pad} ${
                active ? `${activeTextClass} ${pillClassName} sm:bg-transparent` : inactiveTextClass
              }`}
            >
              {item.icon}
              <span>{item.label}</span>
              {typeof item.count === 'number' && (
                <span
                  className={`tabular-nums text-[10px] ${
                    active ? 'opacity-80' : 'text-ink-subtle'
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

