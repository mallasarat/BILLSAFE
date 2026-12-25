export interface ApiEnv {
  ASSETS?: Fetcher;
  BILLSAFE_DB?: D1Database;
  BILLSAFE_FILES?: R2Bucket;
  FIREBASE_PROJECT_ID?: string;
  INGEST_WEBHOOK_SECRET?: string;
  ALLOWED_ORIGINS?: string;
  MAX_UPLOAD_BYTES?: string;
}

export interface VerifiedAuthUser {
  uid: string;
  email: string;
  authTimeSec: number;
  issuedAtSec: number;
  expiresAtSec: number;
}
