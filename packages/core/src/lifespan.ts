import { diffDays, getTodayIstIso } from './dates.js';

export type AssetCategory =
  | 'ac'
  | 'refrigerator'
  | 'washing_machine'
  | 'ro_purifier'
  | 'water_heater'
  | 'tv'
  | 'smartphone'
  | 'laptop'
  | 'tablet'
  | 'inverter_battery'
  | 'tyres'
  | 'vehicle'
  | 'audio'
  | 'microwave'
  | 'other';

export interface CategoryBenchmark {
  category: AssetCategory;
  label: string;
  defaultWarrantyMonths: number;
  expectedLifespanMonths: number;
  annualMaintenanceHintPaise: number;
  peakResaleMonths: number;
  resaleNote: string;
}

export const ASSET_BENCHMARKS: Record<AssetCategory, CategoryBenchmark> = {
  ac: {
    category: 'ac',
    label: 'Air Conditioner (AC)',
    defaultWarrantyMonths: 12,
    expectedLifespanMonths: 120,
    annualMaintenanceHintPaise: 120000,
    peakResaleMonths: 60,
    resaleNote: 'Inverter PCB & compressor coverage often runs longer than comprehensive warranty.',
  },
  refrigerator: {
    category: 'refrigerator',
    label: 'Refrigerator',
    defaultWarrantyMonths: 12,
    expectedLifespanMonths: 120,
    annualMaintenanceHintPaise: 50000,
    peakResaleMonths: 72,
    resaleNote: 'Check 10-year compressor warranty vs 1-year comprehensive cover.',
  },
  washing_machine: {
    category: 'washing_machine',
    label: 'Washing Machine',
    defaultWarrantyMonths: 24,
    expectedLifespanMonths: 96,
    annualMaintenanceHintPaise: 80000,
    peakResaleMonths: 48,
    resaleNote: 'Hard water scale kills drums early in Indian metros — descale every 6 months.',
  },
  ro_purifier: {
    category: 'ro_purifier',
    label: 'RO Water Purifier',
    defaultWarrantyMonths: 12,
    expectedLifespanMonths: 84,
    annualMaintenanceHintPaise: 350000,
    peakResaleMonths: 42,
    resaleNote: 'Sediment/carbon filters typically need replacement every 6–12 months.',
  },
  water_heater: {
    category: 'water_heater',
    label: 'Water Heater / Geyser',
    defaultWarrantyMonths: 24,
    expectedLifespanMonths: 96,
    annualMaintenanceHintPaise: 60000,
    peakResaleMonths: 60,
    resaleNote: 'Inner tank warranty often differs from heating element coverage.',
  },
  tv: {
    category: 'tv',
    label: 'Smart TV',
    defaultWarrantyMonths: 12,
    expectedLifespanMonths: 84,
    annualMaintenanceHintPaise: 0,
    peakResaleMonths: 36,
    resaleNote: 'Panel failures dominate post-warranty cost — verify extended cover before Day 300.',
  },
  smartphone: {
    category: 'smartphone',
    label: 'Smartphone',
    defaultWarrantyMonths: 12,
    expectedLifespanMonths: 42,
    annualMaintenanceHintPaise: 150000,
    peakResaleMonths: 24,
    resaleNote: 'Resale value drops sharply after 24–30 months or major OS support cutoff.',
  },
  laptop: {
    category: 'laptop',
    label: 'Laptop',
    defaultWarrantyMonths: 12,
    expectedLifespanMonths: 60,
    annualMaintenanceHintPaise: 150000,
    peakResaleMonths: 36,
    resaleNote: 'Clean vents and thermal paste every 18 months to extend board lifespan.',
  },
  tablet: {
    category: 'tablet',
    label: 'Tablet / iPad',
    defaultWarrantyMonths: 12,
    expectedLifespanMonths: 54,
    annualMaintenanceHintPaise: 0,
    peakResaleMonths: 30,
    resaleNote: 'Original GST invoice boosts resale quotes significantly.',
  },
  inverter_battery: {
    category: 'inverter_battery',
    label: 'Inverter / Battery',
    defaultWarrantyMonths: 36,
    expectedLifespanMonths: 60,
    annualMaintenanceHintPaise: 60000,
    peakResaleMonths: 42,
    resaleNote: 'Top up distilled water every 3 months; pro-rata warranty depends on invoice date.',
  },
  tyres: {
    category: 'tyres',
    label: 'Car / Bike Tyres',
    defaultWarrantyMonths: 36,
    expectedLifespanMonths: 48,
    annualMaintenanceHintPaise: 80000,
    peakResaleMonths: 36,
    resaleNote: 'Alignment & rotation every 5,000–10,000 km keeps tread warranty valid.',
  },
  vehicle: {
    category: 'vehicle',
    label: 'Two-Wheeler / Car',
    defaultWarrantyMonths: 36,
    expectedLifespanMonths: 120,
    annualMaintenanceHintPaise: 600000,
    peakResaleMonths: 60,
    resaleNote: 'Track PUC (6 mo) and third-party/comprehensive insurance (12 mo) religiously.',
  },
  audio: {
    category: 'audio',
    label: 'Headphones / Speaker',
    defaultWarrantyMonths: 12,
    expectedLifespanMonths: 36,
    annualMaintenanceHintPaise: 0,
    peakResaleMonths: 18,
    resaleNote: 'Small batteries degrade fastest — claim warranty immediately if drain spikes.',
  },
  microwave: {
    category: 'microwave',
    label: 'Microwave / Oven',
    defaultWarrantyMonths: 12,
    expectedLifespanMonths: 96,
    annualMaintenanceHintPaise: 50000,
    peakResaleMonths: 60,
    resaleNote: 'Magnetron warranty often exceeds the 1-year comprehensive warranty.',
  },
  other: {
    category: 'other',
    label: 'Other Household Asset',
    defaultWarrantyMonths: 12,
    expectedLifespanMonths: 60,
    annualMaintenanceHintPaise: 0,
    peakResaleMonths: 36,
    resaleNote: 'Keep the GST invoice and serial number photo together for faster claims.',
  },
};

export interface AssetHealthMetrics {
  ageDays: number;
  ageMonths: number;
  expectedLifespanMonths: number;
  lifespanUsedPercent: number;
  remainingMonths: number;
  costPerDayPaise: number;
  projectedDailyCostAtLifespanPaise: number;
  healthBand: 'prime' | 'mature' | 'aging' | 'past_expected';
}

export function calculateAssetHealth(params: {
  amountPaise: number;
  purchaseDate: string | null;
  expectedLifespanMonths: number;
  todayIso?: string;
}): AssetHealthMetrics {
  const today = params.todayIso ?? getTodayIstIso();
  const safeLifespan = Math.max(1, params.expectedLifespanMonths);
  const expectedDays = Math.round(safeLifespan * 30.4375);
  const ageDays = params.purchaseDate ? Math.max(1, diffDays(params.purchaseDate, today)) : 1;
  const ageMonths = Number((ageDays / 30.4375).toFixed(1));
  const lifespanUsedPercent = Math.min(100, Math.round((ageMonths / safeLifespan) * 100));
  const remainingMonths = Math.max(0, Number((safeLifespan - ageMonths).toFixed(1)));
  const costPerDayPaise = Math.round(Math.max(0, params.amountPaise) / ageDays);
  const projectedDailyCostAtLifespanPaise = Math.round(Math.max(0, params.amountPaise) / expectedDays);

  let healthBand: AssetHealthMetrics['healthBand'] = 'prime';
  if (ageMonths >= safeLifespan) {
    healthBand = 'past_expected';
  } else if (lifespanUsedPercent >= 75) {
    healthBand = 'aging';
  } else if (lifespanUsedPercent >= 45) {
    healthBand = 'mature';
  }

  return {
    ageDays,
    ageMonths,
    expectedLifespanMonths: safeLifespan,
    lifespanUsedPercent,
    remainingMonths,
    costPerDayPaise,
    projectedDailyCostAtLifespanPaise,
    healthBand,
  };
}

export interface RepairVsReplaceInput {
  replacementPricePaise: number;
  repairQuotePaise: number;
  ageMonths: number;
  expectedLifespanMonths: number;
  underWarranty?: boolean;
  repeatFailure?: boolean;
}

export interface RepairVsReplaceResult {
  score: number; // 0 = definitely replace, 100 = definitely repair
  verdict: 'repair' | 'borderline' | 'replace';
  repairRatioPercent: number;
  lifespanRemainingPercent: number;
  headline: string;
  reasons: string[];
}

/**
 * Objective Indian household Repair vs. Replace decision engine (modified 50% rule + age/repeat weighting).
 */
export function evaluateRepairVsReplace(input: RepairVsReplaceInput): RepairVsReplaceResult {
  const replacement = Math.max(1, input.replacementPricePaise);
  const repair = Math.max(0, input.repairQuotePaise);
  const lifespan = Math.max(1, input.expectedLifespanMonths);
  const age = Math.max(0, input.ageMonths);

  const repairRatioPercent = Math.round((repair / replacement) * 100);
  const lifespanRemainingPercent = Math.max(0, Math.round(((lifespan - age) / lifespan) * 100));

  if (input.underWarranty) {
    return {
      score: 98,
      verdict: 'repair',
      repairRatioPercent,
      lifespanRemainingPercent,
      headline: 'Claim Warranty First — Do Not Pay Out of Pocket',
      reasons: [
        'Your asset appears to be under warranty. Raise a written brand complaint before approving any paid quote.',
        'If the brand refuses or delays beyond 10 days, escalate via NCH (1915) with your invoice.',
      ],
    };
  }

  const reasons: string[] = [];
  let score = 100;

  // Repair cost penalty relative to replacement price
  score -= repairRatioPercent * 1.15;
  if (repairRatioPercent >= 50) {
    reasons.push(`Repair quote is ${repairRatioPercent}% of a brand-new replacement (above the classic 50% threshold).`);
  } else if (repairRatioPercent >= 35) {
    reasons.push(`Repair quote is ${repairRatioPercent}% of replacement cost — meaningful spend for a single fix.`);
  } else {
    reasons.push(`Repair quote is only ${repairRatioPercent}% of replacement cost — economical if the unit is healthy.`);
  }

  // Age penalty
  const ageUsedPercent = Math.min(130, Math.round((age / lifespan) * 100));
  if (ageUsedPercent >= 85) {
    score -= 28;
    reasons.push(`Asset has already used ~${ageUsedPercent}% of its expected ${lifespan}-month household lifespan.`);
  } else if (ageUsedPercent >= 60) {
    score -= 14;
    reasons.push(`Asset is past mid-life (${ageUsedPercent}% of expected ${lifespan} months used).`);
  } else {
    score += 8;
    reasons.push(`Only ${ageUsedPercent}% of expected lifespan used — plenty of useful life left.`);
  }

  // Repeat failure penalty
  if (input.repeatFailure) {
    score -= 22;
    reasons.push('Repeat failure signals cascading wear (likely another repair bill within 6–12 months).');
  }

  const clampedScore = Math.max(0, Math.min(100, Math.round(score)));
  let verdict: RepairVsReplaceResult['verdict'];
  let headline: string;

  if (clampedScore >= 60) {
    verdict = 'repair';
    headline = 'Repair Makes Financial Sense';
  } else if (clampedScore >= 38) {
    verdict = 'borderline';
    headline = 'Borderline — Get a Second Quote & Check Exchange Value';
  } else {
    verdict = 'replace';
    headline = 'Replace — Repair Costs Too Much for Remaining Life';
  }

  return {
    score: clampedScore,
    verdict,
    repairRatioPercent,
    lifespanRemainingPercent,
    headline,
    reasons,
  };
}
