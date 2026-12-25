# BillSafe — Protect What You Buy. Win Every Claim.

**Household Ownership & Warranty OS for India** (Clean-Slate PRD v1.0).

Auto-forward bills to `@in.billsafe.in`, track warranties & Day-300 extended-cover cutoffs, measure true **Cost-Per-Day (₹/day)** and **Repair vs. Replace** scores, check GSTINs, browse **16 Indian Brand Warranty & Escalation Guides**, and generate **Escalation Notice PDFs**.

---

## Preview & Demo

> **Live Stack (100% Free Tier, Zero Card Required):**
> - **Static Hosting:** Cloudflare Workers Static Assets (`wrangler.jsonc` → `billsafe.mallasarat200.workers.dev`)
> - **Auth & Database:** Firebase Spark (`direct-icon-tds98` — Email/Password, Google Sign-In, Firestore)
> - **File Storage & Edge Functions:** Supabase Free (`bnroxjfcwuboazwmavui`, `ap-south-1` — private `billsafe-vault` bucket + RLS via `auth.jwt()->>'sub'`, Edge Functions `set-auth-role`, `storage-cleanup`, `health`)
>
> *(Gotcha: Supabase Free projects pause after 7 days of inactivity — unpause in dashboard or hit `/functions/v1/health`.)*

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
                       Lazy-loaded Firebase Auth/Firestore/Storage, pdf-lib & routes
                       + static prerendered SEO routes, sitemap.xml & robots.txt
                       + privacy-safe local opt-in crash reporter & ErrorBoundary
apps/android/          Native Android app (Kotlin + Jetpack Compose + Material 3)
                       Firebase Auth (Email/Password + Google Sign-In + Phone OTP),
                       Firestore + Storage, R8 release shrinking,
                       device app lock, Hindi/Telugu strings & local crash reporter
tests/                 Firestore Security Rules emulator tests
.github/workflows/     CI: shared-data drift check, typecheck, unit, E2E & rules tests
```

---

## Prerequisites

- **Node.js** `>= 20` (with `npm`)
- **Java 25+** (required by `firebase-tools@16` for Firestore Emulator rule tests & Android Gradle; Android Studio bundles JBR 25)
- **Android Studio** (for `apps/android/`)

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

## Production Setup

1. **Android App (`apps/android/` — Firebase):**
   - Firebase project: `direct-icon-tds98` (Auth Email/Password, Cloud Firestore named database, Storage).
   - Security rules live in `apps/android/firestore.rules` and `apps/android/storage.rules`.
   - Set `JAVA_HOME` to Android Studio's JBR (or JDK 21), then build and test:
     ```bash
     cd apps/android
     .\gradlew.bat testDebugUnitTest assembleDebug
     .\gradlew.bat assembleRelease   # R8 minify + resource shrinking enabled (unsigned until keystore is configured)
     ```
   - Local crash summaries are written to app-private `last_crash.log` (PII-redacted, excluded from Android backups). Remote crash SDKs (e.g., Firebase Crashlytics) are not enabled yet pending owner approval.

2. **Supabase Setup (Free — `bnroxjfcwuboazwmavui`, `ap-south-1`):**
   - Migration (`supabase/migrations/0001_billsafe_storage_and_rls.sql`) and Edge Functions (`health`, `set-auth-role`, `storage-cleanup`) are deployed.
   - In **Supabase Dashboard → Authentication → Third-Party Auth**, add **Firebase** with project ID `direct-icon-tds98`.
   - Set Edge Function secrets (never in frontend code):
     - `FIREBASE_PROJECT_ID=direct-icon-tds98`
     - `FIREBASE_SERVICE_ACCOUNT_JSON=<service account JSON with Firebase Auth Admin permission>`
     - `ALLOWED_ORIGINS=https://billsafe.mallasarat200.workers.dev,http://localhost:5173`

3. **Cloudflare Static Hosting (`wrangler.jsonc`):**
   - Build and deploy:
     ```bash
     npm run build
     npx wrangler deploy
     ```

---

## Verification Commands

```bash
npm run check:shared-data   # verify Web & Android share identical JSON rules/guides
npm run typecheck           # core + web TypeScript check
npm test                    # core + web Vitest unit tests
npm run build               # core + web (with prerender)
npm run test:e2e            # built SPA route/asset check + lifecycle + HMAC tests
npm run test:rules          # Firestore Security Rules suite via local Emulator (requires Java 25)
```

---

## License

*TBD — pending repository owner selection.* No open-source license has been granted yet; all rights are reserved until a `LICENSE` file is added.

---

*Disclaimer: Complaint templates, fee estimates, and brand escalation contacts are informational guidance only. Always verify current schedules and brand contacts on official sites.*
