# BillSafe — Cloudflare Free Tier Architecture & Setup

BillSafe now keeps **Firebase Auth only** for identity, and runs everything else on **Cloudflare Free Tier**:

- **Web App Hosting:** Workers Static Assets (`wrangler.jsonc`, free & unlimited static requests, SPA fallback)
- **Backend API:** `apps/api-worker` mounted at `/api/*` on the same origin (`run_worker_first: ["/api/*"]`)
- **Database:** **Cloudflare D1** (`BILLSAFE_DB`) — v2 synced vault, unique inbound email tokens, feedback, email ingest idempotency, reminder dedupe
- **File Storage:** **Cloudflare R2** (`BILLSAFE_FILES`) — owner-scoped bill PDFs/images under `billsafe-vault/{uid}/...` (10 GB/mo free, zero egress)
- **Email Forwarding (`@in.billsafe.in`):** `apps/email-worker` connected directly to `billsafe` via **Service Binding** (`API_WORKER`) with HMAC verification
- **Scheduled Reminders:** Cloudflare **Cron Trigger** (`30 3 * * *` = 09:00 IST daily) running `planIstReminders`

---

## 1. Security Model (Firebase Auth + Cloudflare Edge)

- Web and Android sign in with **Firebase Auth** (Email/Password, Phone OTP on Android, Password Reset).
- Every `/api/*` request sends `Authorization: Bearer <firebaseIdToken>`.
- `apps/api-worker/src/auth.ts` verifies the **RS256 JWT signature** against Google's public JWKS using Web Crypto (`iss`, `aud`, `sub`, `exp`, `iat`).
- The server never trusts `uid` from request bodies or query strings — all D1 rows and R2 keys are scoped strictly to the verified `sub` claim.
- Account deletion (`DELETE /api/account`) checks `auth_time` is within 5 minutes, wipes all R2 objects + D1 rows for the user, and then the client deletes the Firebase Auth user.

---

## 2. One-Time Cloudflare Free Tier Setup

Run from the repository root after `npx wrangler login`:

### A. Create D1 Database & Apply Schema Migration
```bash
npx wrangler d1 create billsafe-db
```
Copy the returned `database_id`, uncomment the `d1_databases` block in [`wrangler.jsonc`](../wrangler.jsonc), paste your `database_id`, then apply the schema:
```bash
npx wrangler d1 migrations apply billsafe-db --remote
```

### B. Create R2 Bucket (10 GB/mo free, zero egress)
```bash
npx wrangler r2 bucket create billsafe-vault
```
Uncomment the `r2_buckets` block in [`wrangler.jsonc`](../wrangler.jsonc).

### C. Set Shared HMAC Secret (Both Workers)
Generate a strong random secret (≥ 32 chars) and save it to both Workers:
```bash
# 1. Root `billsafe` Worker (API + Static Assets + Cron)
npx wrangler secret put INGEST_WEBHOOK_SECRET

# 2. Email Worker (must use the EXACT same secret value)
cd apps/email-worker
npx wrangler secret put INGEST_WEBHOOK_SECRET
cd ../..
```

### D. Build & Deploy Both Workers
```bash
npm run build
npx wrangler deploy

cd apps/email-worker
npx wrangler deploy
cd ../..
```

### E. Dashboard Steps
1. **Custom Domain & HTTPS:** Attach your domain (e.g., `billsafe.in`) to the `billsafe` Worker (Free Universal SSL, Full strict). Set `VITE_APP_URL=https://<your-domain>` before building.
2. **Firebase Auth Authorized Domains:** In Firebase Console (`direct-icon-tds98`) → **Authentication → Settings → Authorized domains**, add your custom domain and any `*.workers.dev` preview URL.
3. **Email Routing:** Cloudflare Dashboard → **Email → Email Routing** → route catch-all `*@in.billsafe.in` → `billsafe-email-worker`.
4. **Cloudflare Web Analytics:** Enable in Dashboard (already allowed by CSP in `apps/web/public/_headers`).
5. **Search Console:** Submit `https://<your-domain>/sitemap.xml`.
6. **Android API Base URL:** If not using `https://billsafe.in`, build Android with `-PcloudflareApiBaseUrl=https://<your-domain-or-worker-url>`.

---

## 3. Official Free Tier Limits

- **Workers:** 100,000 requests/day, 10 ms CPU/invocation, 128 MB RAM, 50 subrequests/request.
- **Static Assets:** Unlimited free requests (navigations bypass the Worker script except `/api/*`).
- **D1:** 5 GB total (up to 10 DBs, 500 MB/DB), 5M row reads/day, 100K row writes/day.
- **R2:** 10 GB/month, 1M Class A ops/month, 10M Class B ops/month, **zero egress fees**.
- **Email Routing:** Up to 200 custom addresses per zone, 25 MiB max total email (BillSafe defaults to 15 MiB raw / 10 MiB attachment).
- **Cron Triggers:** Up to 5 per account (BillSafe uses 1: daily 09:00 IST sweep).
- **Web Analytics & Turnstile:** Free & unlimited.
