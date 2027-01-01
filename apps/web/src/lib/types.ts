import type { AssetCategory } from '@billsafe/core';

export interface UserProfile {
  user_id: string;
  email: string;
  inbound_email_token: string;
  last_verification_code: string | null;
  last_verification_at: string | null;
  plan_tier: 'free' | 'family_annual' | 'business_annual';
  email_reminders: boolean;
  push_reminders: boolean;
  default_remind_days: number[];
  timezone: string;
}

export interface AssetRecord {
  id: string;
  user_id: string;
  name: string;
  brand: string | null;
  category: AssetCategory;
  seller_name: string | null;
  invoice_number: string | null;
  duplicate_key: string | null;
  gstin: string | null;
  gstin_valid: boolean;
  purchase_date: string | null;
  amount_paise: number;
  warranty_months: number;
  warranty_expires_on: string | null;
  expected_lifespan_months: number;
  serial_number: string | null;
  ingest_source: 'email' | 'share' | 'upload' | 'camera';
  notes: string | null;
  created_at: string;
}

export interface AttachmentRecord {
  id: string;
  asset_id: string;
  file_name: string;
  mime_type: string;
  size_bytes: number;
  data_url?: string; // Local preview / demo mode only
  storage_path?: string;
  digest_sha256?: string; // SHA-256 verification digest of stored bytes
  is_original?: boolean; // false for legacy compressed WebP image copies
  kind: 'invoice' | 'warranty' | 'service_bill' | 'photo';
  created_at: string;
}

export interface LifecycleRecord {
  id: string;
  asset_id: string | null;
  kind: 'warranty' | 'extended_warranty_cutoff' | 'maintenance' | 'consumable' | 'insurance';
  title: string;
  due_date: string;
  repeat_interval_days: number | null;
  last_completed_at: string | null;
  remind_days: number[];
  done_at: string | null;
}

export interface ClaimRecord {
  id: string;
  asset_id: string;
  stage: 'seller' | 'brand' | 'nch' | 'ejagriti' | 'resolved';
  tier: 'free' | 'pro_paid';
  defect_summary: string;
  prior_ticket_id: string | null;
  requested_remedy: 'repair' | 'replacement' | 'refund';
  timeline_json: Array<{ date: string; note: string }>;
  created_at: string;
}

export interface FeedbackEntry {
  category: 'bug' | 'idea' | 'data_fix';
  page_path: string;
  message: string;
}
