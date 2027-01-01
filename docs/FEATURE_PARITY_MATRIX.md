# BillSafe Web & Android Feature Parity Matrix

| Capability | Web | Android | Status |
|---|---|---|---|
| Local offline vault (no sign-in) | Demo vault (`localStorage`) | Full offline device vault | Partially implemented (signed-in web caches locally) |
| Offline attachment storage before cloud upload | IndexedDB (`localBlobStore.ts`) + upload queue (`attachmentQueue.ts`) | Private app storage | Implemented and verified (unit); live cloud resume pending |
| Document preview (image/PDF, zoom, rotate, share) | `AssetDetailPage` Documents tab (`documentRetrieval.ts`) | `ShowProofScreen` | Implemented and verified (build); live multi-file test pending |
| Pre-save duplicate check | `AddAssetPage` + `findLikelyDuplicateAsset` | `AddAssetScreen` + `ClaimReadinessEngine.findLikelyDuplicate` | Implemented and verified |
| Blank defaults (no guessed category/date/warranty) | `AddAssetPage` | `AddAssetScreen` (category defaults to AC in form state; date/warranty blank) | Partially implemented on Android |
| Account-scoped drafts | `billsafe_add_draft_v2_<scope>` | N/A (single local session) | Implemented and verified |
| Shared business-rule parity tests | `sharedParity.test.ts` (Vitest) | `SharedParityTest.kt` (JUnit) | Implemented and verified |
| Regional script OCR (English / Hindi / Telugu) | Digital PDF text only (no web photo OCR) | On-device ML Kit + optional Gemini key (disclosed) | Partially implemented |
| Complaint PDF accuracy guards | Blocks blank defect & non-Latin scripts (`ComplaintPdfError`) | Blocks blank defect; Skia/HarfBuzz shapes Indic text natively | Implemented and verified |
| Brand guides (16 brands) + source/recorded dates | Yes + prefill into complaint builder | Yes (calls/emails directly) | Implemented and verified |
| Claim Evidence ZIP export | `ClaimsPage` (`buildClaimEvidenceZipAsync`) | Not yet mirrored | Partially implemented (web only) |
| Follow-up reminder from Claims | `ClaimsPage` (`Set follow-up`) | `DeadlineGuard` / `AssetDetail` | Implemented and verified |
| Multi-component warranty UI (`warranty_coverages`) | SQL migration `0006` ready; UI pending | UI pending | Pending |
| ZIP backup export & restore preview | Export + Restore Preview modal (`SettingsPage`) | Export + Restore | Implemented and verified (web preview); fresh-device check pending |
| Light / Dark mode | Opt-in toggle (`data-theme="dark"`) | Theme tokens in place | Implemented and verified (web) |
| Background reminders (app closed) | Foreground-only (explained clearly) | Local WorkManager / AlarmManager + Boot receiver | Partially implemented (web limitation documented) |
| Monetisation / Paid tiers | None (100% free) | None (100% free) | Implemented and verified |
