/**
 * BillSafe Shared Design Tokens — Japanese-Swiss Editorial
 *
 * Palette:
 *   Deep Charcoal     #171614  (primary dark surfaces & typography)
 *   Warm Paper        #F3F1EB  (main light background)
 *   Vermilion Orange  #F4512A  (primary brand accent — used intentionally)
 *   Vermilion Text    #B83214  (accessible vermilion text on light paper, >= 5.5:1)
 *   Soft White        #FCFBF8  (elevated surfaces)
 *   Warm Grey         #D9D6CE  (borders and hairline dividers)
 *   Muted Stone       #8D8981  (decorative/large muted; #5E5A53 for readable small text)
 *   Amber             #8A5610  (approaching deadlines on #FAF1DF)
 *
 * Strictly zero green brand/action color, zero purple/blue gradients, zero heavy shadows.
 */
export const BILLSAFE_TOKENS = {
  colors: {
    canvas: '#F3F1EB',
    surface: '#FCFBF8',
    surfacePure: '#FFFFFF',
    surfaceMuted: '#E9E6DE',
    dark: '#171614',
    darkElevated: '#22201D',
    darkBorder: '#35322D',
    stone: '#D9D6CE',
    line: '#D9D6CE',
    lineStrong: '#B7B2A8',
    controlBorder: '#6E6961',
    ink: '#171614',
    inkHover: '#2B2926',
    inkMuted: '#5E5A53',
    stoneMuted: '#8D8981',
    inkOnDark: '#FCFBF8',
    primary: '#171614',
    primaryHover: '#2B2926',
    accent: '#F4512A',
    accentHover: '#DF411C',
    accentText: '#B83214',
    accentSoft: '#FCEBE6',
    accentBorder: '#EDB5A6',
    secondary: '#FCFBF8',
    secondaryHover: '#E9E6DE',
    header: '#F3F1EB',

    // Status: Active / Verified (Deep Charcoal on soft stone — zero green)
    statusOkBg: '#ECEAE3',
    statusOkBorder: '#B7B2A8',
    statusOkText: '#171614',

    // Status: Approaching deadline (Amber)
    statusWarnBg: '#FAF1DF',
    statusWarnRow: '#FBF6EC',
    statusWarnBorder: '#D6B77D',
    statusWarnText: '#8A5610',

    // Status: Urgent / Expired / Error (Vermilion)
    statusErrorBg: '#FCEBE6',
    statusErrorBorder: '#E6A796',
    statusErrorText: '#B83214',

    disabledBg: '#E6E3DC',
    disabledText: '#8D8981',
    focus: '#171614',
  },
  typography: {
    displayStack:
      '"Space Grotesk", "Inter", "Noto Sans Devanagari", "Noto Sans Telugu", system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif',
    fontStack:
      '"Inter", "Noto Sans", "Noto Sans Devanagari", "Noto Sans Telugu", system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif',
    monoStack:
      'ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, "Liberation Mono", "Courier New", monospace',
    tabularNumerals: 'tnum',
    scale: {
      heroPx: 64,
      titlePx: 30,
      headingPx: 22,
      sectionPx: 16,
      bodyPx: 14,
      metaPx: 12,
      eyebrowPx: 11,
    },
  },
  motion: {
    pressScale: 0.982,
    pressDurationMs: 140,
    hoverDurationMs: 180,
    dropdownDurationMs: 200,
    dialogDurationMs: 240,
    screenFadeMs: 260,
    editorialRevealMs: 620,
    ease: [0.16, 1, 0.3, 1] as const,
  },
  spacing: {
    unit: 4,
    gutterMobile: 16,
    maxContentWidthWeb: 1200,
    minTouchTargetAndroidDp: 48,
    minTouchTargetWebPx: 44,
  },
  radii: {
    tagPx: 3,
    inputPx: 4,
    buttonPx: 4,
    cardPx: 6,
    sheetPx: 8,
  },
} as const;

export type BillSafeTokens = typeof BILLSAFE_TOKENS;
