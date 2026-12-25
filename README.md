# BillSafe — Protect What You Buy. Win Every Claim.

**Household Ownership & Warranty OS for India** (Clean-Slate PRD v1.0).

Auto-forward bills to `@in.billsafe.in`, track warranties & Day-300 extended-cover cutoffs, measure true **Cost-Per-Day (₹/day)** and **Repair vs. Replace** scores, check GSTINs, browse **16 Indian Brand Warranty & Escalation Guides**, and generate **Escalation Notice PDFs**.

---

## Preview & Demo

> **Live Demo Link:** *Not yet configured.* Deploy `apps/web/dist` (e.g., Cloudflare Pages or Firebase Hosting) and set `VITE_APP_URL` to add a live URL here. In the meantime, run the **Local Demo Vault** locally (`npm run dev` → `http://localhost:5173` → **Start Free → Launch Local Demo Vault**).

### Design Preview (Direction A — 60-30-10 Light Palette)

![BillSafe Direction A Design Mockup](docs/screenshots/direction-a-mockup.svg)

*Note: This is the approved sanitized **Direction A design mockup** (`#00FFFF`, `#00AEFF`, `#00DE94`, `#00FF52` with light neutrals). Real Android/Web device screenshots are intentionally omitted for now to avoid committing personal invoice data; add sanitized demo-vault captures to `docs/screenshots/` when ready.*

---

## Architecture

```text
packages/core/         @billsafe/core — Pure TypeScript engines + Vitest
                       (GSTIN checksum, CPA 2019 slabs/fees, Lifespan/Repair-vs-Replace,
                        Indian invoice parser, Maintenance presets, v2 vault schema,
                        IST reminders, lazy pdf-lib Complaint Notice generator)
packages/core/data/    Single source of truth JSON for both Web and Android:
                       - brandGuides.json (16 Indian brand warranty & escalation guides)
                       - cpa2019Rules.json (CPA 2019 slabs, filing fees & escalation steps)
scripts/               sync-shared-data.mjs (syncs JSON -> generated TS + Android assets)
apps/web/              Installable mobile-first PWA (React + TypeScript + Vite + Tailwind v4)
                       Firebase Auth only (sign-in/sign-up/reset), Cloudflare D1 + R2 API client,
                       lazy pdf-lib & routes, static prerendered SEO routes, sitemap.xml & robots.txt
                       + privacy-safe local opt-in crash reporter & ErrorBoundary
apps/api-worker/       Cloudflare Worker mounted at /api/* (same-origin via root wrangler.jsonc)
                       Verifies Firebase Auth RS256 ID tokens via Web Crypto JWKS
                       Cloudflare D1 (vault, tokens, feedback, dedupe), R2 (bill files),
                       internal email ingest handler & daily 09:00 IST cron trigger
apps/android/          Native Android app (Kotlin + Jetpack Compose + Material 3)
                       Firebase Auth only (Email/Password + Phone OTP), Cloudflare D1 + R2 sync client,
                       R8 release shrinking, device app lock, Hindi/Telugu strings & local crash reporter
apps/email-worker/     Cloudflare Email Worker (@in.billsafe.in) using postal-mime
                       (PDF/image extraction, Gmail verification capture, Service Binding -> api-worker)
.github/workflows/     CI: shared-data drift check, typecheck, unit, build & E2E tests
```

---

## Prerequisites

- **Node.js** `>= 20` (with `npm`)
- **Java 17+** / **Android Studio** (for `apps/android/`; Android Studio bundles JBR)

---

## Quick Start (Local Demo Vault — Zero Env Vars Needed)

```bash
npm ci
npm run sync:data   # regenerates TS + Android asset copies from packages/core/data/
npm test            # runs @billsafe/core and @billsafe/web Vitest suites
npm run dev         # starts http://localhost:5173
```

Click **Start Free → Launch Local Demo Vault** to explore all screens immediately with 5 sample Indian household assets stored in `localStorage`.

Public no-login tools work out of the box:
- `/` — Landing page
- `/tools/gstin-check` — GSTIN mod-36 checksum validator
- `/tools/lifespan-analyzer` — Repair vs. Replace & Cost-Per-Day calculator
- `/tools/complaint-letter` — Free Escalation Notice PDF builder
- `/guides/warranties` & `/guides/warranties/:brand` — 16 Indian brand escalation guides
- `/privacy` — Plain privacy notice

---

## Shared Brand Guides & CPA 2019 Rules

Edit only the JSON files in `packages/core/data/`:
- `packages/core/data/brandGuides.json`
- `packages/core/data/cpa2019Rules.json`

Then regenerate and verify drift:

```bash
npm run sync:data
npm run check:shared-data
```

CI runs `npm run check:shared-data` automatically so Web and Android never diverge.

---

## Production Setup (Firebase Auth Only + Cloudflare Free Tier)

See [`docs/cloudflare-free-tier.md`](docs/cloudflare-free-tier.md) for the complete D1, R2, Email Routing, Cron Trigger, and Wrangler deployment guide.

1. **Firebase Auth Only (`direct-icon-tds98`):**
   - Enable **Email/Password** (and optionally **Phone** for Android SMS OTP) in Firebase Console → **Authentication → Sign-in method**.
   - Add your Cloudflare domain and any `*.workers.dev` preview URL under **Authentication → Settings → Authorized domains**.
   - No Firestore database or Firebase Storage bucket is used.

2. **Cloudflare Free Tier (`wrangler.jsonc` + `apps/api-worker/` + `apps/email-worker/`):**
   - Create D1 (`billsafe-db`) and R2 (`billsafe-vault`), paste the `database_id` into `wrangler.jsonc`, and apply `apps/api-worker/migrations/0001_initial.sql`.
   - Set the shared `INGEST_WEBHOOK_SECRET` on both `billsafe` and `billsafe-email-worker`.
   - Deploy both Workers and route catch-all `*@in.billsafe.in` → `billsafe-email-worker` in Email Routing.

3. **Android App (`apps/android/`):**
   - Place `google-services.json` (gitignored) in `apps/android/app/` for Firebase Auth.
   - Override the API URL with `-PcloudflareApiBaseUrl=https://<your-domain>` if not using `https://billsafe.in`.
   - Build and test:
     ```bash
     cd apps/android
     .\gradlew.bat testDebugUnitTest assembleDebug
     .\gradlew.bat assembleRelease   # R8 minify + resource shrinking enabled (unsigned until keystore is configured)
     ```
   - Local crash summaries are written to app-private `last_crash.log` (PII-redacted, excluded from Android backups). Remote crash SDKs (e.g., Firebase Crashlytics) are not enabled yet pending owner approval.

---

## Verification Commands

```bash
npm run check:shared-data   # verify Web & Android share identical JSON rules/guides
npm run typecheck           # core + api-worker + email-worker + web TypeScript check
npm test                    # core + api-worker + web Vitest unit tests
npm run build               # core + web (with prerender) + api-worker + email-worker
npm run test:e2e            # built SPA route/asset check + lifecycle + HMAC tests
```

---

## License

*TBD — pending repository owner selection.* No open-source license has been granted yet; all rights are reserved until a `LICENSE` file is added.

---

*Disclaimer: Complaint templates, fee estimates, and brand escalation contacts are informational guidance only. Always verify current schedules and brand contacts on official sites.*
