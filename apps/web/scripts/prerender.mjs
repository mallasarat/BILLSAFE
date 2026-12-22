import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const distDir = path.resolve(__dirname, '../dist');
const templatePath = path.join(distDir, 'index.html');

if (!fs.existsSync(templatePath)) {
  console.error('dist/index.html not found. Run vite build first.');
  process.exit(1);
}

const template = fs.readFileSync(templatePath, 'utf-8');
const SITE_URL = process.env.VITE_APP_URL || 'https://billsafe.in';

const brandSlugs = [
  ['lg', 'LG India'],
  ['samsung', 'Samsung India'],
  ['apple', 'Apple India'],
  ['daikin', 'Daikin India'],
  ['voltas', 'Voltas'],
  ['bluestar', 'Blue Star'],
  ['kent', 'Kent RO'],
  ['aquaguard', 'Aquaguard (Eureka Forbes)'],
  ['dell', 'Dell India'],
  ['hp', 'HP India'],
  ['lenovo', 'Lenovo India'],
  ['oneplus', 'OnePlus India'],
  ['xiaomi', 'Xiaomi / Redmi / Poco'],
  ['sony', 'Sony India'],
  ['ifb', 'IFB Appliances'],
  ['whirlpool', 'Whirlpool India'],
];

const routes = [
  {
    route: '/',
    title: 'BillSafe — Protect What You Buy. Win Every Claim.',
    description:
      'Consumer protection & household ownership OS for India. Auto-forward bills, track warranties & true Cost-Per-Day, check GSTINs, and generate CPA 2019 complaint PDFs.',
  },
  {
    route: '/tools/gstin-check',
    title: 'Free GSTIN Checksum Validator (India) | BillSafe',
    description:
      'Verify any 15-character Indian GSTIN checksum, state code, PAN, and entity type instantly in your browser. Zero login, zero tracking.',
  },
  {
    route: '/tools/lifespan-analyzer',
    title: 'Repair vs. Replace & Cost-Per-Day Calculator | BillSafe',
    description:
      'Should you repair or replace your AC, laptop, TV, or RO purifier? Calculate true Cost-Per-Day (INR/day) and objective Repair vs. Replace score for Indian households.',
  },
  {
    route: '/tools/complaint-letter',
    title: 'Free Consumer Complaint Letter PDF & CPA 2019 Fee Calculator | BillSafe',
    description:
      'Generate a ready-to-send English Consumer Grievance Notice PDF and calculate District/State/National Commission e-Jagriti fees under CPA 2019.',
  },
  {
    route: '/guides/warranties',
    title: 'Indian Brand Warranty & Escalation Guides | BillSafe',
    description:
      'Verified warranty periods, Grievance Officer emails, common claim traps, and NCH/e-Jagriti escalation steps for 16 major Indian brands.',
  },
  {
    route: '/privacy',
    title: 'Privacy Notice (DPDP Act 2023) | BillSafe',
    description: 'Plain-language privacy notice aligned with India’s Digital Personal Data Protection Act, 2023.',
  },
  ...brandSlugs.map(([slug, brand]) => ({
    route: `/guides/warranties/${slug}`,
    title: `${brand} Warranty Claim & Escalation Guide (India) | BillSafe`,
    description: `How to claim ${brand} warranty in India: support contacts, Grievance Officer escalation, Day-300 extended cover cutoff, common claim traps, and NCH 1915 steps.`,
  })),
];

function escapeAttr(str) {
  return str.replace(/&/g, '&amp;').replace(/"/g, '&quot;');
}

for (const item of routes) {
  const canonical = `${SITE_URL.replace(/\/$/, '')}${item.route === '/' ? '' : item.route}`;
  let html = template
    .replace(/<title>.*?<\/title>/s, `<title>${escapeAttr(item.title)}</title>`)
    .replace(
      /<meta\s+name="description"\s+content="[^"]*"\s*\/?>/s,
      `<meta name="description" content="${escapeAttr(item.description)}" />`
    )
    .replace(
      /<meta\s+property="og:title"\s+content="[^"]*"\s*\/?>/s,
      `<meta property="og:title" content="${escapeAttr(item.title)}" />`
    )
    .replace(
      /<meta\s+property="og:description"\s+content="[^"]*"\s*\/?>/s,
      `<meta property="og:description" content="${escapeAttr(item.description)}" />`
    )
    .replace('</head>', `  <link rel="canonical" href="${escapeAttr(canonical)}" />\n  </head>`);

  const targetDir = item.route === '/' ? distDir : path.join(distDir, item.route.replace(/^\//, ''));
  fs.mkdirSync(targetDir, { recursive: true });
  fs.writeFileSync(path.join(targetDir, 'index.html'), html, 'utf-8');
}

const sitemap = `<?xml version="1.0" encoding="UTF-8"?>
<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">
${routes
  .map(
    (r) => `  <url>
    <loc>${escapeAttr(`${SITE_URL.replace(/\/$/, '')}${r.route === '/' ? '' : r.route}`)}</loc>
    <changefreq>monthly</changefreq>
    <priority>${r.route === '/' ? '1.0' : r.route.startsWith('/tools/') ? '0.9' : '0.8'}</priority>
  </url>`
  )
  .join('\n')}
</urlset>
`;
fs.writeFileSync(path.join(distDir, 'sitemap.xml'), sitemap, 'utf-8');

const robots = `User-agent: *
Allow: /
Disallow: /app
Disallow: /app/
Disallow: /auth
Disallow: /r/

Sitemap: ${SITE_URL.replace(/\/$/, '')}/sitemap.xml
`;
fs.writeFileSync(path.join(distDir, 'robots.txt'), robots, 'utf-8');

console.log(`Prerendered ${routes.length} static SEO routes + sitemap.xml + robots.txt`);
