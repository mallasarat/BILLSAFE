export function BrandMark({
  className = 'h-8 w-8',
  variant = 'light',
}: {
  className?: string;
  variant?: 'dark' | 'light' | 'bare';
}) {
  const showContainer = variant !== 'bare';
  const bgFill = variant === 'dark' ? 'var(--color-ink)' : 'var(--color-primary)';
  const strokeColor = variant === 'dark' ? 'var(--color-primary)' : 'var(--color-ink)';
  const shieldFill = variant === 'dark' ? 'var(--color-primary)' : 'var(--color-ink)';
  const cornerFill = 'var(--color-secondary)';
  const checkColor = variant === 'dark' ? 'var(--color-ink)' : 'var(--color-primary)';

  return (
    <svg
      xmlns="http://www.w3.org/2000/svg"
      viewBox="0 0 64 64"
      fill="none"
      className={className}
      aria-hidden="true"
    >
      {showContainer && (
        <rect
          x="1"
          y="1"
          width="62"
          height="62"
          rx="14"
          fill={bgFill}
          stroke={strokeColor}
          strokeWidth="2.5"
        />
      )}

      {/* Bill-shield silhouette */}
      <path
        d="M21.5 13H36L47 24V32C47 42.5 40 48.2 32 51.5C24 48.2 17 42.5 17 32V17.5C17 15 19 13 21.5 13Z"
        fill={shieldFill}
      />

      {/* Folded receipt corner ear */}
      <path
        d="M36 13V20C36 22.2 37.8 24 40 24H47L36 13Z"
        fill={cornerFill}
      />

      {/* Claim-verified checkmark */}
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
