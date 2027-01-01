# BillSafe Release Checklist

Use actual measured evidence before marking each item ready for a wider beta.

## Pre-Release Gates (P0)
- [x] Completely free — no pricing pages, upgrade CTAs, or paid feature gates
- [x] `"Win Every Claim"` removed from README, package description, and UI
- [x] Shared data sync check passes (`npm run check:shared-data`)
- [x] TypeScript checks pass (`npm run typecheck`)
- [x] Core (`45/45`) and Web (`25/25`) unit tests pass
- [x] Web production build succeeds with prerendered routes (`22`)
- [x] Flow E2E (`3/3`) and Browser E2E (`1/1`) pass
- [x] Zero horizontal overflow across 8 viewports (`320px`–`1920px`)
- [x] Android `testDebugUnitTest assembleDebug` succeeds (`BUILD SUCCESSFUL`)
- [x] Complaint PDFs block blank defect text and non-Latin text drops on web
- [x] Offline IndexedDB save checks return status & queues failed uploads with backoff
- [x] Drafts scoped to account/demo (`billsafe_add_draft_v2_<scope>`)
- [x] Inactive forwarding controls removed from primary Settings
- [x] Restore Preview modal displayed before merging ZIP/JSON backups
- [ ] `0005_protect_plan_tier.sql` applied to live Supabase
- [ ] `0006_component_warranties_and_claim_events.sql` applied to live Supabase
- [ ] Live two-account RLS isolation & account deletion verified
- [ ] Real Android device (`ZD222LCHPH`) tested with `adb install -r`
- [ ] Real-device offline save, reboot reminder delivery, and ZIP restore tested
- [ ] Lighthouse mobile Performance (90+) & Accessibility (95+) measured

## Deployment & Rollback Plan (When Authorized)
- **Web (Cloudflare):** Deploy `apps/web/dist` only after explicit approval; keep previous deployment immutable for instant rollback.
- **Database (Supabase):** Back up schema/data before applying `0005` / `0006`. Both migrations are additive (`CREATE TABLE IF NOT EXISTS` / `BEFORE INSERT OR UPDATE` trigger) so rollback is safe via dropping the trigger or tables if unused.
- **Android:** Increment `versionCode`, build signed AAB/APK, install via `adb install -r` (never wipe user data). Keep previous APK build archived for rollback.
