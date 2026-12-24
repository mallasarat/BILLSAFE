export type CommissionLevel = 'district' | 'state' | 'national';

export interface CpaJurisdictionResult {
  considerationPaidPaise: number;
  level: CommissionLevel;
  commissionName: string;
  slabLabel: string;
  filingFeePaise: number;
  filingFeeLabel: string;
  portalUrl: string;
  portalName: string;
  sourceLabel: string;
  sourceUrl: string;
  feeVerificationNote: string;
  limitationYears: number;
  notes: string[];
  lastVerified: string;
}

export interface EscalationStep {
  step: number;
  stage: 'seller' | 'brand' | 'nch' | 'ejagriti';
  title: string;
  waitDays: number;
  channel: string;
  summary: string;
  checklist: string[];
}

export const CPA_LAST_VERIFIED = '2026-12-01';

/**
 * Consumer Protection Act, 2019 & Consumer Protection (Consumer Disputes Redressal Commissions) Rules, 2020
 * (as amended in Dec 2021 pecuniary jurisdiction revision — based on *consideration paid* for goods/services).
 * Informational guidance only; not legal advice.
 */
export const ESCALATION_LADDER: EscalationStep[] = [
  {
    step: 1,
    stage: 'seller',
    title: 'Seller / Marketplace Escalation',
    waitDays: 7,
    channel: 'Email / Order Support Chat',
    summary: 'Send written notice with invoice number, defect photos, and exact remedy (repair, replacement, or refund).',
    checklist: [
      'Attach invoice PDF or clear receipt photo',
      'State exact date defect started and order/invoice number',
      'Request written response and ticket ID within 7 days',
    ],
  },
  {
    step: 2,
    stage: 'brand',
    title: 'Brand Nodal / Grievance Officer',
    waitDays: 10,
    channel: 'Grievance Email + Service Job Sheet',
    summary: 'Escalate past standard call-center support to the statutory Grievance Officer with all prior ticket IDs.',
    checklist: [
      'Keep every service-center job sheet / DOA denial slip',
      'Include serial/IMEI number and GSTIN verification status',
      'Set a clear 7–10 day deadline before statutory escalation',
    ],
  },
  {
    step: 3,
    stage: 'nch',
    title: 'National Consumer Helpline (NCH)',
    waitDays: 15,
    channel: 'Call 1915 or consumerhelpline.gov.in',
    summary: 'Free government pre-litigation mediation docket. Most major Indian brands respond once a NCH docket is generated.',
    checklist: [
      'Register grievance online at consumerhelpline.gov.in or dial 1915',
      'Upload invoice + brand denial emails under one PDF',
      'Save the NCH docket number for your e-Jagriti filing',
    ],
  },
  {
    step: 4,
    stage: 'ejagriti',
    title: 'Consumer Commission via e-Jagriti',
    waitDays: 30,
    channel: 'e-jagriti.gov.in (Online Filing)',
    summary: 'File a formal consumer complaint online under CPA 2019 without needing a lawyer. Generally within 2 years of cause of action (Section 69).',
    checklist: [
      'Verify pecuniary jurisdiction based on consideration paid',
      'Prepare chronological List of Dates + numbered Annexures',
      'Attach invoice, warranty terms, job sheets, and NCH docket',
      'Pay statutory e-filing fee (NIL up to Rs. 5 lakh)',
    ],
  },
];

const LAKH_PAISE = 100_000 * 100;
const CRORE_PAISE = 10_000_000 * 100;

/**
 * Calculates pecuniary jurisdiction & statutory filing fee under CPA 2019 (consideration-paid basis).
 */
export function calculateCpaJurisdiction(considerationPaidPaise: number): CpaJurisdictionResult {
  const safe = Math.max(0, Math.round(considerationPaidPaise));
  let level: CommissionLevel;
  let commissionName: string;
  let slabLabel: string;

  if (safe <= 50 * LAKH_PAISE) {
    level = 'district';
    commissionName = 'District Consumer Disputes Redressal Commission (DCDRC)';
    slabLabel = 'Consideration paid up to Rs. 50 lakh';
  } else if (safe <= 2 * CRORE_PAISE) {
    level = 'state';
    commissionName = 'State Consumer Disputes Redressal Commission (SCDRC)';
    slabLabel = 'Consideration paid above Rs. 50 lakh up to Rs. 2 crore';
  } else {
    level = 'national';
    commissionName = 'National Consumer Disputes Redressal Commission (NCDRC)';
    slabLabel = 'Consideration paid above Rs. 2 crore';
  }

  let filingFeePaise = 0;
  if (safe <= 5 * LAKH_PAISE) {
    filingFeePaise = 0;
  } else if (safe <= 10 * LAKH_PAISE) {
    filingFeePaise = 200 * 100;
  } else if (safe <= 20 * LAKH_PAISE) {
    filingFeePaise = 400 * 100;
  } else if (safe <= 50 * LAKH_PAISE) {
    filingFeePaise = 1000 * 100;
  } else if (safe <= 1 * CRORE_PAISE) {
    filingFeePaise = 2000 * 100;
  } else if (safe <= 2 * CRORE_PAISE) {
    filingFeePaise = 2500 * 100;
  } else if (safe <= 4 * CRORE_PAISE) {
    filingFeePaise = 3000 * 100;
  } else if (safe <= 6 * CRORE_PAISE) {
    filingFeePaise = 4000 * 100;
  } else if (safe <= 8 * CRORE_PAISE) {
    filingFeePaise = 5000 * 100;
  } else if (safe <= 10 * CRORE_PAISE) {
    filingFeePaise = 6000 * 100;
  } else {
    filingFeePaise = 7500 * 100;
  }

  const filingFeeLabel = filingFeePaise === 0 ? 'NIL (Free up to Rs. 5 lakh)' : `Rs. ${(filingFeePaise / 100).toLocaleString('en-IN')}`;

  return {
    considerationPaidPaise: safe,
    level,
    commissionName,
    slabLabel,
    filingFeePaise,
    filingFeeLabel,
    portalUrl: 'https://e-jagriti.gov.in',
    portalName: 'e-Jagriti Portal',
    sourceLabel: 'Consumer Protection Act, 2019 & e-Jagriti Portal',
    sourceUrl: 'https://e-jagriti.gov.in',
    feeVerificationNote:
      'Filing fee slabs are based on the repository reference rules (last recorded 2026-12-01) and were not re-verified against live Gazette notifications. Confirm current fees on e-jagriti.gov.in before paying.',
    limitationYears: 2,
    notes: [
      'Jurisdiction is determined by the actual consideration paid for the goods/service, not the compensation claimed.',
      'Under Section 69 of the Consumer Protection Act, 2019, complaints should generally be filed within 2 years from when the defect/cause of action arose.',
      'Informational guidance only — not legal advice. Verify current fee rules on e-jagriti.gov.in before filing.',
    ],
    lastVerified: CPA_LAST_VERIFIED,
  };
}
