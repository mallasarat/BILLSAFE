# BillSafe — Protect What You Buy. Win Every Claim.

**Household Ownership & Warranty Android App for India.**

Scan or upload bills, track warranties & Day-300 extended-cover cutoffs in IST, measure true **Cost-Per-Day (₹/day)** and **Repair vs. Replace** scores, check GSTINs, browse **16 Indian Brand Warranty & Escalation Guides**, and generate **Escalation Notice PDFs**.

---

## Architecture

```text
apps/android/          Native Android app (Kotlin + Jetpack Compose + Material 3)
                       Firebase Auth/Firestore/Storage, R8 release shrinking,
                       device app lock, Hindi/Telugu strings & local crash reporter
apps/email-worker/     Cloudflare Email Worker (@in.billsafe.in) using postal-mime
                       (PDF/image extraction, Gmail verification capture, HMAC ingest)
packages/core/         @billsafe/core — Shared TypeScript engines, design tokens & Vitest
packages/core/data/    Single source of truth JSON synced into Android assets:
                       - brandGuides.json (16 Indian brand warranty & escalation guides)
                       - cpa2019Rules.json (CPA 2019 slabs, filing fees & escalation steps)
scripts/               sync-shared-data.mjs (syncs JSON -> generated TS + Android assets)
tests/                 Firestore Security Rules emulator tests
.github/workflows/     CI: shared-data drift check, typecheck, core tests, build & rules tests
```

---

## Prerequisites

- **Android Studio** (bundles JBR / Java 25 for Gradle and Firebase Emulator rule tests)
- **Node.js** `>= 20` (for shared data sync, `@billsafe/core`, `@billsafe/email-worker`, and Firestore rule tests)

---

## Build & Run Android App

Set `JAVA_HOME` to Android Studio's JBR (or JDK 21+), then run:

```powershell
cd apps/android
.\gradlew.bat testDebugUnitTest assembleDebug
.\gradlew.bat assembleRelease   # R8 minify + resource shrinking enabled
```

- Firebase project: `direct-icon-tds98` (Auth, named Cloud Firestore database, Storage).
- Security rules live in `apps/android/firestore.rules` and `apps/android/storage.rules`.
- Local crash summaries are written to app-private `last_crash.log` (PII-redacted, excluded from backups).

---

## Shared Brand Guides & CPA 2019 Rules

Edit only the JSON files in `packages/core/data/`:
- `packages/core/data/brandGuides.json`
- `packages/core/data/cpa2019Rules.json`

Then sync into Android assets and verify drift:

```bash
npm run sync:data
npm run check:shared-data
```

---

## Verification Commands

```bash
npm run check:shared-data   # verify Android assets match packages/core/data/
npm run typecheck           # core + email-worker TypeScript check
npm test                    # @billsafe/core Vitest unit tests
npm run build               # core + email-worker build
npm run test:rules          # Firestore Security Rules suite via local Emulator
```

---

## License

*TBD — pending repository owner selection.* No open-source license has been granted yet; all rights are reserved until a `LICENSE` file is added.

---

*Disclaimer: Complaint templates, fee estimates, and brand escalation contacts are informational guidance only. Always verify current schedules and brand contacts on official sites.*
