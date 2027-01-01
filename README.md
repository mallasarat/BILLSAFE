# BillSafe — Every bill. Every warranty. One safe place.

**Free consumer invoice vault, warranty tracker, and claim-help app for India.**

Store your invoices offline-first, track verified warranties & brand-specific extended-cover cutoffs, check GSTIN checksums, browse **16 Indian Brand Warranty & Escalation Guides**, export **complete ZIP backups with invoice files**, and generate **Escalation Notice PDFs** — completely free with no subscriptions or paid tiers.

*(Note: Automatic inbound email forwarding `@in.billsafe.in` and scheduled email reminders are planned and not active in this build. Web photo OCR is not enabled on web; photo details are confirmed manually.)*

---

## Preview & Stack

> **Live Stack (100% Free Tier, Zero Card Required):**
> - **Auth, Database, Storage & Edge Functions:** Supabase Free (`bnroxjfcwuboazwmavui`, `ap-south-1` Mumbai)
>   - Email/Password Auth (`auth.uid()`)
>   - Postgres with owner-only Row Level Security on every table (`profiles`, `assets`, `attachments`, `lifecycles`, `claims`, `feedback`, `storage_quotas`)
>   - Private `billsafe-vault` Storage bucket with `auth.uid()` folder-scoped RLS and server-side quota triggers (10 MiB/file, 200 files/user, 50 MiB/user)
>   - Edge Functions: `delete-account` (deletes Storage files + `auth.users` row cascading all Postgres tables) and `health`
> - **Static Hosting:** Cloudflare Workers Static Assets (`wrangler.jsonc`)
>
> *(Gotcha: Supabase Free projects pause after 7 days of inactivity — unpause in dashboard or hit `/functions/v1/health`.)*

### Design Preview (Direction A — 60-30-10 Light Palette)

![BillSafe Direction A Design Mockup](docs/screenshots/direction-a-mockup.svg)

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
supabase/              Migrations (0002_supabase_only_auth_uid.sql) & Edge Functions
                       (delete-account, health)
apps/web/              Installable mobile-first PWA (React + TypeScript + Vite + Tailwind v4)
                       Supabase Auth (email/password), Postgres, Storage + local cache/outbox
apps/android/          Native Android app (Kotlin + Jetpack Compose + Material 3)
                       Zero-dependency HTTPS Supabase client (Keystore-encrypted session),
                       offline-first local vault, R8 release shrinking, device app lock
.github/workflows/     CI: shared-data drift check, typecheck, unit, build & E2E tests
```

---

## Prerequisites

- **Node.js** `>= 20` (with `npm`)
- **Android Studio** / JDK 21+ (for `apps/android/`)

---

## Quick Start (Local Demo Vault — Zero Env Vars Needed)

```bash
npm ci
npm run sync:data   # regenerates TS + Android asset copies from packages/core/data/
npm test            # runs @billsafe/core and @billsafe/web Vitest suites
npm run dev         # starts http://localhost:5173
```

Click **Explore Local Demo Vault (5 Sample Assets)** on `/auth` to explore all screens immediately with 5 sample Indian household assets stored in `localStorage`.

---

## Security Guarantees

- **No secret keys in any client app:** Only `SUPABASE_URL` and the public `SUPABASE_PUBLISHABLE_KEY` are used in Web and Android. `SUPABASE_SERVICE_ROLE_KEY` exists solely inside the server-side `delete-account` Edge Function.
- **Row Level Security everywhere:** Every table in `public` and the `billsafe-vault` Storage bucket enforce `(select auth.uid())` owner-only access.
- **Server-enforced Storage quotas:** Postgres triggers on `storage.objects` enforce 10 MiB per file, 200 files per account, and 50 MiB per account, and keep `public.storage_quotas` read-only for clients.
- **Full account deletion:** Calling `delete-account` verifies the user's JWT, deletes all objects under `{user.id}/` in `billsafe-vault`, and deletes the `auth.users` row (cascading all Postgres rows).

---

## Verification Commands

```bash
npm run check:shared-data   # verify Web & Android share identical JSON rules/guides
npm run typecheck           # core + web TypeScript check
npm test                    # core + web Vitest unit tests
npm run build               # core + web (with prerender)
npm run test:e2e            # built SPA route/asset check + lifecycle + HMAC tests
npm run test:e2e:browser    # Playwright browser E2E suite
```

Android:
```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$env:ANDROID_HOME = 'C:\Users\<you>\AppData\Local\Android\Sdk'
cd apps\android
.\gradlew.bat testDebugUnitTest assembleDebug
```

---

## License

*TBD — pending repository owner selection.* No open-source license has been granted yet; all rights are reserved until a `LICENSE` file is added.
