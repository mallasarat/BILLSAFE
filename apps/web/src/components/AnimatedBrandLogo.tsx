import { useId } from 'react';

export interface AnimatedBrandLogoProps {
  /** 'full' = emblem + BillSafe. wordmark + Product Analyzer pill; 'mark' = square emblem only */
  variant?: 'full' | 'mark';
  /** Surface backdrop theme for text/bracket contrast */
  theme?: 'light' | 'dark' | 'auto';
  /** Size utility classes for the outer wrapper / SVG */
  className?: string;
  /** Optional custom subtitle inside the analyzer pill */
  subtitle?: string;
  /** Pause animation (e.g. for reduced-motion or static snapshot) */
  paused?: boolean;
}

/**
 * Animated BillSafe + Product Analyzer brand logo.
 *
 * Uses pure SVG + CSS keyframes (zero JS timers, GPU-composited transforms/opacity)
 * and automatically honors `prefers-reduced-motion: reduce`.
 */
export function AnimatedBrandLogo({
  variant = 'full',
  theme = 'light',
  className,
  subtitle = 'PRODUCT ANALYZER',
  paused = false,
}: AnimatedBrandLogoProps) {
  const uid = useId().replace(/:/g, '');
  const shieldGradId = `bs-anim-shield-${uid}`;
  const ambientId = `bs-anim-ambient-${uid}`;
  const beamTrailId = `bs-anim-beam-${uid}`;
  const sheenGradId = `bs-anim-sheen-${uid}`;
  const shieldClipId = `bs-anim-clip-${uid}`;

  const isDark = theme === 'dark';
  const bracketColor = isDark ? '#34D399' : '#059669';
  const ringColor = isDark ? '#34D399' : '#10B981';
  const tileFill = isDark ? '#112421' : '#0B1A18';
  const tileStrokeOpacity = isDark ? 0.45 : 0.34;
  const wordBillClass =
    theme === 'auto'
      ? 'text-ink dark:text-white'
      : isDark
        ? 'text-white'
        : 'text-ink';
  const wordSafeClass =
    theme === 'auto'
      ? 'text-brand-600 dark:text-mint'
      : isDark
        ? 'text-mint'
        : 'text-brand-600';
  const pillClass =
    theme === 'auto'
      ? 'bg-ink border-ink text-pop-lime dark:bg-[#122926] dark:border-mint/45'
      : isDark
        ? 'bg-[#122926] border-mint/45 text-pop-lime'
        : 'bg-ink border-ink text-pop-lime';

  const markSvg = (
    <svg
      xmlns="http://www.w3.org/2000/svg"
      viewBox="0 0 112 112"
      fill="none"
      className={variant === 'mark' ? (className ?? 'h-20 w-20') : 'h-[76px] w-[76px] shrink-0'}
      role="img"
      aria-label="BillSafe Product Analyzer"
    >
      <style>{`
        .bsl-${uid}-ring {
          transform-origin: 56px 56px;
          animation: bsl-${uid}-ring-kf 4.2s cubic-bezier(0.22, 1, 0.36, 1) infinite;
        }
        .bsl-${uid}-brackets {
          transform-origin: 56px 56px;
          animation: bsl-${uid}-lock-kf 4.2s cubic-bezier(0.22, 1, 0.36, 1) infinite;
        }
        .bsl-${uid}-shield {
          transform-origin: 56px 56px;
          animation: bsl-${uid}-breathe-kf 4.2s cubic-bezier(0.22, 1, 0.36, 1) infinite;
        }
        .bsl-${uid}-beam {
          animation: bsl-${uid}-scan-kf 4.2s cubic-bezier(0.45, 0.05, 0.25, 1) infinite;
        }
        .bsl-${uid}-d1 { animation: bsl-${uid}-data-kf 4.2s ease-out infinite 0s; }
        .bsl-${uid}-d2 { animation: bsl-${uid}-data-kf 4.2s ease-out infinite 0.14s; }
        .bsl-${uid}-d3 { animation: bsl-${uid}-data-kf 4.2s ease-out infinite 0.28s; }
        .bsl-${uid}-check {
          stroke-dasharray: 100;
          stroke-dashoffset: 0;
          animation: bsl-${uid}-check-kf 4.2s cubic-bezier(0.22, 1, 0.36, 1) infinite;
        }
        .bsl-${uid}-sheen {
          animation: bsl-${uid}-sheen-kf 4.2s cubic-bezier(0.22, 1, 0.36, 1) infinite;
        }
        .bsl-${uid}-spark {
          transform-origin: 84px 27px;
          animation: bsl-${uid}-spark-kf 4.2s cubic-bezier(0.22, 1, 0.36, 1) infinite;
        }
        .bsl-${uid}-paused { animation-play-state: paused !important; }

        @keyframes bsl-${uid}-ring-kf {
          0%, 54% { transform: scale(0.92); opacity: 0; }
          62% { opacity: 0.65; }
          88%, 100% { transform: scale(1.26); opacity: 0; }
        }
        @keyframes bsl-${uid}-lock-kf {
          0%, 6% { transform: scale(1.06); opacity: 0.45; }
          16%, 54% { transform: scale(0.97); opacity: 1; }
          68%, 100% { transform: scale(1.01); opacity: 0.7; }
        }
        @keyframes bsl-${uid}-breathe-kf {
          0%, 50%, 100% { transform: scale(1); }
          58% { transform: scale(1.045); }
          66% { transform: scale(0.99); }
        }
        @keyframes bsl-${uid}-scan-kf {
          0%, 8% { transform: translateY(-22px); opacity: 0; }
          14% { opacity: 1; }
          48% { transform: translateY(48px); opacity: 1; }
          54%, 100% { transform: translateY(56px); opacity: 0; }
        }
        @keyframes bsl-${uid}-data-kf {
          0%, 14% { opacity: 0; }
          26% { opacity: 0.55; }
          42% { opacity: 0.12; }
          54%, 100% { opacity: 0; }
        }
        @keyframes bsl-${uid}-check-kf {
          0%, 34% { stroke-dashoffset: 100; opacity: 0; }
          38% { opacity: 1; }
          58%, 90% { stroke-dashoffset: 0; opacity: 1; }
          97%, 100% { stroke-dashoffset: 0; opacity: 0; }
        }
        @keyframes bsl-${uid}-sheen-kf {
          0%, 56% { transform: translateX(-60px) skewX(-22deg); opacity: 0; }
          61% { opacity: 0.55; }
          74%, 100% { transform: translateX(76px) skewX(-22deg); opacity: 0; }
        }
        @keyframes bsl-${uid}-spark-kf {
          0%, 46% { transform: scale(0.55) rotate(0deg); opacity: 0.55; }
          57% { transform: scale(1.22) rotate(45deg); opacity: 1; }
          68%, 88% { transform: scale(0.98) rotate(90deg); opacity: 0.95; }
          100% { transform: scale(0.55) rotate(90deg); opacity: 0.55; }
        }
        @media (prefers-reduced-motion: reduce) {
          .bsl-${uid}-ring, .bsl-${uid}-brackets, .bsl-${uid}-shield,
          .bsl-${uid}-beam, .bsl-${uid}-d1, .bsl-${uid}-d2, .bsl-${uid}-d3,
          .bsl-${uid}-check, .bsl-${uid}-sheen, .bsl-${uid}-spark {
            animation: none !important;
          }
          .bsl-${uid}-beam, .bsl-${uid}-sheen, .bsl-${uid}-ring,
          .bsl-${uid}-d1, .bsl-${uid}-d2, .bsl-${uid}-d3 { opacity: 0; }
          .bsl-${uid}-check { stroke-dashoffset: 0; opacity: 1; }
        }
      `}</style>

      <defs>
        <linearGradient id={shieldGradId} x1="16" y1="12" x2="48" y2="52" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#34D399" />
          <stop offset="55%" stopColor="#10B981" />
          <stop offset="100%" stopColor="#059669" />
        </linearGradient>
        <radialGradient id={ambientId} cx="50%" cy="48%" r="50%">
          <stop offset="0%" stopColor="#34D399" stopOpacity="0.38" />
          <stop offset="100%" stopColor="#34D399" stopOpacity="0" />
        </radialGradient>
        <linearGradient id={beamTrailId} x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="#D4FF5E" stopOpacity="0" />
          <stop offset="100%" stopColor="#D4FF5E" stopOpacity="0.72" />
        </linearGradient>
        <linearGradient id={sheenGradId} x1="0" y1="0" x2="1" y2="0">
          <stop offset="0%" stopColor="#FFFFFF" stopOpacity="0" />
          <stop offset="50%" stopColor="#FFFFFF" stopOpacity="0.75" />
          <stop offset="100%" stopColor="#FFFFFF" stopOpacity="0" />
        </linearGradient>
        <clipPath id={shieldClipId}>
          <path d="M21.5 12H36L48 24V32C48 43 40.5 49 32 52.5C23.5 49 16 43 16 32V17.5C16 14.46 18.46 12 21.5 12Z" />
        </clipPath>
      </defs>

      <rect
        className={`bsl-${uid}-ring ${paused ? `bsl-${uid}-paused` : ''}`}
        x="20"
        y="20"
        width="72"
        height="72"
        rx="22"
        stroke={ringColor}
        strokeWidth="2.2"
        fill="none"
      />

      <g
        className={`bsl-${uid}-brackets ${paused ? `bsl-${uid}-paused` : ''}`}
        stroke={bracketColor}
        strokeWidth="2.6"
        strokeLinecap="round"
        strokeLinejoin="round"
        fill="none"
      >
        <path d="M12 26V17.5C12 14.46 14.46 12 17.5 12H26" />
        <path d="M86 12H94.5C97.54 12 100 14.46 100 17.5V26" />
        <path d="M12 86V94.5C12 97.54 14.46 100 17.5 100H26" />
        <path d="M86 100H94.5C97.54 100 100 97.54 100 94.5V86" />
      </g>

      <rect
        x="20"
        y="20"
        width="72"
        height="72"
        rx="20"
        fill={tileFill}
        stroke="#34D399"
        strokeOpacity={tileStrokeOpacity}
        strokeWidth="1.5"
      />
      <circle cx="56" cy="56" r="28" fill={`url(#${ambientId})`} />

      <g className={`bsl-${uid}-shield ${paused ? `bsl-${uid}-paused` : ''}`}>
        <g transform="translate(24, 24)">
          <path
            d="M21.5 12H36L48 24V32C48 43 40.5 49 32 52.5C23.5 49 16 43 16 32V17.5C16 14.46 18.46 12 21.5 12Z"
            fill={`url(#${shieldGradId})`}
          />
          <g clipPath={`url(#${shieldClipId})`}>
            <rect className={`bsl-${uid}-d1 ${paused ? `bsl-${uid}-paused` : ''}`} x="21" y="22" width="12" height="2.4" rx="1.2" fill="#0B1A18" />
            <rect className={`bsl-${uid}-d2 ${paused ? `bsl-${uid}-paused` : ''}`} x="21" y="28" width="21" height="2.4" rx="1.2" fill="#0B1A18" />
            <rect className={`bsl-${uid}-d3 ${paused ? `bsl-${uid}-paused` : ''}`} x="21" y="34" width="16" height="2.4" rx="1.2" fill="#0B1A18" />
            <g className={`bsl-${uid}-beam ${paused ? `bsl-${uid}-paused` : ''}`}>
              <rect x="12" y="10" width="40" height="14" fill={`url(#${beamTrailId})`} />
              <rect x="12" y="23" width="40" height="2.8" rx="1.4" fill="#D4FF5E" />
              <rect x="16" y="23.5" width="32" height="1.6" rx="0.8" fill="#FFFFFF" opacity="0.85" />
            </g>
            <rect
              className={`bsl-${uid}-sheen ${paused ? `bsl-${uid}-paused` : ''}`}
              x="18"
              y="8"
              width="14"
              height="48"
              fill={`url(#${sheenGradId})`}
            />
          </g>
          <path d="M36 12V20C36 22.21 37.79 24 40 24H48L36 12Z" fill="#B8F5DA" />
          <path
            className={`bsl-${uid}-check ${paused ? `bsl-${uid}-paused` : ''}`}
            pathLength={100}
            d="M24.2 33.4L29.6 38.8L40.4 27.8"
            stroke="#0B1A18"
            strokeWidth="5.2"
            strokeLinecap="round"
            strokeLinejoin="round"
          />
        </g>
      </g>

      <g className={`bsl-${uid}-spark ${paused ? `bsl-${uid}-paused` : ''}`}>
        <path
          d="M84 17C84.8 22.2 87.2 24.8 93 25.8C87.2 26.8 84.8 29.4 84 34.6C83.2 29.4 80.8 26.8 75 25.8C80.8 24.8 83.2 22.2 84 17Z"
          fill="#D4FF5E"
          stroke="#0B1A18"
          strokeWidth="1.2"
          strokeLinejoin="round"
        />
      </g>
    </svg>
  );

  if (variant === 'mark') {
    return markSvg;
  }

  return (
    <div className={`inline-flex items-center gap-3 select-none ${className ?? ''}`}>
      {markSvg}
      <div className="flex flex-col items-start leading-none">
        <span className="font-display text-[32px] font-extrabold tracking-[-0.045em] flex items-baseline">
          <span className={wordBillClass}>Bill</span>
          <span className={wordSafeClass}>Safe</span>
          <span
            className="ml-0.5 inline-block h-[9px] w-[9px] rounded-full bg-pop-orange"
            style={{
              animation: paused
                ? undefined
                : 'bs-logo-dot-bounce 4.2s cubic-bezier(0.22, 1, 0.36, 1) infinite',
            }}
            aria-hidden="true"
          />
        </span>

        <span
          className={`mt-1.5 relative overflow-hidden inline-flex items-center gap-2 rounded-full border-[1.5px] px-3 py-1 text-[10px] font-extrabold tracking-[0.14em] uppercase ${pillClass}`}
        >
          <span className="relative flex h-2 w-2 items-center justify-center" aria-hidden="true">
            <span
              className="absolute inline-flex h-full w-full rounded-full bg-mint opacity-75"
              style={{
                animation: paused ? undefined : 'bs-logo-ping 1.8s cubic-bezier(0, 0, 0.2, 1) infinite',
              }}
            />
            <span className="relative inline-flex h-1.5 w-1.5 rounded-full bg-mint" />
          </span>

          <span className="inline-flex items-center gap-[2px] h-2.5" aria-hidden="true">
            {[0, 0.2, 0.4].map((delay, i) => (
              <span
                key={i}
                className={`w-[2px] rounded-full ${i === 1 ? 'h-2.5 bg-mint' : 'h-2 bg-pop-lime'}`}
                style={{
                  animation: paused
                    ? undefined
                    : `bs-logo-eq 1.3s ease-in-out infinite ${delay}s`,
                }}
              />
            ))}
          </span>

          <span>{subtitle}</span>
        </span>
      </div>

      <style>{`
        @keyframes bs-logo-dot-bounce {
          0%, 52%, 72%, 100% { transform: scale(1) translateY(0); }
          58% { transform: scale(1.38) translateY(-3px); }
          64% { transform: scale(0.92) translateY(1px); }
        }
        @keyframes bs-logo-eq {
          0%, 100% { transform: scaleY(0.45); }
          50% { transform: scaleY(1); }
        }
        @keyframes bs-logo-ping {
          75%, 100% { transform: scale(2.1); opacity: 0; }
        }
        @media (prefers-reduced-motion: reduce) {
          @keyframes bs-logo-dot-bounce { 0%, 100% { transform: none; } }
          @keyframes bs-logo-eq { 0%, 100% { transform: none; } }
          @keyframes bs-logo-ping { 0%, 100% { opacity: 0; } }
        }
      `}</style>
    </div>
  );
}
