// Pure helpers for BillSafe Faulty Product Analyzer Edge Function.
// Zero side effects, zero logging of user prompts or chat content.

export type SafetyLevel = 'stop_using' | 'get_it_checked' | 'no_warning_reported';
export type WarrantyLikelihood = 'likely' | 'unlikely' | 'cant_tell';
export type QuoteVerdict = 'lean_repair' | 'lean_replace' | 'need_more_info';
export type SourceMatchScope = 'exact_model' | 'brand' | 'category';

export interface ServerSafetyAssessment {
  level: SafetyLevel;
  label: string;
  triggeredSigns: string[];
  headline: string;
  immediateActions: string[];
  note: string;
}

export interface GroundedSource {
  title: string;
  url: string;
  domain: string;
  isOfficialManufacturer: boolean;
  matchScope: SourceMatchScope;
}

export interface StructuredAnalysisResult {
  safetySummary: string;
  warranty: {
    product: { status: WarrantyLikelihood; reason: string };
    part: { status: WarrantyLikelihood; reason: string };
    extended: { status: WarrantyLikelihood; reason: string };
  };
  safeChecks: string[];
  technicianQuestions: string[];
  quoteDecision: {
    verdict: QuoteVerdict;
    label: string;
    reasons: string[];
  };
  nextStep: string;
  modelRecognized: boolean;
}

const STOP_USING_PATTERNS: Array<[string, RegExp]> = [
  [
    'Burning smell or smoke',
    /\b(burn(ing|t|ed)?|smoke|smok(y|ing)|charred|melt(ing|ed)?|plastic smell|rubber smell|fumes?)\b|जलने|धुआं|కాలిన|పొగ/i,
  ],
  [
    'Sparks or fire',
    /\b(spark(s|ing|ed)?|arc(ing|ed)?|short\s*circuit|fire|flame(s)?|catch(ing)?\s+fire|explosion|blast)\b|चिंगारी|आग|మంట/i,
  ],
  [
    'Electric shock',
    /\b(electric\s+shock|electrocut(e|ed|ion)?|shock(ing|ed)?|body\s+current|tingl(e|ing)\s+(from|on)|zap(ped)?|live\s+wire|current\s+lag)\b|करंट|झटका|షాక్/i,
  ],
  [
    'Gas or chemical leak',
    /\b(gas\s+leak|leaking\s+gas|lpg|refrigerant\s+leak|freon|hissing\s+gas|rotten\s+egg|chemical\s+smell|gas\s+smell|smells?\s+like\s+gas)\b|गैस\s*लीक|గ్యాస్/i,
  ],
  [
    'Swollen battery',
    /\b(swollen|bloat(ed|ing)?|bulg(e|ing|ed)|puff(y|ed)|inflat(ed|ing)|battery\s+(expand|pop|lift)|screen\s+lift(ed|ing)?\s+(by|from)\s+battery)\b|फूल\s*गई|बैटरी\s*फूल|ఉబ్బిన/i,
  ],
];

const CHECK_WARNING_PATTERNS: Array<[string, RegExp]> = [
  [
    'Repeated breaker/MCB trip',
    /\b(trip(s|ping|ped)?\s+(the\s+)?(mcb|breaker|fuse|switch)|keeps?\s+tripping|blow(s|ing)?\s+fuse)\b/i,
  ],
  [
    'Water near power or cord',
    /\b(water\s+(near|on|in|inside|leaking\s+onto)\s+(plug|cord|wire|socket|motor|switch|power)|wet\s+(plug|cord|charger))\b/i,
  ],
  [
    'Extreme overheating',
    /\b(too\s+hot\s+to\s+touch|extreme(ly)?\s+hot|overheat(s|ing|ed)?|boiling\s+hot|scorching|hot\s+plug)\b/i,
  ],
  [
    'Damaged power cord or plug',
    /\b(frayed|exposed\s+wire|damaged\s+(cord|cable|plug)|loose\s+spark|cracked\s+charger|melted\s+plug)\b/i,
  ],
  [
    'Loud grinding or abnormal banging',
    /\b(grind(ing)?|metal\s+screech|violent(ly)?\s+shak|loud\s+bang|clicking\s+nonstop)\b/i,
  ],
];

export function assessServerSafety(text: string): ServerSafetyAssessment {
  const stopHits = STOP_USING_PATTERNS.filter(([, rx]) => rx.test(text)).map(([label]) => label);
  if (stopHits.length > 0) {
    const actions: string[] = [];
    if (stopHits.some((s) => s.includes('Gas'))) {
      actions.push('Turn off the supply valve only if safe to reach, open windows, and leave the area.');
      actions.push('Do not light matches, flip switches, or unplug nearby devices until the area is aired out.');
    } else {
      actions.push('Stop using it right away. Unplug only if the plug and floor are dry and safe to touch.');
    }
    if (stopHits.some((s) => s.includes('Swollen'))) {
      actions.push('Do not press, puncture, charge, or place the battery in household trash.');
    }
    actions.push('Do not open the unit or touch wiring, gas lines, or sealed parts.');
    actions.push('Contact an authorised service centre or qualified technician.');

    return {
      level: 'stop_using',
      label: 'Stop using',
      triggeredSigns: stopHits,
      headline: 'Stop using this product right away.',
      immediateActions: actions,
      note: 'Fixed safety rule triggered (overrides any AI suggestion).',
    };
  }

  const checkHits = CHECK_WARNING_PATTERNS.filter(([, rx]) => rx.test(text)).map(([label]) => label);
  if (checkHits.length > 0) {
    return {
      level: 'get_it_checked',
      label: 'Get it checked',
      triggeredSigns: checkHits,
      headline: 'Get it checked by a qualified technician before regular use.',
      immediateActions: [
        'Limit use until a technician inspects outside connections and tests the issue.',
        'Do not open the body or touch wiring, gas lines, or sealed parts.',
      ],
      note: 'Fixed warning rule triggered. This is not a safety guarantee.',
    };
  }

  return {
    level: 'no_warning_reported',
    label: 'No warning sign reported',
    triggeredSigns: [],
    headline: 'No warning sign reported.',
    immediateActions: [
      'Only try simple external checks (power outlet, filter dust, door seal).',
      'Do not open the unit or touch wiring, gas lines, or sealed parts.',
    ],
    note: 'Based only on what you shared. BillSafe cannot guarantee a faulty device is safe.',
  };
}

const LABELED_SERIAL_RX =
  /(?:s\/?n|serial(?:\s*(?:no|number|#))?|imei(?:\s*(?:no|number))?|invoice(?:\s*(?:no|number|#))?|order\s*id|bill\s*(?:no|#))\s*[:#\-]?\s*[A-Za-z0-9\-/]{5,24}/gi;
const EMAIL_RX = /[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}/g;
const GSTIN_RX = /\b\d{2}[A-Z]{5}\d{4}[A-Z][1-9A-Z]Z[0-9A-Z]\b/gi;
const IMEI_LONG_RX = /\b\d{14,17}\b/g;
const PHONE_RX = /(?:\+?91[\s-]?)?[6-9]\d{4}[\s-]?\d{5}\b|\b\d{10,12}\b/g;
const PIN_RX = /\b\d{6}\b/g;

/** Defense-in-depth PII scrubber run on the server before calling any AI provider. */
export function stripPii(raw: string): string {
  return raw
    .replace(LABELED_SERIAL_RX, '[removed]')
    .replace(EMAIL_RX, '[removed]')
    .replace(GSTIN_RX, '[removed]')
    .replace(IMEI_LONG_RX, '[removed]')
    .replace(PHONE_RX, '[removed]')
    .replace(PIN_RX, '[removed]')
    .replace(/\s{2,}/g, ' ')
    .trim();
}

export function extractJsonObject(text: string): Record<string, unknown> | null {
  const trimmed = text.trim();
  const fenced = trimmed.match(/```(?:json)?\s*([\s\S]*?)```/i);
  const candidate = fenced ? fenced[1].trim() : trimmed;
  try {
    const parsed = JSON.parse(candidate);
    return parsed && typeof parsed === 'object' && !Array.isArray(parsed)
      ? (parsed as Record<string, unknown>)
      : null;
  } catch {
    const start = candidate.indexOf('{');
    const end = candidate.lastIndexOf('}');
    if (start >= 0 && end > start) {
      try {
        const parsed = JSON.parse(candidate.slice(start, end + 1));
        return parsed && typeof parsed === 'object' && !Array.isArray(parsed)
          ? (parsed as Record<string, unknown>)
          : null;
      } catch {
        return null;
      }
    }
    return null;
  }
}

function normalizeToken(s: string): string {
  return s.toLowerCase().replace(/[^a-z0-9]/g, '');
}

function isOfficialDomain(hostnameOrTitle: string, brand: string): boolean {
  const host = hostnameOrTitle.toLowerCase();
  const brandKey = normalizeToken(brand);
  if (!brandKey || brandKey.length < 2) return false;
  // Common brand domain exceptions in India
  const aliases: Record<string, string[]> = {
    aosmith: ['aosmithindia', 'aosmith'],
    bluestar: ['bluestarindia', 'bluestar'],
    mi: ['mi.com', 'xiaomi'],
    redmi: ['mi.com', 'xiaomi'],
    poco: ['poco', 'mi.com'],
    vguard: ['vguard'],
    aquaguard: ['eurekaforbes', 'aquaguard'],
  };
  const needles = aliases[brandKey] ?? [brandKey];
  return needles.some((n) => {
    const label = n.includes('.') ? n : `${n}.`;
    return (
      host === n ||
      host.includes(`.${n}.`) ||
      host.startsWith(label) ||
      host.includes(`${n}india.`) ||
      host.includes(`${n}.com`) ||
      host.includes(`${n}.in`) ||
      host.includes(`${n}.co.in`)
    );
  });
}

export interface RawGroundingChunk {
  web?: { uri?: string; title?: string };
}

/**
 * Keeps only verified HTTPS grounding URLs returned by Google Search,
 * classifies exact_model / brand / category, and sorts official manufacturer pages first.
 */
export function classifyAndSortSources(
  chunks: RawGroundingChunk[] | undefined,
  brand: string,
  model: string,
): GroundedSource[] {
  if (!Array.isArray(chunks)) return [];
  const seen = new Set<string>();
  const modelKey = normalizeToken(model);
  const brandKey = normalizeToken(brand);
  const out: GroundedSource[] = [];

  for (const chunk of chunks) {
    const uri = chunk?.web?.uri?.trim() ?? '';
    if (!uri.startsWith('https://')) continue;
    if (seen.has(uri)) continue;
    seen.add(uri);

    let domain = '';
    try {
      domain = new URL(uri).hostname.replace(/^www\./i, '');
    } catch {
      continue;
    }

    const title = (chunk?.web?.title?.trim() || domain).slice(0, 120);
    const haystack = normalizeToken(`${title} ${uri}`);
    const matchScope: SourceMatchScope =
      modelKey.length >= 4 && haystack.includes(modelKey)
        ? 'exact_model'
        : brandKey.length >= 2 && haystack.includes(brandKey)
          ? 'brand'
          : 'category';

    const displayDomain = domain.includes('vertexaisearch.cloud.google.com') && title.includes('.')
      ? title.replace(/^www\./i, '').split(/\s+/)[0]
      : domain;

    out.push({
      title,
      url: uri,
      domain: displayDomain,
      isOfficialManufacturer: isOfficialDomain(displayDomain, brand) || isOfficialDomain(title, brand),
      matchScope,
    });
  }

  const scopeRank: Record<SourceMatchScope, number> = {
    exact_model: 0,
    brand: 1,
    category: 2,
  };

  out.sort((a, b) => {
    if (a.isOfficialManufacturer !== b.isOfficialManufacturer) {
      return a.isOfficialManufacturer ? -1 : 1;
    }
    return scopeRank[a.matchScope] - scopeRank[b.matchScope];
  });

  return out.slice(0, 8);
}

function asLikelihood(val: unknown): WarrantyLikelihood {
  const s = typeof val === 'string' ? val.toLowerCase().trim() : '';
  if (s === 'likely') return 'likely';
  if (s === 'unlikely') return 'unlikely';
  return 'cant_tell';
}

function asQuoteVerdict(val: unknown): { verdict: QuoteVerdict; label: string } {
  const s = typeof val === 'string' ? val.toLowerCase().trim() : '';
  if (s === 'lean_repair') return { verdict: 'lean_repair', label: 'Lean repair' };
  if (s === 'lean_replace') return { verdict: 'lean_replace', label: 'Lean replace' };
  return { verdict: 'need_more_info', label: 'Need more information' };
}

function asStringArray(val: unknown, maxLen: number): string[] {
  const unsafeStepRx = /(?:open|unscrew|dismantle|disassemble|remove\s+(?:the\s+)?(?:back|panel|cover|casing))\s+(?:the\s+)?(?:unit|body|panel|back|casing|cover)|touch\s+(?:the\s+)?(?:wir|gas|refrigerant|sealed|capacitor|compressor\s+terminal)/i;
  const negationRx = /\b(?:do\s+not|don't|never|avoid)\b/i;
  if (!Array.isArray(val)) return [];
  return val
    .map((item) => (typeof item === 'string' ? item.trim() : ''))
    .filter((item) => item.length > 0 && (negationRx.test(item) || !unsafeStepRx.test(item)))
    .slice(0, maxLen);
}

export function normalizeAnalysisResult(
  raw: Record<string, unknown> | null,
  hasQuoteAndPrice: boolean,
): StructuredAnalysisResult {
  const warrantyObj = (raw?.warranty && typeof raw.warranty === 'object' ? raw.warranty : {}) as Record<
    string,
    Record<string, unknown>
  >;
  const quoteObj = (raw?.quoteDecision && typeof raw.quoteDecision === 'object'
    ? raw.quoteDecision
    : {}) as Record<string, unknown>;

  const verdictInfo = hasQuoteAndPrice
    ? asQuoteVerdict(quoteObj.verdict)
    : { verdict: 'need_more_info' as QuoteVerdict, label: 'Need more information' };

  const defaultReasons = hasQuoteAndPrice
    ? ['Not enough reliable pricing details to decide.']
    : ['Add both a repair quote and replacement price to compare repair vs. replace.'];

  const reasons = asStringArray(quoteObj.reasons, 4);
  const safeChecks = asStringArray(raw?.safeChecks, 3);
  const technicianQuestions = asStringArray(raw?.technicianQuestions, 6);

  return {
    safetySummary:
      typeof raw?.safetySummary === 'string' && raw.safetySummary.trim().length > 0
        ? raw.safetySummary.trim().slice(0, 320)
        : 'Based only on the details shared. Always stop using any device that shows burning smell, smoke, sparks, shock, leak, or swelling.',
    warranty: {
      product: {
        status: asLikelihood(warrantyObj.product?.status),
        reason:
          typeof warrantyObj.product?.reason === 'string' && warrantyObj.product.reason.trim()
            ? warrantyObj.product.reason.trim().slice(0, 260)
            : "Can't tell from available details. Check your bill or brand warranty page.",
      },
      part: {
        status: asLikelihood(warrantyObj.part?.status),
        reason:
          typeof warrantyObj.part?.reason === 'string' && warrantyObj.part.reason.trim()
            ? warrantyObj.part.reason.trim().slice(0, 260)
            : "Can't tell if a specific part (like compressor or motor) has separate coverage.",
      },
      extended: {
        status: asLikelihood(warrantyObj.extended?.status),
        reason:
          typeof warrantyObj.extended?.reason === 'string' && warrantyObj.extended.reason.trim()
            ? warrantyObj.extended.reason.trim().slice(0, 260)
            : "Can't tell whether an extended warranty was bought or is still active.",
      },
    },
    safeChecks:
      safeChecks.length > 0
        ? safeChecks
        : ['Check that the wall socket and power switch are working with another safe device.'],
    technicianQuestions:
      technicianQuestions.length > 0
        ? technicianQuestions
        : [
            'Which exact part failed, and what proof shows it needs replacement?',
            'Is this part covered under any brand or part warranty?',
            'What is the written total cost (part + labour + visit fee)?',
            'How long is the warranty on this repair and replaced part?',
            'Is the replacement part genuine brand stock?',
          ],
    quoteDecision: {
      verdict: verdictInfo.verdict,
      label: verdictInfo.label,
      reasons: reasons.length > 0 ? reasons : defaultReasons,
    },
    nextStep:
      typeof raw?.nextStep === 'string' && raw.nextStep.trim().length > 0
        ? raw.nextStep.trim().slice(0, 260)
        : 'Confirm the brand warranty status before approving any paid repair.',
    modelRecognized: typeof raw?.modelRecognized === 'boolean' ? raw.modelRecognized : false,
  };
}

/**
 * Conservative worst-case cost estimate in micro-USD (Paid tier Gemini Flash + $14 / 1,000 search queries).
 * Counts overage rate so the daily cost cap never under-estimates real spend.
 */
export function estimateCostMicros(
  inputTokens: number,
  outputTokens: number,
  searchQueries: number,
): number {
  const inputMicros = Math.ceil((Math.max(0, inputTokens) / 1_000_000) * 500_000); // $0.50 / 1M
  const outputMicros = Math.ceil((Math.max(0, outputTokens) / 1_000_000) * 3_000_000); // $3.00 / 1M
  const searchMicros = Math.max(0, searchQueries) * 14_000; // $14 / 1,000 queries
  return inputMicros + outputMicros + searchMicros;
}
