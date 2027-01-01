# BillSafe Remaining Issues & Future Work

## P0 / Release-Gate Items Requiring Live Environment
1. **Apply live Supabase migrations:** Run `supabase/migrations/0005_protect_plan_tier.sql` and `supabase/migrations/0006_component_warranties_and_claim_events.sql` on the live Supabase project.
2. **Live two-account isolation & deletion test:** Verify Account A cannot read/delete Account B's Postgres rows, Storage objects, or local cache/drafts, and verify `delete-account` cleans Storage + `auth.users`.
3. **Real Android device validation:** Reconnect `ZD222LCHPH`, run `adb install -r` (never `pm clear`), and verify Share to BillSafe, Show Proof in airplane mode, Deadline Guard notifications across reboot, and backup/restore with real files.

## P1 — Engineering Milestones Not Yet Complete
4. **Hindi/Telugu Unicode font embedding in web PDF exports:** Web complaint PDF export safely blocks non-Latin scripts rather than dropping glyphs. Full embedded font + HarfBuzz-compatible shaping (e.g., client-side fontkit/Noto Sans shaping or HTML-to-print fallback) is still pending.
5. **Multi-component warranty UI:** Migration `0006_component_warranties_and_claim_events.sql` defines `warranty_coverages`, `claim_events`, `claim_attachments`, and `service_records`, but UI CRUD wiring is pending.
6. **Android `AddAssetScreen` category default:** Starts with `AssetCategory.AC` rather than unselected.
7. **Web photo OCR & document cropping:** Digital PDF text extraction works on-device; photo OCR, edge detection, and perspective correction on web remain pending.
8. **Store modularisation:** Splitting `apps/web/src/lib/store.tsx` into focused domain stores (`authStore`, `assetStore`, `claimStore`, `syncService`, etc.) remains planned to reduce maintenance burden.
9. **Closed-browser web reminders:** Currently foreground-only (hourly while tab is open); push/scheduled email delivery is not enabled.

## P2 / P3 — Quality, Accessibility & Validation
10. **Manual re-verification of all 16 brand contacts & CPA 2019 Gazette fees.**
11. **Accessibility & perf baselines:** Run Lighthouse mobile/desktop, TalkBack, keyboard-only walkthrough, and 200% font-scale checks on real hardware.
12. **Fresh-device ZIP restore test:** Test Web ↔ Android ZIP roundtrip with real PDFs and images on a second device.
13. **Pre-existing non-blocking Kotlin warnings:** `SettingsScreen.kt:394` and `SomethingBrokeScreen.kt:282` (`Unused return value of 'runCatching'`).
14. **Household usability validation:** 30-person validation study and assisted-claim testing outside code.
