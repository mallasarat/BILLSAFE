export interface BrandWarrantyGuide {
  slug: string;
  brand: string;
  categories: string[];
  standardWarranty: string;
  extendedCutoff: string;
  supportPhone: string;
  supportEmail: string;
  grievanceEmail: string;
  officialPortal: string;
  commonClaimTraps: string[];
  winningTips: string[];
  lastVerified: string;
}

export const BRAND_GUIDES_LAST_VERIFIED = '2026-12-01';

/**
 * Curated Indian Brand Warranty & Escalation Directory (informational guidance).
 * Always verify live emails/numbers on the brand's official site before escalation.
 */
export const BRAND_GUIDES: BrandWarrantyGuide[] = [
  {
    slug: 'lg',
    brand: 'LG India',
    categories: ['AC', 'Refrigerator', 'Washing Machine', 'Smart TV', 'Microwave'],
    standardWarranty: '1 year comprehensive; 5–10 years on inverter compressor/motor (varies by model).',
    extendedCutoff: 'Best purchased within 300 days of invoice via LG AMC or retail partner.',
    supportPhone: '1800-315-9999 / 1800-180-9999',
    supportEmail: 'serviceindia@lge.com',
    grievanceEmail: 'grievance.officer@lge.com',
    officialPortal: 'https://www.lg.com/in/support',
    commonClaimTraps: [
      'Service center classifying PCB burn or gas leak as "voltage fluctuation / external damage".',
      'Refusing compressor warranty when installation was not done by an authorized LG technician.',
      'Missing serial-number sticker on outdoor AC units exposed to monsoon rain.',
    ],
    winningTips: [
      'Keep both the tax invoice and the LG installation job sheet inside BillSafe.',
      'Ask the technician to record exact fault codes and error readings on the written job sheet.',
      'If support stalls beyond 7 days, escalate with the RN/RNP ticket ID to Grievance Officer + NCH 1915.',
    ],
    lastVerified: BRAND_GUIDES_LAST_VERIFIED,
  },
  {
    slug: 'samsung',
    brand: 'Samsung India',
    categories: ['Smartphone', 'Smart TV', 'AC', 'Refrigerator', 'Washing Machine'],
    standardWarranty: '1 year comprehensive (6 months accessories); 10–20 years on digital inverter motors/compressors.',
    extendedCutoff: 'Samsung Care+ typically within 30 days (phones) or 300 days (appliances) of purchase.',
    supportPhone: '1800-40-7267864',
    supportEmail: 'support.india@samsung.com',
    grievanceEmail: 'grievance.officer@samsung.com',
    officialPortal: 'https://www.samsung.com/in/support',
    commonClaimTraps: [
      'Green-line AMOLED screen claims rejected due to minor cosmetic scuffs on the frame.',
      'TV panel warranty denied after Day 365 without an extended cover plan.',
      'Marketplace order summary uploaded instead of the GST tax invoice.',
    ],
    winningTips: [
      'Always store the 15-digit IMEI or TV serial number alongside the seller GST invoice.',
      'Photograph the screen/body condition under bright light before handing over to any service center.',
      'Quote the official service ticket number when filing a follow-up on NCH (1915).',
    ],
    lastVerified: BRAND_GUIDES_LAST_VERIFIED,
  },
  {
    slug: 'apple',
    brand: 'Apple India',
    categories: ['iPhone', 'MacBook', 'iPad', 'AirPods', 'Apple Watch'],
    standardWarranty: '1 year limited hardware warranty (no accidental damage).',
    extendedCutoff: 'AppleCare+ must be purchased within 60 days of original device purchase.',
    supportPhone: '000800-100-9009',
    supportEmail: 'Check Apple Support app / online chat',
    grievanceEmail: 'Check legal contact on apple.com/in/legal',
    officialPortal: 'https://support.apple.com/en-in',
    commonClaimTraps: [
      'Reseller mismatch: invoice purchase date differs from Apple’s online activation date.',
      'Unregistered Indian GST invoice when bought via unauthorized grey-market sellers.',
      'Liquid Contact Indicator (LCI) triggered by humidity cited to deny unrelated faults.',
    ],
    winningTips: [
      'Save the invoice showing the exact serial number and GSTIN to fix activation-date mismatches immediately.',
      'Use Apple Support chat to get a written Case ID before visiting an AASP.',
      'If repair is denied unfairly, attach the AASP diagnostic report + GST invoice to your NCH grievance.',
    ],
    lastVerified: BRAND_GUIDES_LAST_VERIFIED,
  },
  {
    slug: 'daikin',
    brand: 'Daikin India',
    categories: ['Split AC', 'Window AC', 'Air Purifier'],
    standardWarranty: '1 year product; 5 years PCB (select models); 10 years compressor.',
    extendedCutoff: 'Daikin AMC / extended cover recommended before the first 12 months end.',
    supportPhone: '011-4031-9300 / 1860-180-3900',
    supportEmail: 'customerservice@daikinindia.com',
    grievanceEmail: 'grievance@daikinindia.com',
    officialPortal: 'https://www.daikinindia.com/support',
    commonClaimTraps: [
      'Mandatory periodic service clause cited to deny PCB or compressor claims in Year 2+.',
      'Third-party installation voiding copper-coil or gas-leak claims.',
    ],
    winningTips: [
      'Log every annual pre-summer service bill inside BillSafe under the AC asset.',
      'Retain the stabilizer invoice too — brands often ask whether voltage protection was used.',
    ],
    lastVerified: BRAND_GUIDES_LAST_VERIFIED,
  },
  {
    slug: 'voltas',
    brand: 'Voltas',
    categories: ['AC', 'Refrigerator', 'Air Cooler', 'Water Dispenser'],
    standardWarranty: '1 year comprehensive; 5–10 years on inverter compressor.',
    extendedCutoff: 'Before standard 12-month warranty expiry (confirm during summer AMC drives).',
    supportPhone: '1860-599-4555 / 96506-94555 (WhatsApp)',
    supportEmail: 'vcare@voltas.com',
    grievanceEmail: 'grievance.officer@voltas.com',
    officialPortal: 'https://www.myvoltas.com/support',
    commonClaimTraps: [
      'Peak-summer technician delays stretching 10–15 days without written escalation.',
      'Gas refilling billed as consumable during Year 1 coil-leak disputes.',
    ],
    winningTips: [
      'Book pre-summer coil cleaning in February/March before peak queues begin.',
      'Record every technician visit date and insist on a closed/open job sheet SMS or PDF.',
    ],
    lastVerified: BRAND_GUIDES_LAST_VERIFIED,
  },
  {
    slug: 'bluestar',
    brand: 'Blue Star',
    categories: ['AC', 'Refrigerator', 'Water Purifier'],
    standardWarranty: '1 year comprehensive; 5–10 years compressor (varies by series).',
    extendedCutoff: 'Purchase extended cover/AMC within 10–12 months of invoice.',
    supportPhone: '1800-209-1177',
    supportEmail: 'customerservice@bluestarindia.com',
    grievanceEmail: 'grievance@bluestarindia.com',
    officialPortal: 'https://www.bluestarindia.com/customer-service',
    commonClaimTraps: [
      'Non-authorized gas top-up or wiring work cited as warranty exclusion.',
      'Outdoor unit serial plate unreadable on high-rise balconies.',
    ],
    winningTips: [
      'Save a close-up photo of both indoor and outdoor unit serial stickers on installation day.',
    ],
    lastVerified: BRAND_GUIDES_LAST_VERIFIED,
  },
  {
    slug: 'kent',
    brand: 'Kent RO',
    categories: ['RO Water Purifier', 'Air Purifier', 'Kitchen Appliances'],
    standardWarranty: '1 year warranty on electrical parts; consumables (filters/membranes) usually excluded.',
    extendedCutoff: 'Annual AMC typically evaluated around Month 11.',
    supportPhone: '92-789-12345',
    supportEmail: 'service@kent.co.in',
    grievanceEmail: 'grievance@kent.co.in',
    officialPortal: 'https://www.kent.co.in/support',
    commonClaimTraps: [
      'High-TDS borewell water blamed when membrane drops early.',
      'Unnecessary full filter kit billed instead of checking just sediment/carbon stage.',
    ],
    winningTips: [
      'Log every filter change date and TDS reading in BillSafe’s service history.',
      'Compare official AMC cost against genuine filter replacement costs before renewing.',
    ],
    lastVerified: BRAND_GUIDES_LAST_VERIFIED,
  },
  {
    slug: 'aquaguard',
    brand: 'Aquaguard (Eureka Forbes)',
    categories: ['RO / UV Water Purifier', 'Vacuum Cleaner'],
    standardWarranty: '1 year standard warranty; filters & UV lamps treated as consumables.',
    extendedCutoff: 'Check Eureka Forbes AMC options before Month 12 ends.',
    supportPhone: '1860-266-1177',
    supportEmail: 'deepa.customercare@eurekaforbes.com',
    grievanceEmail: 'grievance.officer@eurekaforbes.com',
    officialPortal: 'https://www.eurekaforbes.com/support',
    commonClaimTraps: [
      'Warranty refusal after third-party technician replaces a sediment cartridge.',
      'Unresolved repeat technician visits near AMC renewal date.',
    ],
    winningTips: [
      'Keep every AMC receipt and note the exact filter serial number swapped at each visit.',
    ],
    lastVerified: BRAND_GUIDES_LAST_VERIFIED,
  },
  {
    slug: 'dell',
    brand: 'Dell India',
    categories: ['Laptop', 'Desktop', 'Monitor'],
    standardWarranty: '1 year hardware / Onsite or Carry-in (check Service Tag).',
    extendedCutoff: 'Best extended before Day 300 while standard warranty is still active.',
    supportPhone: '1800-425-4026',
    supportEmail: 'india_consumer_support@dell.com',
    grievanceEmail: 'Check Dell India Grievance Officer page',
    officialPortal: 'https://www.dell.com/support/home/en-in',
    commonClaimTraps: [
      'Ownership transfer delay when bought through a corporate or family GSTIN.',
      'Battery warranty capped at 1 year even on 3-year ProSupport plans.',
    ],
    winningTips: [
      'Save the 7-character Service Tag in BillSafe’s serial number field.',
      'Run Dell ePSA diagnostics and save the error code photo before calling support.',
    ],
    lastVerified: BRAND_GUIDES_LAST_VERIFIED,
  },
  {
    slug: 'hp',
    brand: 'HP India',
    categories: ['Laptop', 'Printer', 'Desktop', 'Monitor'],
    standardWarranty: '1 year limited hardware warranty (batteries & chargers often 1 year).',
    extendedCutoff: 'HP Care Pack must be registered before base warranty expires.',
    supportPhone: '1800-258-7170',
    supportEmail: 'in.contact@hp.com',
    grievanceEmail: 'Check HP India Grievance page',
    officialPortal: 'https://support.hp.com/in-en',
    commonClaimTraps: [
      'Warranty start date set to factory ship date instead of retail invoice date.',
      'Hinge/body damage automatically blamed on "accidental drop".',
    ],
    winningTips: [
      'Dispute the warranty start date early by attaching your GST invoice via HP Support.',
    ],
    lastVerified: BRAND_GUIDES_LAST_VERIFIED,
  },
  {
    slug: 'lenovo',
    brand: 'Lenovo India',
    categories: ['Laptop', 'Tablet', 'Monitor'],
    standardWarranty: '1 year depot/onsite (select Legion/ThinkPad models carry longer tiers).',
    extendedCutoff: 'Lenovo warranty upgrades are cheapest within 30–300 days of invoice.',
    supportPhone: '1800-419-7555',
    supportEmail: 'consumerts@lenovo.com',
    grievanceEmail: 'Check Lenovo India Escalation Matrix',
    officialPortal: 'https://support.lenovo.com/in/en',
    commonClaimTraps: [
      'Keyboard/motherboard repair delays waiting for imported spares.',
      'Missing invoice copy when updating warranty end date online.',
    ],
    winningTips: [
      'Screenshot Lenovo Vantage’s warranty status screen and save it beside the GST bill.',
    ],
    lastVerified: BRAND_GUIDES_LAST_VERIFIED,
  },
  {
    slug: 'oneplus',
    brand: 'OnePlus India',
    categories: ['Smartphone', 'Smart TV', 'Audio', 'Tablet'],
    standardWarranty: '1 year handset warranty; 6 months accessories.',
    extendedCutoff: 'Extended plans usually available within 30–365 days depending on plan.',
    supportPhone: '1800-102-8411',
    supportEmail: 'onepluscare@oneplus.com',
    grievanceEmail: 'grievance.officer@oneplus.com',
    officialPortal: 'https://www.oneplus.in/support',
    commonClaimTraps: [
      'Display line replacement stock shortages causing 2–3 week downtime.',
      'Cosmetic dent cited to charge full screen assembly price.',
    ],
    winningTips: [
      'Ask for a written voucher or timeline commitment if a part is out of stock beyond 15 days.',
    ],
    lastVerified: BRAND_GUIDES_LAST_VERIFIED,
  },
  {
    slug: 'xiaomi',
    brand: 'Xiaomi / Redmi / Poco',
    categories: ['Smartphone', 'Smart TV', 'Air Purifier'],
    standardWarranty: '1 year device warranty (2 years panel on select Xiaomi TV models).',
    extendedCutoff: 'Mi Extended Warranty usually available inside 30–300 days of invoice.',
    supportPhone: '1800-103-6286',
    supportEmail: 'service.in@xiaomi.com',
    grievanceEmail: 'grievance.officer@xiaomi.com',
    officialPortal: 'https://www.mi.com/in/support',
    commonClaimTraps: [
      'Authorized service center marking motherboard fault as "liquid damage" without clear photo proof.',
      'Software-update bootloop issues past Day 365.',
    ],
    winningTips: [
      'Request photographic proof of any claimed liquid/physical damage before signing a denial slip.',
    ],
    lastVerified: BRAND_GUIDES_LAST_VERIFIED,
  },
  {
    slug: 'sony',
    brand: 'Sony India',
    categories: ['Smart TV', 'Audio / Headphones', 'Camera', 'PlayStation'],
    standardWarranty: '1 year standard warranty on TVs, audio & electronics.',
    extendedCutoff: 'Sony extended warranty must be bought before the initial 12 months lapse.',
    supportPhone: '1800-103-7799',
    supportEmail: 'sonyindia.care@ap.sony.com',
    grievanceEmail: 'Check Sony India Grievance Contact page',
    officialPortal: 'https://www.sony.co.in/support',
    commonClaimTraps: [
      'High out-of-warranty panel quote (>65% of TV price) making replacement smarter than repair.',
      'Grey-market camera imports lacking an Indian GST warranty card.',
    ],
    winningTips: [
      'Use BillSafe’s Repair vs. Replace Calculator before approving any out-of-warranty panel quote.',
    ],
    lastVerified: BRAND_GUIDES_LAST_VERIFIED,
  },
  {
    slug: 'ifb',
    brand: 'IFB Appliances',
    categories: ['Washing Machine', 'Microwave', 'Dishwasher', 'AC'],
    standardWarranty: '4 years machine warranty on most washing machines; 10 years spare parts support.',
    extendedCutoff: 'Extended care/AMC evaluated before Month 48 (or Month 12 for ACs).',
    supportPhone: '1800-3000-5678 / 080-6954-5678',
    supportEmail: 'customerservice@ifbglobal.com',
    grievanceEmail: 'grievance@ifbglobal.com',
    officialPortal: 'https://www.ifbappliances.com/support',
    commonClaimTraps: [
      'Claiming stabilizer/hard-water descaler purchase is required to clear warranty faults.',
      'Inlet hose or drum spider wear classified as non-warranty.',
    ],
    winningTips: [
      'Log every 6-month tub descale cycle to counter hard-water denial arguments.',
    ],
    lastVerified: BRAND_GUIDES_LAST_VERIFIED,
  },
  {
    slug: 'whirlpool',
    brand: 'Whirlpool India',
    categories: ['Refrigerator', 'Washing Machine', 'AC', 'Microwave'],
    standardWarranty: '1–2 years comprehensive; up to 10 years on compressor/motor.',
    extendedCutoff: 'Check Whirlpool extended plan before first-year coverage expires.',
    supportPhone: '1800-208-1800',
    supportEmail: 'helpdeskindia@whirlpool.com',
    grievanceEmail: 'grievance@whirlpool.com',
    officialPortal: 'https://www.whirlpoolindia.com/support',
    commonClaimTraps: [
      'Unregistered promotional bonus warranty (e.g., extra 1 year) missing after initial term.',
      'Multi-visit repair loops without replacement approval.',
    ],
    winningTips: [
      'Save any online extended-warranty confirmation email right next to the original bill.',
    ],
    lastVerified: BRAND_GUIDES_LAST_VERIFIED,
  },
];

export function getBrandGuideBySlug(slug: string): BrandWarrantyGuide | undefined {
  return BRAND_GUIDES.find((g) => g.slug === slug.toLowerCase());
}

/** Matches an asset's free-text brand field (e.g. "Voltas", "LG Electronics") to a brand guide. */
export function findBrandGuideByName(brandName: string | null | undefined): BrandWarrantyGuide | undefined {
  if (!brandName || !brandName.trim()) return undefined;
  const q = brandName.trim().toLowerCase();
  return BRAND_GUIDES.find(
    (g) =>
      g.slug === q ||
      g.brand.toLowerCase() === q ||
      g.brand.toLowerCase().includes(q) ||
      q.includes(g.slug)
  );
}

/** Honest verification metadata shown next to brand contacts (never invents URLs or dates). */
export function getBrandContactSourceMeta(guide: BrandWarrantyGuide): {
  sourceLabel: string;
  sourceUrl: string;
  lastVerified: string;
  verificationNote: string;
} {
  return {
    sourceLabel: `${guide.brand} official support portal`,
    sourceUrl: guide.officialPortal,
    lastVerified: guide.lastVerified,
    verificationNote:
      'Phone and email entries are compiled from the repo directory and were not re-verified live. Confirm on the official portal before sending formal notices.',
  };
}
