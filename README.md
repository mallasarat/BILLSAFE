# BillSafe — Protect What You Buy. Win Every Claim.

**Household Ownership & Warranty OS for India** (Clean-Slate PRD v1.0).

Auto-forward bills to `@in.billsafe.in`, track warranties & Day-300 extended-cover cutoffs, measure true **Cost-Per-Day (₹/day)** and **Repair vs. Replace** scores, check GSTINs, browse **16 Indian Brand Warranty & Escalation Guides**, and generate **Escalation Notice PDFs**.

---

## Architecture

```text
packages/core/         @billsafe/core — Pure TypeScript engines + Vitest
                       (GSTIN checksum, fee calculator, Lifespan/Repair-vs-Replace,
                        Indian invoice parser, Maintenance presets, 16 Brand Guides,
                        pdf-lib Complaint Notice generator)
apps/web/              Installable mobile-first PWA (React + TypeScript + Vite + Tailwind v4)
                       connected to Firebase (Auth + Cloud Firestore + Storage)
                       + static prerendered SEO routes & sitemap.xml
apps/android/          Native Android app (Kotlin + Jetpack Compose + Material 3)
                       connected to Firebase (Auth + Cloud Firestore + Storage)
apps/email-worker/     Cloudflare Email Worker (@in.billsafe.in) using postal-mime
                       (PDF/image extraction, Gmail verification capture, SHA-256 dedup)
.github/workflows/     CI build, typecheck, and test checks
```

## Intentionally Excluded (Clean-Slate Pivot)
- No toiletry/grocery burn-rate math
- No barcode scanning or Open Food/Beauty Facts API
- No Dexie offline write-sync queues
- No auto photo deskewing (manual 90° rotate only)
- No passive-storage monthly SaaS paywall

---

## Quick Start (Local Vault Mode — Zero Env Vars Needed)

```bash
npm install
npm test          # runs @billsafe/core Vitest suite
npm run dev       # starts http://localhost:5173
```

Click **Start Free → Launch Local Demo Vault** to explore all screens immediately with 5 realistic Indian household assets (LG AC, MacBook Air M3, Kent RO, Samsung TV, OnePlus 12R) stored in `localStorage`.

Public no-login tools work out of the box:
- `/` — Landing page
- `/tools/gstin-check` — GSTIN mod-36 checksum validator
- `/tools/lifespan-analyzer` — Repair vs. Replace & Cost-Per-Day calculator
- `/tools/complaint-letter` — Free Escalation Notice PDF builder
- `/guides/warranties` & `/guides/warranties/:brand` — 16 Indian brand escalation guides
- `/privacy` — Plain privacy notice

---

## Production Setup

1. **Android App (`apps/android/` — Firebase):**
   - Firebase project: `direct-icon-tds98` (Auth Email/Password + Cloud Firestore).
   - Rules are configured in `apps/android/firestore.rules` and `apps/android/storage.rules`.
   - Build & run tests:
     ```bash
     .\gradlew.bat testDebugUnitTest assembleDebug
     ```

2. **Cloudflare Email Worker (`@in.billsafe.in`):**
   - In Cloudflare Dashboard → Email Routing → route catch-all `*@in.billsafe.in` to `billsafe-email-worker`.
   - Optionally configure a webhook endpoint to persist parsed bills:
     ```bash
     npx wrangler secret put INGEST_WEBHOOK_URL
     npx wrangler secret put INGEST_WEBHOOK_SECRET
     npx wrangler deploy
     ```

3. **Cloudflare Pages (`apps/web`):**
   - Copy `.env.example` → set `VITE_APP_URL`, `VITE_INBOUND_EMAIL_DOMAIN`, and `VITE_SUPPORT_EMAIL`.
   - Build command: `npm run build:web`
   - Output directory: `apps/web/dist`
   - Static SEO routes + `sitemap.xml` + `robots.txt` are generated automatically by `apps/web/scripts/prerender.mjs`.

---

## Verification Commands

```bash
npm run typecheck
npm test
npm run build
```

*Disclaimer: Complaint templates, fee estimates, and brand escalation contacts are informational guidance only. Always verify current schedules and brand contacts on official sites.*
