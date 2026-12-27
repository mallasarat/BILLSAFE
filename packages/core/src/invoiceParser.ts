import { addDays, getTodayIstIso, parseIsoDateOrNull } from './dates.js';
import { normalizeGstin, validateGstin } from './gstin.js';
import type { AssetCategory } from './lifespan.js';
import { rupeesToPaise } from './money.js';

export interface ParsedInvoiceFields {
  sellerName: string | null;
  brand: string | null;
  category: AssetCategory;
  invoiceNumber: string | null;
  purchaseDate: string | null; // YYYY-MM-DD
  amountPaise: number | null;
  gstin: string | null;
  gstinValid: boolean;
  serialNumber: string | null;
  confidence: number; // 0..100 heuristic score
}

const KNOWN_SELLERS: Array<{ match: RegExp; name: string }> = [
  { match: /appario\s*retail/i, name: 'Appario Retail Private Limited' },
  { match: /retail\s*ez/i, name: 'RetailEZ Private Limited' },
  { match: /clicktech\s*retail/i, name: 'Clicktech Retail Private Limited' },
  { match: /amazon\.in|amazon\s+seller\s+services/i, name: 'Amazon India' },
  { match: /supercom\s*net/i, name: 'SuperComNet' },
  { match: /omni\s*tech\s*retail/i, name: 'OmniTech Retail' },
  { match: /flipkart/i, name: 'Flipkart' },
  { match: /reliance\s+digital|reliance\s+retail/i, name: 'Reliance Digital' },
  { match: /infiniti\s+retail|\bcroma\b/i, name: 'Croma (Infiniti Retail)' },
  { match: /vijay\s+sales/i, name: 'Vijay Sales' },
  { match: /myntra/i, name: 'Myntra' },
  { match: /apple\s+india|imagine\s+store/i, name: 'Apple India' },
];

const BRAND_RULES: Array<{ match: RegExp; brand: string; category: AssetCategory }> = [
  { match: /\bdaikin\b/i, brand: 'Daikin', category: 'ac' },
  { match: /\bvoltas\b/i, brand: 'Voltas', category: 'ac' },
  { match: /\bblue\s*star\b/i, brand: 'Blue Star', category: 'ac' },
  { match: /\blloyd\b/i, brand: 'Lloyd', category: 'ac' },
  { match: /\bcarrier\b/i, brand: 'Carrier', category: 'ac' },
  { match: /\blg\b/i, brand: 'LG', category: 'ac' },
  { match: /\bkent\b/i, brand: 'Kent', category: 'ro_purifier' },
  { match: /\baquaguard|eureka\s+forbes\b/i, brand: 'Aquaguard', category: 'ro_purifier' },
  { match: /\bapple|iphone|macbook|ipad\b/i, brand: 'Apple', category: 'smartphone' },
  { match: /\boneplus\b/i, brand: 'OnePlus', category: 'smartphone' },
  { match: /\bsamsung\b/i, brand: 'Samsung', category: 'smartphone' },
  { match: /\bxiaomi|redmi|poco\b/i, brand: 'Xiaomi', category: 'smartphone' },
  { match: /\bdell\b/i, brand: 'Dell', category: 'laptop' },
  { match: /\bh\.?p\.?\b|hewlett/i, brand: 'HP', category: 'laptop' },
  { match: /\blenovo|thinkpad|ideapad\b/i, brand: 'Lenovo', category: 'laptop' },
  { match: /\basus\b/i, brand: 'ASUS', category: 'laptop' },
  { match: /\bwhirlpool\b/i, brand: 'Whirlpool', category: 'washing_machine' },
  { match: /\bifb\b/i, brand: 'IFB', category: 'washing_machine' },
  { match: /\bbosch\b/i, brand: 'Bosch', category: 'washing_machine' },
  { match: /\bsony\b/i, brand: 'Sony', category: 'tv' },
  { match: /\bhao?ier\b/i, brand: 'Haier', category: 'refrigerator' },
  { match: /\bluminous|exide|amaron\b/i, brand: 'Luminous', category: 'inverter_battery' },
  { match: /\bmrf|ceat|apollo\s+tyre|michelin\b/i, brand: 'MRF', category: 'tyres' },
  { match: /\bao\s*smith|racold|havells\s+geyser\b/i, brand: 'AO Smith', category: 'water_heater' },
];

const MONTH_MAP: Record<string, string> = {
  jan: '01', january: '01',
  feb: '02', february: '02',
  mar: '03', march: '03',
  apr: '04', april: '04',
  may: '05',
  jun: '06', june: '06',
  jul: '07', july: '07',
  aug: '08', august: '08',
  sep: '09', sept: '09', september: '09',
  oct: '10', october: '10',
  nov: '11', november: '11',
  dec: '12', december: '12',
};

function inferCategoryFromText(text: string, fallback: AssetCategory): AssetCategory {
  if (/\bmacbook|laptop|notebook|thinkpad\b/i.test(text)) return 'laptop';
  if (/\bipad|tablet\b/i.test(text)) return 'tablet';
  if (/\biphone|smartphone|mobile\s+phone|5g\s+phone\b/i.test(text)) return 'smartphone';
  if (/\bsplit\s*ac|window\s*ac|air\s+conditioner|1\.5\s*ton|1\s*ton|2\s*ton\b/i.test(text)) return 'ac';
  if (/\bro\s+purifier|water\s+purifier|aquaguard\b/i.test(text)) return 'ro_purifier';
  if (/\brefrigerator|fridge\b/i.test(text)) return 'refrigerator';
  if (/\bwashing\s+machine|front\s+load|top\s+load\b/i.test(text)) return 'washing_machine';
  if (/\bgeyser|water\s+heater\b/i.test(text)) return 'water_heater';
  if (/\bled\s*tv|oled\s*tv|qled|smart\s*tv|television\b/i.test(text)) return 'tv';
  if (/\binverter|tubular\s+battery\b/i.test(text)) return 'inverter_battery';
  if (/\btyre|tire\b/i.test(text)) return 'tyres';
  if (/\bmicrowave|otg\b/i.test(text)) return 'microwave';
  if (/\bheadphone|earbud|airpods|soundbar|speaker\b/i.test(text)) return 'audio';
  return fallback;
}

function safeIsoInvoiceDate(year: number, month: number, day: number): string | null {
  if (!Number.isInteger(year) || !Number.isInteger(month) || !Number.isInteger(day)) return null;
  if (year < 2000 || month < 1 || month > 12 || day < 1 || day > 31) return null;
  const candidate = `${String(year).padStart(4, '0')}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`;
  if (!parseIsoDateOrNull(candidate)) return null;
  const maxFuture = addDays(getTodayIstIso(), 2);
  if (candidate > maxFuture) return null;
  return candidate;
}

function parseIndianDate(raw: string): string | null {
  // YYYY-MM-DD
  for (const m of raw.matchAll(/\b(20\d{2})[-/.](\d{1,2})[-/.](\d{1,2})\b/g)) {
    const valid = safeIsoInvoiceDate(Number(m[1]), Number(m[2]), Number(m[3]));
    if (valid) return valid;
  }

  // DD.MM.YYYY or DD/MM/YYYY or DD-MM-YYYY
  for (const m of raw.matchAll(/\b(\d{1,2})[-/.](\d{1,2})[-/.](20\d{2})\b/g)) {
    const valid = safeIsoInvoiceDate(Number(m[3]), Number(m[2]), Number(m[1]));
    if (valid) return valid;
  }

  // 14 Aug 2025 or 14-August-2025
  for (const m of raw.matchAll(/\b(\d{1,2})[\s,-]+([A-Za-z]{3,9})[\s,-]+(20\d{2})\b/g)) {
    const mo = m[2] ? MONTH_MAP[m[2].toLowerCase()] : undefined;
    if (mo) {
      const valid = safeIsoInvoiceDate(Number(m[3]), Number(mo), Number(m[1]));
      if (valid) return valid;
    }
  }

  // Aug 14, 2025
  for (const m of raw.matchAll(/\b([A-Za-z]{3,9})[\s,-]+(\d{1,2})[\s,-]+(20\d{2})\b/g)) {
    const mo = m[1] ? MONTH_MAP[m[1].toLowerCase()] : undefined;
    if (mo) {
      const valid = safeIsoInvoiceDate(Number(m[3]), Number(mo), Number(m[2]));
      if (valid) return valid;
    }
  }

  return null;
}

/**
 * Pure TypeScript heuristic extractor for Indian GST tax invoices (digital PDF text or OCR text).
 */
export function parseIndianInvoiceText(rawText: string): ParsedInvoiceFields {
  const text = rawText.replace(/\r/g, '\n');

  // 1. GSTIN (prefer valid checksum match)
  const gstinCandidates = text.match(/\b[0-9]{2}[A-Z0-9]{13}\b/gi) ?? [];
  let gstin: string | null = null;
  let gstinValid = false;
  for (const candidate of gstinCandidates) {
    const norm = normalizeGstin(candidate);
    const res = validateGstin(norm);
    if (res.valid) {
      gstin = norm;
      gstinValid = true;
      break;
    }
    if (!gstin && res.formatValid) {
      gstin = norm;
    }
  }

  // 2. Seller
  let sellerName: string | null = null;
  for (const s of KNOWN_SELLERS) {
    if (s.match.test(text)) {
      sellerName = s.name;
      break;
    }
  }
  if (!sellerName) {
    const soldBy = /sold\s+by\s*[:\-]?\s*([A-Za-z0-9 &.,()'-]{3,60})/i.exec(text);
    if (soldBy?.[1]) {
      sellerName = soldBy[1].split('\n')[0]?.trim() ?? null;
    }
  }

  // 3. Brand & Category
  let brand: string | null = null;
  let category: AssetCategory = 'other';
  for (const b of BRAND_RULES) {
    if (b.match.test(text)) {
      brand = b.brand;
      category = b.category;
      break;
    }
  }
  category = inferCategoryFromText(text, category);

  // 4. Invoice Number
  let invoiceNumber: string | null = null;
  const invPatterns = [
    /invoice\s*(?:no|number|#)\s*[:.\-]?\s*([A-Z0-9][A-Z0-9\-/]{3,30})/i,
    /tax\s+invoice\s*(?:no|#)\s*[:.\-]?\s*([A-Z0-9][A-Z0-9\-/]{3,30})/i,
    /bill\s*(?:no|number)\s*[:.\-]?\s*([A-Z0-9][A-Z0-9\-/]{3,30})/i,
  ];
  for (const pat of invPatterns) {
    const match = pat.exec(text);
    if (match?.[1]) {
      const candidate = match[1].trim();
      if (!/^(date|amount|total|gstin)$/i.test(candidate)) {
        invoiceNumber = candidate;
        break;
      }
    }
  }

  // 5. Purchase / Invoice Date
  let purchaseDate: string | null = null;
  const dateLabelMatch = /(?:invoice|order|bill)\s*date\s*[:\-]?\s*([^\n]{6,25})/i.exec(text);
  if (dateLabelMatch?.[1]) {
    purchaseDate = parseIndianDate(dateLabelMatch[1]);
  }
  if (!purchaseDate) {
    purchaseDate = parseIndianDate(text);
  }

  // 6. Total Amount (INR)
  let amountPaise: number | null = null;
  const amountPatterns = [
    /(?:grand\s+total|invoice\s+total|total\s+amount|net\s+payable|amount\s+payable|total\s+price)\s*[:\-]?\s*(?:rs\.?|inr|₹)?\s*([\d,]+(?:\.\d{1,2})?)/gi,
    /(?:₹|rs\.?|inr)\s*([\d,]{3,}(?:\.\d{1,2})?)/gi,
  ];
  for (let i = 0; i < amountPatterns.length; i++) {
    const pat = amountPatterns[i];
    if (!pat) continue;
    const matches = [...text.matchAll(pat)];
    if (matches.length > 0) {
      const values = matches
        .map((m) => rupeesToPaise(m[1] ?? '0'))
        .filter((v) => v >= 10_000 && v <= 500_000_000); // Rs. 100 .. Rs. 50L sanity range
      if (values.length > 0) {
        amountPaise = i === 0 ? (values[values.length - 1] ?? null) : Math.max(...values);
        break;
      }
    }
  }

  // 7. Serial / IMEI
  let serialNumber: string | null = null;
  const serialMatch = /(?:serial\s*(?:no|number)|s\/n|imei(?:\s*1)?)\s*[:.\-#]?\s*([A-Z0-9][A-Z0-9\-]{5,24})/i.exec(text);
  if (serialMatch?.[1]) {
    serialNumber = serialMatch[1].trim().toUpperCase();
  }

  let confidence = 0;
  if (gstin) confidence += gstinValid ? 25 : 10;
  if (invoiceNumber) confidence += 20;
  if (purchaseDate) confidence += 20;
  if (amountPaise) confidence += 20;
  if (sellerName) confidence += 10;
  if (brand) confidence += 5;

  return {
    sellerName,
    brand,
    category,
    invoiceNumber,
    purchaseDate,
    amountPaise,
    gstin,
    gstinValid,
    serialNumber,
    confidence: Math.min(100, confidence),
  };
}
