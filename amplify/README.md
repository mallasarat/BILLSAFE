# BillSafe AWS Amplify Gen 2 Backend (Free Tier)

This backend replaces Firebase Auth, Cloud Firestore, and Cloud Storage with **AWS Amplify Gen 2** configured for **minimum / free-tier cost** in **`ap-south-1` (Asia Pacific – Mumbai)**.

## Free-Tier Design Choices
- **Auth (`amplify/auth/resource.ts`)**: Email/password ONLY (Cognito indefinite **10,000 MAU/month** free tier). Phone SMS OTP is disabled to avoid per-SMS charges and India TRAI DLT compliance fees.
- **Data (`amplify/data/resource.ts`)**: AppSync GraphQL + DynamoDB on-demand, strict Cognito `userPool` owner-only rules (`allow.owner()`). No API keys, no guest access, and no always-on WebSocket subscriptions.
- **Storage (`amplify/storage/resource.ts`)**: Private per-user S3 prefix `private/{entity_id}/*` (`allow.entity('identity')`).
- **Account Deletion (`amplify/functions/delete-account/`)**: Authenticated Lambda deleting all caller-owned DynamoDB records, verified S3 files, inbound token, and Cognito user.
- **Reminders & Crash Logs**: Stay 100% on-device (`WorkManager` + local redacted `CrashReporter`).

## Before Deploying (Recommended)
1. **Set an AWS Budget alert first** (e.g., `$5/mo` dev, `$15/mo` prod) in AWS Billing → Budgets.
2. Install the AWS CLI v2 and configure your profile in **`ap-south-1` (Mumbai)**:
   ```powershell
   aws configure --profile billsafe
   # Default region name: ap-south-1
   ```
3. Install backend dependencies inside `amplify/`:
   ```powershell
   cd amplify
   npm install
   npm run typecheck
   ```

## Deploy a Dev Sandbox & Generate Android Config
From `amplify/`:
```powershell
$env:AWS_PROFILE="billsafe"
$env:AWS_REGION="ap-south-1"
npx ampx sandbox --outputs-out-dir ../apps/android/app/src/main/res/raw --outputs-version 1.3
```
This writes `apps/android/app/src/main/res/raw/amplify_outputs.json` (gitignored). Rebuild the Android app in Android Studio or via Gradle.

> **Important:** The Android app works cleanly offline/local-only if `amplify_outputs.json` is missing and never crashes on launch. Once you deploy the sandbox or production Amplify app, sign-in and cloud sync activate automatically.

## Production Cutover Checklist
- Never delete anything in the existing Firebase project (`direct-icon-tds98`) until you confirm production AWS sync, attachment upload/download, and account deletion work on a real device.
- Keep `amplify_outputs.json` out of Git (dev vs prod outputs generated per environment).
- If wiring `apps/email-worker` later, point `INGEST_WEBHOOK_URL` to a Lambda Function URL or API Gateway wrapping `apps/email-worker/src/receiver.ts`.
