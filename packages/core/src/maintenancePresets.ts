import type { AssetCategory } from './lifespan.js';

export interface MaintenancePreset {
  id: string;
  title: string;
  kind: 'maintenance' | 'consumable' | 'insurance' | 'extended_warranty_cutoff';
  category: AssetCategory | 'all';
  repeatIntervalDays: number | null;
  defaultRemindDays: number[];
  estimatedCostHint: string;
  whyItMatters: string;
}

export const MAINTENANCE_PRESETS: MaintenancePreset[] = [
  {
    id: 'ro-sediment-filter',
    title: 'RO Sediment & Carbon Filter Change',
    kind: 'consumable',
    category: 'ro_purifier',
    repeatIntervalDays: 180,
    defaultRemindDays: [14, 3],
    estimatedCostHint: 'Rs. 800 – Rs. 1,800',
    whyItMatters: 'Clogged pre-filters burn out the costly RO membrane prematurely.',
  },
  {
    id: 'ro-membrane',
    title: 'RO Membrane & TDS Check',
    kind: 'maintenance',
    category: 'ro_purifier',
    repeatIntervalDays: 365,
    defaultRemindDays: [30, 7],
    estimatedCostHint: 'Rs. 1,800 – Rs. 3,200',
    whyItMatters: 'High TDS in Indian borewell/tanker water cuts membrane life if unchecked.',
  },
  {
    id: 'ac-pre-summer-service',
    title: 'AC Pre-Summer Coil & Filter Service',
    kind: 'maintenance',
    category: 'ac',
    repeatIntervalDays: 365,
    defaultRemindDays: [21, 7],
    estimatedCostHint: 'Rs. 500 – Rs. 900',
    whyItMatters: 'Clean coils cut summer electricity bills and catch gas leaks before peak heat.',
  },
  {
    id: 'inverter-water',
    title: 'Inverter Battery Distilled Water Top-Up',
    kind: 'maintenance',
    category: 'inverter_battery',
    repeatIntervalDays: 90,
    defaultRemindDays: [7, 1],
    estimatedCostHint: 'Rs. 80 – Rs. 150',
    whyItMatters: 'Dry plates permanently destroy backup capacity and void battery warranty.',
  },
  {
    id: 'laptop-thermal-clean',
    title: 'Laptop Fan Clean & Battery Health Check',
    kind: 'maintenance',
    category: 'laptop',
    repeatIntervalDays: 540,
    defaultRemindDays: [14, 3],
    estimatedCostHint: 'Rs. 600 – Rs. 1,500',
    whyItMatters: 'Indian dust clogs vents fast, throttling performance and cooking capacitors.',
  },
  {
    id: 'washing-machine-descale',
    title: 'Washing Machine Tub Clean & Descale',
    kind: 'maintenance',
    category: 'washing_machine',
    repeatIntervalDays: 180,
    defaultRemindDays: [7, 1],
    estimatedCostHint: 'Rs. 150 – Rs. 300',
    whyItMatters: 'Prevents hard-water scaling on heating rods and bearings.',
  },
  {
    id: 'vehicle-puc',
    title: 'Vehicle PUC Certificate Renewal',
    kind: 'insurance',
    category: 'vehicle',
    repeatIntervalDays: 180,
    defaultRemindDays: [14, 3, 1],
    estimatedCostHint: 'Rs. 60 – Rs. 100',
    whyItMatters: 'Avoids traffic challans (up to Rs. 10,000 in several states) and keeps claims clean.',
  },
  {
    id: 'vehicle-insurance',
    title: 'Vehicle Insurance Renewal',
    kind: 'insurance',
    category: 'vehicle',
    repeatIntervalDays: 365,
    defaultRemindDays: [30, 14, 3, 1],
    estimatedCostHint: 'Varies by IDV',
    whyItMatters: 'Preventing a lapse preserves your No-Claim Bonus (NCB) and avoids inspection delays.',
  },
  {
    id: 'tyre-rotation',
    title: 'Tyre Alignment, Balancing & Rotation',
    kind: 'maintenance',
    category: 'tyres',
    repeatIntervalDays: 180,
    defaultRemindDays: [7, 1],
    estimatedCostHint: 'Rs. 400 – Rs. 800',
    whyItMatters: 'Required to keep pro-rata tread warranties valid and avoid uneven wear.',
  },
  {
    id: 'extended-warranty-day300',
    title: 'Extended Warranty Cutoff (Day 300)',
    kind: 'extended_warranty_cutoff',
    category: 'all',
    repeatIntervalDays: null,
    defaultRemindDays: [30, 7, 1],
    estimatedCostHint: 'Typically 8–12% of MRP',
    whyItMatters: 'Most Indian brands & insurers block extended warranty purchase after the first 10–12 months.',
  },
];

export function getPresetsForCategory(category: AssetCategory): MaintenancePreset[] {
  return MAINTENANCE_PRESETS.filter((p) => p.category === category || p.category === 'all');
}
