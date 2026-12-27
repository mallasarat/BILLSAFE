export function BrandMark({
  className = 'h-8 w-8',
  variant = 'light',
}: {
  className?: string;
  variant?: 'dark' | 'light' | 'bare';
}) {
  const showContainer = variant !== 'bare';
  const bgFill = variant === 'dark' ? '#FFFFFF' : '#292929';
  const strokeFill = variant === 'dark' ? '#292929' : '#292929';
  const sheetFill = variant === 'dark' ? '#292929' : '#F4F1EA';
  const checkColor = variant === 'dark' ? '#FFFFFF' : '#292929';
  const sealColor = '#B64B3C'; // Muted vermilion hanko-inspired fold dot

  return (
    <svg
      xmlns="http://www.w3.org/2000/svg"
      viewBox="0 0 64 64"
      fill="none"
      className={className}
      aria-hidden="true"
    >
      {showContainer && (
        <rect x="2" y="2" width="60" height="60" rx="6" fill={bgFill} stroke={strokeFill} strokeWidth="1.5" />
      )}
      {/* Minimal receipt-sheet geometry */}
      <path d="M20 14H37L46 23V50H20V14Z" fill={sheetFill} />
      {/* Folded corner in muted vermilion */}
      <path d="M37 14V23H46L37 14Z" fill={sealColor} />
      {/* Precision check mark */}
      <path
        d="M26 35.5L30.5 40L40 29.5"
        stroke={checkColor}
        strokeWidth="3.8"
        strokeLinecap="square"
        strokeLinejoin="miter"
      />
    </svg>
  );
}
