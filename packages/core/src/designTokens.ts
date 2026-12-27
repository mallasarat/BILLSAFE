/**
 * BillSafe Shared Design Tokens — Japanese Minimalism × Swiss International Style
 *
 * Palette:
 *   Warm Paper       #F4F1EA  (global canvas)
 *   Paper White      #FFFFFF  (cards, sheets, tables, forms)
 *   Ink Charcoal     #292929  (primary text & primary actions)
 *   Stone Beige      #D5C9B9  (supporting surfaces & accents)
 *   Warm Grey        #A7A39A  (secondary chrome & dividers)
 *   Muted Vermilion  #B64B3C  (meaningful alerts & urgent indicators)
 *   Amber            #84550E  (approaching deadlines on #F7F0E1)
 *
 * Zero green brand/action color. Restrained geometry (2px tags, 4px controls, 6px surfaces).
 * All body/control contrast meets WCAG AA; tabular numerals on prices, dates, and countdowns.
 */
export const BILLSAFE_TOKENS = {
  colors: {
    // Core Japanese-Swiss palette
    canvas: '#F4F1EA',
    surface: '#FFFFFF',
    surfaceMuted: '#EDE8DF',
    stone: '#D5C9B9',
    warmGrey: '#A7A39A',
    line: '#DDD5C9',
    lineStrong: '#A7A39A',
    controlBorder: '#6F6A62',
    ink: '#292929',
    inkHover: '#1C1C1C',
    inkMuted: '#5B564F',
    inkOnDark: '#FFFFFF',
    primary: '#292929',
    primaryHover: '#1C1C1C',
    secondary: '#FFFFFF',
    secondaryHover: '#EDE8DF',
    header: '#F4F1EA',

    // Meaningful alert accent (Muted Vermilion)
    vermilion: '#B64B3C',
    vermilionText: '#963A2E',
    vermilionSoft: '#F8ECEA',
    vermilionBorder: '#D7A79F',

    // Status: Active / Verified (Ink Charcoal on warm stone — zero green)
    statusOkBg: '#EAE5DC',
    statusOkBorder: '#B8AE9F',
    statusOkText: '#292929',

    // Status: Approaching deadline (Amber)
    statusWarnBg: '#F7F0E1',
    statusWarnRow: '#FBF7EE',
    statusWarnBorder: '#D4B47A',
    statusWarnText: '#84550E',

    // Status: Urgent / Expired / Error (Muted Vermilion)
    statusErrorBg: '#F8ECEA',
    statusErrorBorder: '#D7A79F',
    statusErrorText: '#963A2E',

    disabledBg: '#E7E2D8',
    disabledText: '#7A756D',
    focus: '#292929',
  },
  typography: {
    displayStack:
      '"Space Grotesk", "Noto Sans", "Noto Sans Devanagari", "Noto Sans Telugu", system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif',
    fontStack:
      '"Noto Sans", "Noto Sans Devanagari", "Noto Sans Telugu", system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif',
    monoStack:
      'ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, "Liberation Mono", "Courier New", monospace',
    tabularNumerals: 'tnum',
    scale: {
      titlePx: 28,
      headingPx: 22,
      sectionPx: 16,
      bodyPx: 14,
      metaPx: 12,
      eyebrowPx: 11,
    },
  },
  motion: {
    pressScale: 0.985,
    pressDurationMs: 100,
    screenFadeMs: 200,
    modalDurationMs: 200,
  },
  spacing: {
    unit: 4,
    gutterMobile: 16,
    maxContentWidthWeb: 1120,
    minTouchTargetAndroidDp: 48,
    minTouchTargetWebPx: 44,
  },
  radii: {
    tagPx: 2,
    inputPx: 4,
    buttonPx: 4,
    cardPx: 6,
    sheetPx: 6,
  },
} as const;

export type BillSafeTokens = typeof BILLSAFE_TOKENS;
