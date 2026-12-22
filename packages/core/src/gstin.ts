export const GSTIN_ALPHABET = '0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ';

export const INDIAN_STATE_CODES: Record<string, string> = {
  '01': 'Jammu & Kashmir',
  '02': 'Himachal Pradesh',
  '03': 'Punjab',
  '04': 'Chandigarh',
  '05': 'Uttarakhand',
  '06': 'Haryana',
  '07': 'Delhi',
  '08': 'Rajasthan',
  '09': 'Uttar Pradesh',
  '10': 'Bihar',
  '11': 'Sikkim',
  '12': 'Arunachal Pradesh',
  '13': 'Nagaland',
  '14': 'Manipur',
  '15': 'Mizoram',
  '16': 'Tripura',
  '17': 'Meghalaya',
  '18': 'Assam',
  '19': 'West Bengal',
  '20': 'Jharkhand',
  '21': 'Odisha',
  '22': 'Chhattisgarh',
  '23': 'Madhya Pradesh',
  '24': 'Gujarat',
  '26': 'Dadra & Nagar Haveli and Daman & Diu',
  '27': 'Maharashtra',
  '28': 'Andhra Pradesh (old)',
  '29': 'Karnataka',
  '30': 'Goa',
  '31': 'Lakshadweep',
  '32': 'Kerala',
  '33': 'Tamil Nadu',
  '34': 'Puducherry',
  '35': 'Andaman & Nicobar Islands',
  '36': 'Telangana',
  '37': 'Andhra Pradesh',
  '38': 'Ladakh',
  '97': 'Other Territory',
};

const ENTITY_TYPES: Record<string, string> = {
  C: 'Company',
  P: 'Proprietorship / Individual',
  H: 'Hindu Undivided Family (HUF)',
  F: 'Partnership Firm',
  A: 'Association of Persons (AOP)',
  T: 'Trust',
  B: 'Body of Individuals (BOI)',
  L: 'Local Authority',
  J: 'Artificial Juridical Person',
  G: 'Government',
};

const GSTIN_REGEX = /^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z]{1}[1-9A-Z]{1}Z[0-9A-Z]{1}$/;

export interface GstinValidationResult {
  normalized: string;
  valid: boolean;
  formatValid: boolean;
  checksumValid: boolean;
  expectedChecksum: string | null;
  stateCode: string | null;
  stateName: string | null;
  pan: string | null;
  entityType: string | null;
  issues: string[];
}

export function normalizeGstin(raw: string): string {
  return raw.replace(/[^a-zA-Z0-9]/g, '').toUpperCase();
}

/**
 * Computes the official mod-36 Luhn-like check digit for the first 14 chars of a GSTIN.
 */
export function computeGstinChecksum(first14: string): string {
  const input = first14.toUpperCase();
  if (input.length !== 14) {
    throw new Error('GSTIN checksum input must be exactly 14 characters.');
  }

  let sum = 0;
  for (let i = 0; i < 14; i++) {
    const ch = input[i];
    if (!ch) throw new Error('Invalid character index.');
    const codePoint = GSTIN_ALPHABET.indexOf(ch);
    if (codePoint === -1) {
      throw new Error(`Invalid character "${ch}" in GSTIN.`);
    }
    const factor = i % 2 === 0 ? 1 : 2;
    const product = codePoint * factor;
    const quotient = Math.floor(product / 36);
    const remainder = product % 36;
    sum += quotient + remainder;
  }

  const checkCodePoint = (36 - (sum % 36)) % 36;
  return GSTIN_ALPHABET[checkCodePoint] ?? '0';
}

export function validateGstin(raw: string | null | undefined): GstinValidationResult {
  const normalized = normalizeGstin(raw ?? '');
  const issues: string[] = [];

  if (!normalized) {
    return {
      normalized: '',
      valid: false,
      formatValid: false,
      checksumValid: false,
      expectedChecksum: null,
      stateCode: null,
      stateName: null,
      pan: null,
      entityType: null,
      issues: ['GSTIN is missing on this invoice.'],
    };
  }

  if (normalized.length !== 15) {
    issues.push(`GSTIN must be 15 characters (found ${normalized.length}).`);
  }

  const formatValid = GSTIN_REGEX.test(normalized);
  if (normalized.length === 15 && !formatValid) {
    issues.push('GSTIN does not match the official 15-character structure (2-digit state + 10-char PAN + entity + Z + check char).');
  }

  const stateCode = normalized.length >= 2 ? normalized.slice(0, 2) : null;
  const stateName = stateCode ? (INDIAN_STATE_CODES[stateCode] ?? null) : null;
  if (stateCode && normalized.length >= 2 && !stateName) {
    issues.push(`State code "${stateCode}" is not a recognized Indian GST state code.`);
  }

  const pan = normalized.length >= 12 ? normalized.slice(2, 12) : null;
  const entityChar = normalized.length >= 6 ? (normalized[5] ?? '') : '';
  const entityType = ENTITY_TYPES[entityChar] ?? null;

  let expectedChecksum: string | null = null;
  let checksumValid = false;
  if (normalized.length === 15 && /^[0-9A-Z]{14}$/.test(normalized.slice(0, 14))) {
    expectedChecksum = computeGstinChecksum(normalized.slice(0, 14));
    checksumValid = normalized[14] === expectedChecksum;
    if (!checksumValid) {
      issues.push(`Invalid checksum digit "${normalized[14]}" (expected "${expectedChecksum}"). Possible typo or tampered invoice.`);
    }
  }

  const valid = formatValid && checksumValid && stateName !== null;

  return {
    normalized,
    valid,
    formatValid,
    checksumValid,
    expectedChecksum,
    stateCode,
    stateName,
    pan,
    entityType,
    issues,
  };
}
