export function BrandMark({
  className = 'h-8 w-8',
  variant = 'dark',
}: {
  className?: string;
  variant?: 'dark' | 'light' | 'bare';
}) {
  const showContainer = variant !== 'bare';
  const bgFill = variant === 'light' ? '#F4FAFB' : '#07222E';
  const strokeColor = variant === 'light' ? '#B6CDD6' : '#00FFFF';
  const strokeOpacity = variant === 'light' ? 1 : 0.35;
  const checkColor = '#061820';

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
          rx="12"
          fill={bgFill}
          stroke={strokeColor}
          strokeOpacity={strokeOpacity}
          strokeWidth="1.5"
        />
      )}

      {/* Flat bill-shield silhouette (#00AEFF) */}
      <path
        d="M21.5 12H36L48 24V32C48 43 40.5 49 32 52.5C23.5 49 16 43 16 32V17.5C16 14.46 18.46 12 21.5 12Z"
        fill="#00AEFF"
      />

      {/* Folded receipt corner ear (#00FFFF) */}
      <path
        d="M36 12V20C36 22.21 37.79 24 40 24H48L36 12Z"
        fill="#00FFFF"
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
