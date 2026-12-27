export function BrandMark({
  className = 'h-8 w-8',
  variant = 'dark',
}: {
  className?: string;
  variant?: 'dark' | 'light' | 'vermilion' | 'bare';
}) {
  const showContainer = variant !== 'bare';
  const bgFill =
    variant === 'light'
      ? '#FCFBF8'
      : variant === 'vermilion'
        ? '#F4512A'
        : '#171614';
  const borderStroke = variant === 'light' ? '#D9D6CE' : bgFill;
  const ribbonMain = variant === 'vermilion' ? '#171614' : '#F4512A';
  const ribbonShade = variant === 'vermilion' ? '#2B2926' : '#D9411D';
  const facet = variant === 'vermilion' ? '#F3F1EB' : '#FF967A';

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
          stroke={borderStroke}
          strokeWidth="1.5"
        />
      )}
      {/* Iconic folded-ribbon "B" silhouette */}
      <path
        d="M20.5 13H35.5C41.8 13 45.8 16.4 45.8 21.8C45.8 25.5 43.7 28.4 40.3 29.8L20.5 38V13Z"
        fill={ribbonMain}
      />
      <path
        d="M20.5 29.5L40.3 29.8C44.7 31.1 47.4 34.6 47.4 39.4C47.4 46.3 42.3 51 34.4 51H20.5V29.5Z"
        fill={ribbonShade}
      />
      {/* Left folded spine */}
      <path d="M20.5 13L29.8 22V51H20.5V13Z" fill={ribbonMain} />
      {/* Architectural highlight facet */}
      <path d="M29.8 22L40.3 29.8L29.8 37.5V22Z" fill={facet} opacity="0.34" />
    </svg>
  );
}
