# BillSafe Implementation Report

**Branch:** `feat/free-consumer-reliability-v2` (branched from `main` at `bb5ab3e`)  
**Product positioning:** Completely free consumer invoice vault, warranty tracker, and claim-help utility for Indian households.  
**Design identity:** Retained Charcoal `#171614` / Warm Paper `#F3F1EB` / Vermilion `#F4512A` Japanese-Swiss editorial design, plus opt-in warm charcoal dark mode (`data-theme="dark"`).

## Phase 0 — Monetisation & Exaggerated Claims Removed
- **Status:** Implemented and verified
- Removed `"Win Every Claim"` from `README.md`, `package.json`, and updated `apps/web/index.html` metadata to *"Every bill. Every warranty. One safe place."*
- No subscription screens, upgrade buttons, pricing pages, or paid tiers are exposed in web or Android UI.
- Preserved `plan_tier` and `tier` fields strictly for backward database compatibility alongside `supabase/migrations/0005_protect_plan_tier.sql`.

## Phase 2 — Critical Reliability Fixes
- **Offline attachment storage (`localBlobStore.ts` + `store.tsx`):** Implemented and verified (unit/code). `addAsset()` now checks the Boolean return value of `putLocalBlob()` and throws an explicit storage error if local IndexedDB persistence fails rather than silently succeeding.
- **Persistent attachment upload queue (`attachmentQueue.ts`):** Implemented and verified (unit tests). Owner-scoped queue with exponential backoff (`2s` capped at `5m`), deduplication by `attachmentId`, automatic resume on startup/reconnect, missing-file error preservation, and cleanup on asset/account deletion.
- **Unified document retrieval (`documentRetrieval.ts` + `AssetDetailPage.tsx`):** Implemented and verified (unit + build). Priority: inline `data_url` → owner-scoped IndexedDB → private Supabase Storage (cached back to IndexedDB). Supports image zoom/rotate, inline PDF iframe preview, download, and Web Share API with download fallback.
- **Accurate sync state (`store.tsx`, `Layout.tsx`, `HomePage.tsx`, `SettingsPage.tsx`):** Implemented and verified. `syncState` reports `'synced'` only when **both** `pendingOutboxCount === 0` and `pendingAttachmentCount === 0`.
- **Account-specific drafts (`AddAssetPage.tsx`):** Implemented and verified. Draft storage key changed from global `'billsafe_add_draft_v1'` to `'billsafe_add_draft_v2_<demo|user_id>'`.
- **Backup & restoration preview (`SettingsPage.tsx` + `zipExport.ts`):** Implemented and verified (unit + build). Added a **Preview backup restore** modal showing exact new items, skipped duplicates, bundled documents, missing files, reminders, and claims before merging. Never overwrites existing records.

## Phase 4 — Product & UX Improvements
- **Landing page (`LandingPage.tsx`):** Implemented and verified visually. Clear hero *"Every bill. Every warranty. One safe place."*, supporting copy *"Your purchases deserve a longer memory"*, primary CTAs `Save My First Bill` and `Get Claim Help`, and `Explore a demo →`.
- **Dashboard (`HomePage.tsx`):** Implemented and verified visually (light & dark, mobile & desktop). Clickable metric tiles route to filtered Vault/Claims views; honest backup bar includes metadata + attachment pending counts and `Retry`.
- **Bill Vault (`VaultPage.tsx`):** Implemented and verified visually. Added Grid/List toggle, Category filter, Brand filter, `No file` filter, `?filter=` URL query sync, and extended search across `notes` and category labels.
- **Product Details (`AssetDetailPage.tsx`):** Implemented and verified (build). Expanded to 5 tabs: `Overview`, `Warranty`, `Documents` (with zoom/rotate/download/share + PDF viewer), `Maintenance`, and `Claims`.
- **Settings (`SettingsPage.tsx`):** Implemented and verified visually. Removed inactive `Forwarding Address` card from primary settings; added **Appearance** (Light / Dark mode persisted via `billsafe_theme`), restore preview modal, and account-scoped unsynced sign-out warning.

## Database Migrations (Ready, Not Applied Live)
- `supabase/migrations/0005_protect_plan_tier.sql` — Pending live application.
- `supabase/migrations/0006_component_warranties_and_claim_events.sql` — Pending live application (defines `warranty_coverages`, `claim_events`, `claim_attachments`, `service_records` with owner-only RLS).
