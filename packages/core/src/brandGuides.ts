import { SHARED_BRAND_GUIDES_DATA } from './generated/sharedData.js';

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

export const BRAND_GUIDES_LAST_VERIFIED: string = SHARED_BRAND_GUIDES_DATA.lastVerified;

/**
 * Curated Indian Brand Warranty & Escalation Directory loaded from packages/core/data/brandGuides.json
 * (single source of truth shared by web and Android).
 */
export const BRAND_GUIDES: BrandWarrantyGuide[] = SHARED_BRAND_GUIDES_DATA.guides.map((g) => ({
  ...g,
  categories: [...g.categories],
  commonClaimTraps: [...g.commonClaimTraps],
  winningTips: [...g.winningTips],
}));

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
