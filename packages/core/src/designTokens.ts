/**
 * BillSafe Shared Design Tokens — Direction A: Light 60-30-10
 *
 * Ratio:
 *   60% Dominant (Neutral)  -> canvas (#F4FAFB), surface (#FFFFFF), ink (#061820), muted (#2C4A57)
 *   30% Secondary           -> header (#07222E), blueText (#005B85), tint (#DCF2FF), rules (#CFE0E8)
 *   10% Raw Signal Accents  -> #00FFFF, #00AEFF, #00DE94, #00FF52
 *
 * WCAG AA/AAA contract:
 *   Raw #00FFFF / #00AEFF / #00DE94 / #00FF52 are ONLY used on dark surfaces (#07222E)
 *   or as fills paired with dark ink (#061820). Derived darker values (#005B85, #006644,
 *   #005E22) are used for readable text on light surfaces.
 */
export const BILLSAFE_TOKENS = {
  ratio: {
    dominant: 60,
    secondary: 30,
    accent: 10,
  },
  colors: {
    // 60% Dominant Neutrals
    canvas: '#F4FAFB',
    surface: '#FFFFFF',
    surfaceMuted: '#EBF4F7',
    ink: '#061820',
    inkMuted: '#2C4A57',
    inkSubtle: '#4E6A77',
    line: '#CFE0E8',
    lineStrong: '#B6CDD6',

    // 30% Secondary (deep cyan-blue tonal ramp)
    header: '#07222E',
    headerText: '#FFFFFF',
    headerMuted: '#BBD8E4',
    headerRule: '#2D5566',
    secondaryText: '#005B85',
    secondaryTint: '#DCF2FF',

    // 10% Raw Signal Accents (exact user hexes)
    accentCyan: '#00FFFF',
    accentBlue: '#00AEFF',
    accentMint: '#00DE94',
    accentGreen: '#00FF52',

    // Derived readable light-mode tokens (same hue families)
    mintSoft: '#DCFAF0',
    mintText: '#006644',
    greenSoft: '#DDFCE6',
    greenText: '#005E22',

    // Semantic Caution / Ended (always paired with text label)
    amberBg: '#FFF2CC',
    amberRow: '#FFF9E6',
    amberBorder: '#E5C56D',
    amberText: '#8A4B00',

    redBg: '#FCE8EA',
    redBorder: '#F2BAC0',
    redText: '#9E1C28',
  },
  typography: {
    fontStack:
      '"Noto Sans", "Noto Sans Devanagari", "Noto Sans Telugu", system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif',
    monoStack:
      'ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, "Liberation Mono", "Courier New", monospace',
    tabularNumerals: 'tnum',
    scale: {
      titlePx: 22,
      eyebrowPx: 10.5,
      rowTitlePx: 15,
      bodyPx: 14,
      metaPx: 12,
    },
  },
  spacing: {
    unit: 4,
    gutterMobile: 20,
    maxContentWidthWeb: 720,
    minTouchTargetAndroidDp: 48,
    minTouchTargetWebPx: 44,
  },
  radii: {
    tagPx: 4,
    inputPx: 6,
    buttonPx: 8,
    sheetPx: 14,
  },
} as const;

export type BillSafeTokens = typeof BILLSAFE_TOKENS;
