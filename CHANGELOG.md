# Changelog

## Unreleased — `feat/free-consumer-reliability-v2`
### Free Consumer Positioning
- Removed `"Win Every Claim"` wording from `README.md` and `package.json`.
- Updated `apps/web/index.html` and Settings messaging to emphasize completely free consumer usage with no subscriptions or paid tiers.
- Removed inactive forwarding address preview from primary Settings.

### Reliability & Offline Storage
- Added `apps/web/src/lib/attachmentQueue.ts`: persistent owner-scoped upload queue with exponential backoff, deduplication, and automatic resume.
- Added `apps/web/src/lib/documentRetrieval.ts`: unified offline-first retrieval (inline → IndexedDB → Supabase Storage with local caching), download, and Web Share support.
- Checked `putLocalBlob()` boolean result in `store.tsx` so failed local storage never silently reports success.
- Included pending attachment upload count alongside metadata outbox in `syncState`, Layout rail, Home status bar, Settings card, and unsynced sign-out warning.
- Scoped `AddAssetPage` draft storage key by mode and user ID (`billsafe_add_draft_v2_<scope>`).
- Added a Restore Preview modal before merging ZIP/JSON backups in `SettingsPage.tsx`.

### UI / UX
- Upgraded `AssetDetailPage.tsx` with 5 tabs (`Overview`, `Warranty`, `Documents`, `Maintenance`, `Claims`) plus real image zoom/rotate and inline PDF preview.
- Upgraded `VaultPage.tsx` with desktop Grid/List view toggle plus Category and Brand dropdown filters.
- Added opt-in warm charcoal Dark Mode (`data-theme="dark"`) in `SettingsPage.tsx` and `apps/web/src/index.css`, persisted via `localStorage`.

### Tests & Documentation
- Added `attachmentQueue.test.ts`, `documentRetrieval.test.ts`, and 8-viewport responsive visual QA verification.
- Added `docs/IMPLEMENTATION_REPORT.md`, `docs/QA_VALIDATION_REPORT.md`, `docs/FEATURE_PARITY_MATRIX.md`, `docs/REMAINING_ISSUES.md`, and `docs/RELEASE_CHECKLIST.md`.

## `bb5ab3e` — Roadmap Reliability & Parity Fixes
- Hardened complaint PDF guards, blank-by-default invoice capture, pre-save duplicate check, honest sync status, Settings grouping, Landing/Home/Vault polish, Android parity fixes, IndexedDB blob store, Claim Evidence ZIP, SQL migration `0006`, shared parity test vectors (`Vitest` + `JUnit`), ZIP roundtrip tests, 1,000-item search perf test, and mobile overflow/seal visual fixes.
