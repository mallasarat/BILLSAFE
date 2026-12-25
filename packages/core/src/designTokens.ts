/**
 * BillSafe Shared Design Tokens — Clean Warm Glass (Zero green tint)
 *
 * Palette:
 *   canvas       #FAF8F2  (warm alabaster page background)
 *   glow-yellow  #FFF2C2  (subtle champagne glow, top left)
 *   glow-green   #F2ECE0  (soft warm pearl glow, right side — key kept for compat)
 *   primary      #FFE58F  (sunlit butter accent / main button, 13.2:1 with ink)
 *   secondary    #F5F1E6  (soft neutral cream secondary button)
 *   header       #FFFFFF  (frosted white header glass)
 *   line         #E7E3D8  (clean neutral hairline divider)
 *   controlLine  #858074  (neutral stone control border, 3.70:1 on canvas — WCAG 1.4.11)
 *   ink          #1D2622  (deep charcoal ink)
 *   ink-muted    #525C57  (secondary text, 6.53:1 on canvas)
 *
 * Status colors stay distinct from the theme and are always paired with text:
 *   ok / active  #046C4E on #E6F7F1
 *   warn / soon  #8A4B00 on #FFF3D6 / #FFF9EC
 *   error        #B3261E on #FCEBEA
 *
 * Glass contract:
 *   Blur ONLY on header, bottom bar, summary cards, and sheets (never stacked,
 *   never on long lists or forms). Provide solid fallbacks for unsupported browsers
 *   and prefers-reduced-transparency.
 */
export const BILLSAFE_TOKENS = {
  colors: {
    // Core Clean Warm Glass palette
    canvas: '#FAF8F2',
    glowYellow: '#FFF2C2',
    glowGreen: '#F2ECE0',
    primary: '#FFE58F',
    primaryHover: '#FFDC6E',
    secondary: '#F5F1E6',
    secondaryHover: '#EBE5D5',
    header: '#FFFFFF',
    line: '#E7E3D8',
    controlBorder: '#858074',
    ink: '#1D2622',
    inkMuted: '#525C57',
    inkOnDark: '#FFFFFF',

    // Translucent frosted white glass surfaces
    surface: '#FFFFFF',
    surfaceGlass: 'rgba(255, 255, 255, 0.80)',
    surfaceHeaderGlass: 'rgba(255, 255, 255, 0.82)',
    surfaceBottomGlass: 'rgba(255, 255, 255, 0.86)',
    surfaceList: 'rgba(255, 255, 255, 0.94)',
    surfaceMuted: '#F5F2EB',

    // Status: Active / OK (distinct from theme)
    statusOkBg: '#E6F7F1',
    statusOkBorder: '#9AD5C0',
    statusOkText: '#046C4E',

    // Status: Warning / Soon / Day-300 Cutoff
    statusWarnBg: '#FFF3D6',
    statusWarnRow: '#FFF9EC',
    statusWarnBorder: '#D9B45A',
    statusWarnText: '#8A4B00',

    // Status: Error / Ended (#B3261E per spec)
    statusErrorBg: '#FCEBEA',
    statusErrorBorder: '#DFA19D',
    statusErrorText: '#B3261E',
  },
  glass: {
    panelAlpha: 0.80,
    headerAlpha: 0.82,
    bottomBarAlpha: 0.86,
    listAlpha: 0.94,
    blurPx: 18,
    saturatePercent: 160,
    shadowWeb: '0 0 0 1px rgba(29, 38, 34, 0.06), 0 8px 28px rgba(29, 38, 34, 0.06)',
    borderColor: 'rgba(255, 255, 255, 0.92)',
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
      titlePx: 24,
      eyebrowPx: 11,
      rowTitlePx: 14.5,
      bodyPx: 14,
      metaPx: 12,
    },
  },
  motion: {
    pressScale: 0.97,
    pressDurationMs: 100,
    screenFadeMs: 200,
  },
  spacing: {
    unit: 4,
    gutterMobile: 16,
    maxContentWidthWeb: 720,
    minTouchTargetAndroidDp: 48,
    minTouchTargetWebPx: 44,
  },
  radii: {
    tagPx: 6,
    inputPx: 10,
    buttonPx: 10,
    cardPx: 14,
    sheetPx: 16,
  },
} as const;

export type BillSafeTokens = typeof BILLSAFE_TOKENS;
