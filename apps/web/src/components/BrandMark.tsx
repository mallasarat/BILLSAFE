export function BrandMark({
  className = 'h-8 w-8',
  variant = 'dark',
}: {
  className?: string;
  variant?: 'dark' | 'light' | 'bare';
}) {
  const showContainer = variant !== 'bare';
  const bgFill = variant === 'light' ? '#F7F6F2' : '#0B1A18';
  const strokeColor = variant === 'light' ? '#E2E6E2' : '#34D399';
  const strokeOpacity = variant === 'light' ? 1 : 0.28;
  const checkColor = variant === 'light' ? '#FFFFFF' : '#0B1A18';
  const gradId = `bs-mark-grad-${variant}`;

  return (
    <svg
      xmlns="http://www.w3.org/2000/svg"
      viewBox="0 0 64 64"
      fill="none"
      className={className}
      aria-hidden="true"
    >
      <defs>
        <linearGradient id={gradId} x1="16" y1="12" x2="48" y2="52" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#34D399" />
          <stop offset="100%" stopColor="#059669" />
        </linearGradient>
      </defs>

      {showContainer && (
        <rect
          x="1"
          y="1"
          width="62"
          height="62"
          rx="17"
          fill={bgFill}
          stroke={strokeColor}
          strokeOpacity={strokeOpacity}
          strokeWidth="1.5"
        />
      )}

      {/* Folded Bill-Shield silhouette */}
      <path
        d="M21.5 12H36L48 24V32C48 43 40.5 49 32 52.5C23.5 49 16 43 16 32V17.5C16 14.46 18.46 12 21.5 12Z"
        fill={`url(#${gradId})`}
      />

      {/* Folded receipt corner ear */}
      <path
        d="M36 12V20C36 22.21 37.79 24 40 24H48L36 12Z"
        fill="#B8F5DA"
      />

      {/* Bold negative-space claim-verified checkmark */}
      <path
        d="M24.2 33.4L29.6 38.8L40.4 27.8"
        stroke={checkColor}
        strokeWidth="5.2"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    </svg>
  );
}
