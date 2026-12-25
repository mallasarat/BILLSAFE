/**
 * BillSafe Shared Design Tokens — Light Glass (Butter Yellow & Light Green)
 *
 * Palette:
 *   canvas       #FFFBEA  (page background)
 *   glow-yellow  #FFF1A8  (soft glow, top left)
 *   glow-green   #D5F2B8  (soft glow, right side)
 *   primary      #CDEB8B  (main button, selected state)
 *   secondary    #FFF3B8  (secondary button)
 *   header       #EEF7DA  (header tint)
 *   line         #DDE8C8  (dividers and borders)
 *   controlLine  #6E825B  (interactive button/control border, 4.04:1 on canvas — WCAG 1.4.11)
 *   ink          #233029  (text, dark button)
 *   ink-muted    #45544B  (secondary text)
 *
 * Status colors stay distinct from the theme and are always paired with text:
 *   ok / active  #006644 on #DCFAF0
 *   warn / soon  #8A4B00 on #FFF2CC / #FFF9E6
 *   error        #B3261E on #FCE8EA
 *
 * Glass contract:
 *   Blur ONLY on header, bottom bar, summary cards, and sheets (never stacked,
 *   never on long lists or forms). Provide solid fallbacks for unsupported browsers
 *   and prefers-reduced-transparency.
 */
export const BILLSAFE_TOKENS = {
  colors: {
    // Core Light Glass palette
    canvas: '#FFFBEA',
    glowYellow: '#FFF1A8',
    glowGreen: '#D5F2B8',
    primary: '#CDEB8B',
    primaryHover: '#C1E278',
    secondary: '#FFF3B8',
    secondaryHover: '#FCEB99',
    header: '#EEF7DA',
    line: '#DDE8C8',
    controlBorder: '#6E825B',
    ink: '#233029',
    inkMuted: '#45544B',
    inkOnDark: '#FFFFFF',

    // Translucent surfaces
    surface: '#FFFFFF',
    surfaceGlass: 'rgba(255, 255, 255, 0.55)',
    surfaceHeaderGlass: 'rgba(238, 247, 218, 0.72)',
    surfaceBottomGlass: 'rgba(255, 255, 255, 0.68)',
    surfaceList: 'rgba(255, 255, 255, 0.90)',
    surfaceMuted: '#F5F7E8',

    // Status: Active / OK (distinct from theme)
    statusOkBg: '#DCFAF0',
    statusOkBorder: '#78B9A0',
    statusOkText: '#006644',

    // Status: Warning / Soon / Day-300 Cutoff
    statusWarnBg: '#FFF2CC',
    statusWarnRow: '#FFF9E6',
    statusWarnBorder: '#C49D3D',
    statusWarnText: '#8A4B00',

    // Status: Error / Ended (#B3261E per spec)
    statusErrorBg: '#FCE8EA',
    statusErrorBorder: '#D98A86',
    statusErrorText: '#B3261E',
  },
  glass: {
    panelAlpha: 0.55,
    headerAlpha: 0.72,
    bottomBarAlpha: 0.68,
    listAlpha: 0.90,
    blurPx: 14,
    saturatePercent: 140,
    shadowWeb: '0 6px 24px rgba(35, 48, 41, 0.10)',
    borderColor: '#FFFFFF',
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
