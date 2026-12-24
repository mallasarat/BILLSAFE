const APP_LOCK_STORAGE = 'billsafe_app_lock_v1';

interface StoredAppLock {
  enabled: boolean;
  saltHex: string;
  hashHex: string;
  updatedAtIso: string;
}

function bytesToHex(bytes: Uint8Array): string {
  return [...bytes].map((b) => b.toString(16).padStart(2, '0')).join('');
}

async function hashPin(saltHex: string, pin: string): Promise<string> {
  const data = new TextEncoder().encode(`${saltHex}:${pin}`);
  const digest = await crypto.subtle.digest('SHA-256', data);
  return bytesToHex(new Uint8Array(digest));
}

export function loadAppLockConfig(): StoredAppLock | null {
  try {
    const raw = localStorage.getItem(APP_LOCK_STORAGE);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<StoredAppLock>;
    if (!parsed.enabled || !parsed.saltHex || !parsed.hashHex) return null;
    return parsed as StoredAppLock;
  } catch {
    return null;
  }
}

export function isAppLockEnabled(): boolean {
  return Boolean(loadAppLockConfig()?.enabled);
}

export async function enableAppLock(pin: string): Promise<void> {
  const trimmed = pin.trim();
  if (!/^\d{4,8}$/.test(trimmed)) {
    throw new Error('PIN must be 4 to 8 digits.');
  }
  const saltBytes = new Uint8Array(16);
  crypto.getRandomValues(saltBytes);
  const saltHex = bytesToHex(saltBytes);
  const hashHex = await hashPin(saltHex, trimmed);
  const record: StoredAppLock = {
    enabled: true,
    saltHex,
    hashHex,
    updatedAtIso: new Date().toISOString(),
  };
  localStorage.setItem(APP_LOCK_STORAGE, JSON.stringify(record));
}

export async function verifyAppLockPin(pin: string): Promise<boolean> {
  const cfg = loadAppLockConfig();
  if (!cfg) return true;
  const candidate = await hashPin(cfg.saltHex, pin.trim());
  if (candidate.length !== cfg.hashHex.length) return false;
  let diff = 0;
  for (let i = 0; i < candidate.length; i += 1) {
    diff |= candidate.charCodeAt(i) ^ cfg.hashHex.charCodeAt(i);
  }
  return diff === 0;
}

export function disableAppLock(): void {
  localStorage.removeItem(APP_LOCK_STORAGE);
}
