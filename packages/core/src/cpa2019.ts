import { SHARED_CPA_2019_RULES_DATA } from './generated/sharedData.js';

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

export const CPA_LAST_VERIFIED: string = SHARED_CPA_2019_RULES_DATA.lastVerified;

/**
 * Consumer Protection Act, 2019 rules & escalation ladder loaded from packages/core/data/cpa2019Rules.json
 * (single source of truth shared by web and Android).
 */
export const ESCALATION_LADDER: EscalationStep[] = SHARED_CPA_2019_RULES_DATA.escalationLadder.map((s) => ({
  ...s,
  checklist: [...s.checklist],
}));

/**
 * Calculates pecuniary jurisdiction & statutory filing fee under CPA 2019 (consideration-paid basis).
 */
export function calculateCpaJurisdiction(considerationPaidPaise: number): CpaJurisdictionResult {
  const safe = Math.max(0, Math.round(considerationPaidPaise));
  const jSlab =
    SHARED_CPA_2019_RULES_DATA.jurisdictionSlabs.find(
      (s) => s.maxPaise === null || safe <= s.maxPaise
    ) ?? SHARED_CPA_2019_RULES_DATA.jurisdictionSlabs[SHARED_CPA_2019_RULES_DATA.jurisdictionSlabs.length - 1]!;

  const feeSlab =
    SHARED_CPA_2019_RULES_DATA.filingFeeSlabs.find(
      (s) => s.maxPaise === null || safe <= s.maxPaise
    ) ?? SHARED_CPA_2019_RULES_DATA.filingFeeSlabs[SHARED_CPA_2019_RULES_DATA.filingFeeSlabs.length - 1]!;

  const filingFeePaise = feeSlab.feePaise;
  const filingFeeLabel =
    filingFeePaise === 0
      ? 'NIL (Free up to Rs. 5 lakh)'
      : `Rs. ${(filingFeePaise / 100).toLocaleString('en-IN')}`;

  return {
    considerationPaidPaise: safe,
    level: jSlab.level,
    commissionName: jSlab.commissionName,
    slabLabel: jSlab.slabLabel,
    filingFeePaise,
    filingFeeLabel,
    portalUrl: SHARED_CPA_2019_RULES_DATA.portalUrl,
    portalName: SHARED_CPA_2019_RULES_DATA.portalName,
    sourceLabel: SHARED_CPA_2019_RULES_DATA.sourceLabel,
    sourceUrl: SHARED_CPA_2019_RULES_DATA.sourceUrl,
    feeVerificationNote: SHARED_CPA_2019_RULES_DATA.feeVerificationNote,
    limitationYears: SHARED_CPA_2019_RULES_DATA.limitationYears,
    notes: [...SHARED_CPA_2019_RULES_DATA.notes],
    lastVerified: CPA_LAST_VERIFIED,
  };
}
