import { useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Bell, Download, Globe, Lock, LogOut, Mail, RefreshCw, Send, Trash2, Upload, Users } from 'lucide-react';
import { IST_TIMEZONE, getTodayIso, resolveTimezone } from '@billsafe/core';
import { REAUTH_REQUIRED_CODE, useBillSafe } from '../lib/store';
import { INBOUND_EMAIL_DOMAIN } from '../lib/config';
import { parseVaultBackupZip } from '../lib/zipExport';
import { buildVaultJsonBackup, parseVaultJsonBackup } from '../lib/vaultBackup';
import { disableAppLock, enableAppLock, isAppLockEnabled } from '../lib/appLock';
import { LOCALE_LABELS, useI18n, type AppLocale } from '../lib/i18n';
import {
  getWebNotificationStatus,
  requestWebNotificationPermission,
  sendTestWebNotification,
} from '../lib/notifications';
import { downloadBlob } from '../components/Badges';
import { Modal } from '../components/ui/Modal';
import {
  MorphButton,
  SlidingPillGroup,
  type MorphStatus,
} from '../components/ui/MotionPrimitives';
import { useToast } from '../components/ui/Toast';

type FbCategory = 'bug' | 'idea' | 'data_fix';

const FB_ITEMS: ReadonlyArray<{ value: FbCategory; label: string }> = [
  { value: 'idea', label: 'Idea' },
  { value: 'bug', label: 'Bug' },
  { value: 'data_fix', label: 'Data fix' },
];

export function SettingsPage() {
  const navigate = useNavigate();
  const { showToast } = useToast();
  const { locale, setLocale, t } = useI18n();
  const restoreInputRef = useRef<HTMLInputElement | null>(null);
  const restoreZipInputRef = useRef<HTMLInputElement | null>(null);
  const {
    profile,
    assets,
    attachments,
    lifecycles,
    claims,
    updateProfile,
    exportVaultZip,
    restoreBackup,
    submitFeedback,
    signOut,
    deleteAccountAndData,
    syncState,
    pendingOutboxCount,
    lastSyncedAtIso,
    lastSyncError,
    retrySync,
    mode,
  } = useBillSafe();

  const [fbCategory, setFbCategory] = useState<FbCategory>('idea');
  const [fbMessage, setFbMessage] = useState('');
  const [fbStatus, setFbStatus] = useState<MorphStatus>('idle');
  const [exportStatus, setExportStatus] = useState<MorphStatus>('idle');
  const [restoringZip, setRestoringZip] = useState(false);
  const [notifStatus, setNotifStatus] = useState(() => getWebNotificationStatus());
  const activeTimezone = resolveTimezone(profile?.timezone);
  const deviceTimezone =
    typeof Intl !== 'undefined'
      ? resolveTimezone(Intl.DateTimeFormat().resolvedOptions().timeZone)
      : IST_TIMEZONE;
  const [showDeleteConfirm, setShowDeleteConfirm] = useState(false);
  const [showSignOutWarn, setShowSignOutWarn] = useState(false);
  const [deletePassword, setDeletePassword] = useState('');
  const [deleteError, setDeleteError] = useState<string | null>(null);
  const [deleting, setDeleting] = useState(false);
  const [lockEnabled, setLockEnabled] = useState(() => isAppLockEnabled());
  const [newPin, setNewPin] = useState('');
  const [householdEmail, setHouseholdEmail] = useState('');

  const inboundAddress = `${profile?.inbound_email_token ?? 'bs-demo'}@${INBOUND_EMAIL_DOMAIN}`;

  const handleExportZip = async () => {
    setExportStatus('loading');
    try {
      const result = await exportVaultZip();
      const todayLabel = getTodayIso(new Date(), activeTimezone);
      downloadBlob(result.blob, `BillSafe_Vault_Export_${todayLabel}.zip`);
      setExportStatus('success');
      if (result.failedFiles.length > 0 || result.missingFiles.length > 0) {
        const skipped = result.failedFiles.length + result.missingFiles.length;
        showToast({
          message: `ZIP exported with ${result.bundledFiles} document(s). ${skipped} file(s) could not be bundled.`,
          tone: 'info',
        });
      } else {
        showToast(`ZIP backup exported with ${result.bundledFiles} document(s)!`);
      }
      window.setTimeout(() => setExportStatus('idle'), 1800);
    } catch (err) {
      setExportStatus('idle');
      showToast({
        message: err instanceof Error ? err.message : 'Could not build ZIP backup',
        tone: 'error',
      });
    }
  };

  const handleRestoreZip = async (file: File) => {
    setRestoringZip(true);
    try {
      const parsed = await parseVaultBackupZip(file);
      const res = await restoreBackup(parsed.backup, parsed.bundledFiles, parsed.missingFiles);
      const notes: string[] = [
        `Restored ${res.addedAssets} item(s), ${res.restoredFiles} document(s), ${res.addedLifecycles} reminder(s), ${res.addedClaims} claim(s)`,
      ];
      if (res.skippedDuplicates > 0) notes.push(`${res.skippedDuplicates} duplicate(s) skipped`);
      if (res.missingFiles > 0) notes.push(`${res.missingFiles} missing file(s)`);
      if (res.failedFiles > 0) notes.push(`${res.failedFiles} file upload(s) failed`);
      showToast({
        message: notes.join(' · '),
        tone: res.failedFiles > 0 || res.missingFiles > 0 ? 'info' : 'success',
      });
    } catch (err) {
      showToast({
        message: err instanceof Error ? err.message : 'ZIP restore failed',
        tone: 'error',
      });
    } finally {
      setRestoringZip(false);
    }
  };

  const handleDeleteConfirmed = async () => {
    setDeleteError(null);
    setDeleting(true);
    try {
      await deleteAccountAndData(mode === 'supabase' ? deletePassword : undefined);
      setShowDeleteConfirm(false);
      setDeletePassword('');
      showToast({
        message: mode === 'supabase' ? 'Account, data & stored files deleted' : 'Local demo vault erased',
        tone: 'info',
      });
      navigate('/');
    } catch (err) {
      const code =
        err && typeof err === 'object' && 'code' in err && typeof err.code === 'string'
          ? err.code
          : '';
      const msg =
        code === REAUTH_REQUIRED_CODE
          ? 'Enter your account password to verify your identity before anything is deleted.'
          : err instanceof Error
            ? err.message
            : 'Could not delete account. Please sign in again and retry.';
      setDeleteError(msg);
      showToast({ message: msg, tone: 'error' });
    } finally {
      setDeleting(false);
    }
  };

  const handleFeedback = async (e: React.FormEvent) => {
    e.preventDefault();
    if (fbMessage.trim().length < 3) return;
    setFbStatus('loading');
    try {
      await submitFeedback({
        category: fbCategory,
        page_path: '/app/settings',
        message: fbMessage.trim(),
      });
      setFbMessage('');
      setFbStatus('success');
      showToast('Feedback sent — thank you!');
      window.setTimeout(() => setFbStatus('idle'), 2000);
    } catch (err) {
      setFbStatus('idle');
      showToast({
        message: err instanceof Error ? err.message : 'Could not send feedback. Please try again.',
        tone: 'error',
      });
    }
  };

  return (
    <div className="max-w-3xl space-y-5">
      <Modal
        open={showDeleteConfirm}
        onClose={() => {
          if (deleting) return;
          setShowDeleteConfirm(false);
          setDeletePassword('');
          setDeleteError(null);
        }}
        title="Delete account & all files?"
        description="This permanently erases your BillSafe account, all saved assets, warranty alerts, and stored bills from web and Android. This cannot be undone."
        footer={
          <>
            <button
              type="button"
              disabled={deleting}
              onClick={() => {
                setShowDeleteConfirm(false);
                setDeletePassword('');
                setDeleteError(null);
              }}
              className="bs-btn-secondary"
            >
              Cancel
            </button>
            <button
              type="button"
              disabled={deleting}
              onClick={() => void handleDeleteConfirmed()}
              className="bs-btn-danger"
            >
              {deleting ? 'Deleting…' : 'Permanently delete'}
            </button>
          </>
        }
      >
        <div className="space-y-3">
          {mode === 'supabase' && (
            <label className="block space-y-1.5">
              <span className="text-xs font-bold text-ink">
                Confirm password (required before deleting data)
              </span>
              <input
                type="password"
                autoComplete="current-password"
                value={deletePassword}
                onChange={(e) => setDeletePassword(e.target.value)}
                placeholder="Enter your password"
                className="bs-input"
              />
            </label>
          )}
          {deleteError && (
            <p role="alert" className="text-xs font-semibold text-status-error-text">
              {deleteError}
            </p>
          )}
        </div>
      </Modal>

      <Modal
        open={showSignOutWarn}
        onClose={() => setShowSignOutWarn(false)}
        title="Unsynced changes waiting to back up"
        description={`You have ${pendingOutboxCount} offline change${pendingOutboxCount === 1 ? '' : 's'} not yet confirmed in cloud storage. Try backing up first or sign out anyway (queued edits stay on this device for this account).`}
        footer={
          <>
            <button
              type="button"
              onClick={() => {
                setShowSignOutWarn(false);
                void retrySync();
              }}
              className="bs-btn-secondary"
            >
              <RefreshCw className="h-3.5 w-3.5" /> Retry backup
            </button>
            <button
              type="button"
              onClick={async () => {
                setShowSignOutWarn(false);
                await signOut();
                showToast({ message: 'Signed out', tone: 'info' });
                navigate('/');
              }}
              className="bs-btn-danger"
            >
              Sign out anyway
            </button>
          </>
        }
      />

      <div className="border-b border-ink pb-5">
        <p className="bs-eyebrow">Preferences &amp; Portability</p>
        <h1 className="mt-1.5 font-display text-3xl font-bold tracking-[-0.03em] text-ink">
          Settings &amp; privacy
        </h1>
        <p className="mt-1 text-sm text-ink-muted">
          Account &amp; security, notifications &amp; display, storage &amp; privacy, and support.
        </p>
      </div>

      {/* Group 1: Storage & Backup Status + Inactive Forwarding Preview */}
      <div className="space-y-4">
        <h2 className="bs-eyebrow border-b border-line pb-2">Storage &amp; privacy</h2>

        {mode === 'supabase' && (
          <section className="bento-card p-5 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <div className="min-w-0">
              <p className="text-sm font-bold text-ink">
                {syncState === 'synced'
                  ? 'Backed up successfully'
                  : syncState === 'syncing'
                    ? 'Backing up…'
                    : syncState === 'pending'
                      ? `Waiting for internet (${pendingOutboxCount} pending)`
                      : syncState === 'error'
                        ? 'Backup failed. Retry'
                        : 'Saved on this device'}
              </p>
              <p className="mt-0.5 text-xs text-ink-muted">
                {lastSyncError
                  ? lastSyncError
                  : lastSyncedAtIso
                    ? `Last backed up ${new Date(lastSyncedAtIso).toLocaleTimeString('en-IN', { hour: '2-digit', minute: '2-digit' })}`
                    : 'Keep your vault safe with regular backups.'}
              </p>
            </div>
            {(syncState === 'pending' || syncState === 'error') && (
              <button
                type="button"
                onClick={() => void retrySync()}
                className="bs-btn-secondary !text-xs !py-2 shrink-0"
              >
                <RefreshCw className="h-3.5 w-3.5" /> Retry backup
              </button>
            )}
          </section>
        )}

        <section className="bento-card-dark p-5 sm:p-6 space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-center gap-2 font-display font-extrabold text-ink">
              <span className="inline-flex h-8 w-8 items-center justify-center rounded-lg bg-header border border-line text-ink">
                <Mail className="h-4 w-4" />
              </span>
              Forwarding Address (Preview — not active yet)
            </div>
            <span className="rounded-[3px] border border-status-warn-border bg-status-warn-bg px-2 py-0.5 text-[10px] font-semibold uppercase tracking-[0.06em] text-status-warn-text">
              Coming later
            </span>
          </div>

          <div className="rounded-xl bg-white border border-line px-4 py-3 font-mono text-xs sm:text-sm font-semibold text-ink-muted break-all">
            {inboundAddress}
          </div>

          {profile?.last_verification_code && (
            <div className="rounded-xl bg-status-ok-bg border border-status-ok-border px-4 py-3 text-xs text-status-ok-text">
              <strong>Last recorded verification code:</strong> {profile.last_verification_code}
            </div>
          )}

          <p className="text-xs text-ink-muted leading-relaxed">
            <strong className="text-ink">Status:</strong> Live inbound email receiving is not enabled yet. Copy and rotate controls are hidden until incoming mail can be processed and confirmed.
          </p>
        </section>
      </div>

      {/* Group 2: Notifications & display */}
      <h2 className="bs-eyebrow border-b border-line pb-2 pt-2">Notifications &amp; display</h2>
      {/* Alerts with Tactile Switches */}
      <section className="bento-card p-5 sm:p-6 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h2 className="font-display text-base font-extrabold text-ink">Reminders</h2>
          <span className="rounded-full border border-line bg-canvas px-2.5 py-0.5 text-[11px] font-semibold text-ink-muted">
            {activeTimezone}
          </span>
        </div>

        <ToggleRow
          title={`Browser alerts (${activeTimezone})`}
          subtitle={
            notifStatus === 'unsupported'
              ? 'This browser does not support desktop/web notifications.'
              : notifStatus === 'denied'
                ? 'Blocked in browser settings. Allow notifications for this site to turn alerts on.'
                : 'Deduplicated alerts only while a BillSafe tab is open.'
          }
          checked={Boolean(profile?.push_reminders) && notifStatus === 'granted'}
          onChange={async (val) => {
            try {
              if (val) {
                const perm = await requestWebNotificationPermission();
                setNotifStatus(perm);
                if (perm !== 'granted') {
                  showToast({
                    message:
                      perm === 'unsupported'
                        ? 'This browser does not support web notifications.'
                        : 'Notifications are blocked in your browser settings.',
                    tone: 'error',
                  });
                  return;
                }
              }
              await updateProfile({ push_reminders: val });
              showToast(val ? 'Browser alerts enabled' : 'Browser alerts paused');
            } catch (err) {
              showToast({
                message: err instanceof Error ? err.message : 'Could not update reminder setting.',
                tone: 'error',
              });
            }
          }}
        />

        {notifStatus === 'granted' && (
          <button
            type="button"
            onClick={() => {
              const sent = sendTestWebNotification();
              showToast(
                sent
                  ? 'Test alert sent'
                  : { message: 'Could not display browser notification', tone: 'error' }
              );
            }}
            className="bs-btn-secondary !text-xs !py-2"
          >
            <Bell className="h-3.5 w-3.5" /> Send test browser alert
          </button>
        )}

        <div className="border-t border-line pt-3 space-y-2">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <p className="text-xs font-bold text-ink">Date &amp; reminder timezone</p>
              <p className="text-[11px] text-ink-muted">
                Used across both web and Android so warranty days match everywhere.
              </p>
            </div>
            <div className="flex flex-wrap gap-1.5">
              {[IST_TIMEZONE, ...(deviceTimezone !== IST_TIMEZONE ? [deviceTimezone] : [])].map((tz) => (
                <button
                  key={tz}
                  type="button"
                  onClick={async () => {
                    try {
                      await updateProfile({ timezone: tz });
                      showToast(`Timezone updated to ${tz}`);
                    } catch (err) {
                      showToast({
                        message: err instanceof Error ? err.message : 'Could not update timezone',
                        tone: 'error',
                      });
                    }
                  }}
                  className={
                    activeTimezone === tz
                      ? 'bs-btn-primary !min-h-[34px] !px-3 !py-1 !text-[11px]'
                      : 'bs-btn-secondary !min-h-[34px] !px-3 !py-1 !text-[11px]'
                  }
                >
                  {tz === IST_TIMEZONE ? 'India (IST)' : tz}
                </button>
              ))}
            </div>
          </div>
          <p className="text-xs text-ink-muted leading-relaxed">
            <strong>Limitations:</strong> Web alerts only appear while a BillSafe tab is open
            (no background push server). Scheduled email reminders are not active in this build.
            For offline background reminders, use the Android app.
          </p>
        </div>
      </section>

      {/* Group 3: Account & security */}
      <h2 className="bs-eyebrow border-b border-line pb-2 pt-2">Account &amp; security</h2>
      {/* Language, App Lock & Household Sharing */}
      <section className="bento-card p-5 sm:p-6 space-y-5">
        <div className="space-y-2">
          <div className="flex items-center gap-2 text-sm font-bold text-ink">
            <Globe className="h-4 w-4 text-ink-muted" /> {t('settings.language')}
          </div>
          <div className="flex flex-wrap gap-2">
            {(['en', 'hi', 'te'] as AppLocale[]).map((code) => (
              <button
                key={code}
                type="button"
                onClick={() => {
                  setLocale(code);
                  showToast(`Language set to ${LOCALE_LABELS[code]}`);
                }}
                className={locale === code ? 'bs-btn-primary !text-xs !py-2' : 'bs-btn-secondary !text-xs !py-2'}
              >
                {LOCALE_LABELS[code]}
              </button>
            ))}
          </div>
        </div>

        <div className="border-t border-line pt-4 space-y-2.5">
          <div className="flex items-center gap-2 text-sm font-bold text-ink">
            <Lock className="h-4 w-4 text-ink-muted" /> {t('settings.appLock')}
          </div>
          <p className="text-xs text-ink-muted">
            Stores only a salted SHA-256 hash on this device to protect casual access alongside Supabase Auth.
          </p>
          {lockEnabled ? (
            <button
              type="button"
              onClick={() => {
                disableAppLock();
                setLockEnabled(false);
                showToast({ message: 'PIN App Lock disabled', tone: 'info' });
              }}
              className="bs-btn-secondary !text-xs"
            >
              Disable PIN Lock
            </button>
          ) : (
            <div className="flex flex-wrap gap-2">
              <input
                type="password"
                inputMode="numeric"
                value={newPin}
                onChange={(e) => setNewPin(e.target.value)}
                placeholder="Set 4–8 digit PIN"
                className="bs-input max-w-[180px]"
              />
              <button
                type="button"
                onClick={() => {
                  void enableAppLock(newPin)
                    .then(() => {
                      setLockEnabled(true);
                      setNewPin('');
                      showToast('PIN App Lock enabled');
                    })
                    .catch((err) => showToast({ message: err instanceof Error ? err.message : 'Invalid PIN', tone: 'error' }));
                }}
                className="bs-btn-primary !text-xs"
              >
                Enable Lock
              </button>
            </div>
          )}
        </div>

        <div className="border-t border-line pt-4 space-y-2.5">
          <div className="flex items-center gap-2 text-sm font-bold text-ink">
            <Users className="h-4 w-4 text-ink-muted" /> {t('settings.household')}
          </div>
          <p className="text-xs text-ink-muted">
            Prepare a family summary pack or share a read-only JSON export. Multi-user live cloud sync is not enabled in this build.
          </p>
          <div className="flex flex-wrap gap-2">
            <input
              type="email"
              value={householdEmail}
              onChange={(e) => setHouseholdEmail(e.target.value)}
              placeholder="Family member email"
              className="bs-input max-w-xs"
            />
            <button
              type="button"
              onClick={() => {
                const email = householdEmail.trim();
                if (!email.includes('@')) {
                  showToast({ message: 'Enter a valid email address', tone: 'error' });
                  return;
                }
                const subject = encodeURIComponent('BillSafe household vault snapshot');
                const body = encodeURIComponent(
                  `I'm sharing our household bill tracker (${assets.length} item(s)) from BillSafe. Live shared cloud sync will be enabled once household rules are deployed; I can send our JSON backup file directly.`
                );
                window.location.href = `mailto:${email}?subject=${subject}&body=${body}`;
              }}
              className="bs-btn-secondary !text-xs"
            >
              Draft Invite Email
            </button>
          </div>
        </div>
      </section>

      {/* Group 4: Support & about */}
      <h2 className="bs-eyebrow border-b border-line pb-2 pt-2">Support &amp; about</h2>
      {/* Feedback */}
      <section className="bento-card p-5 sm:p-6 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h2 className="font-display text-base font-extrabold text-ink">
            Send Feedback / Data Fix
          </h2>
          <Link to="/privacy" className="text-xs font-semibold text-ink underline underline-offset-4">
            Privacy Notice →
          </Link>
        </div>
        <form onSubmit={handleFeedback} className="mt-3.5 space-y-3">
          <SlidingPillGroup
            items={FB_ITEMS}
            value={fbCategory}
            onChange={setFbCategory}
            size="xs"
            className="bg-canvas"
            ariaLabel="Feedback category"
          />
          <textarea
            rows={2}
            value={fbMessage}
            onChange={(e) => setFbMessage(e.target.value)}
            placeholder="Tell us about a missing Indian brand, parser error, or feature idea…"
            className="bs-input"
          />
          <MorphButton
            type="submit"
            status={fbStatus}
            idleLabel="Submit Feedback"
            loadingLabel="Sending…"
            successLabel="Sent!"
            idleIcon={<Send className="h-3.5 w-3.5" />}
            className="bs-btn-primary !text-xs !py-2.5"
          />
        </form>
      </section>

      {/* Portability & Danger Zone */}
      <section className="bento-card p-5 sm:p-6 space-y-4">
        <h2 className="font-display text-base font-extrabold text-ink">
          Data Portability &amp; Account (DPDP Act 2023)
        </h2>
        <div className="flex flex-wrap gap-2.5">
          <MorphButton
            status={exportStatus}
            idleLabel="Export Vault ZIP"
            loadingLabel="Packing bills…"
            successLabel="Exported!"
            idleIcon={<Download className="h-4 w-4" />}
            onClick={() => void handleExportZip()}
            className="bs-btn-primary !text-xs sm:!text-sm"
          />
          <input
            ref={restoreZipInputRef}
            type="file"
            accept="application/zip,.zip"
            className="hidden"
            onChange={(e) => {
              const file = e.target.files?.[0];
              e.target.value = '';
              if (!file) return;
              void handleRestoreZip(file);
            }}
          />
          <button
            type="button"
            disabled={restoringZip}
            onClick={() => restoreZipInputRef.current?.click()}
            className="bs-btn-secondary !text-xs sm:!text-sm disabled:opacity-60"
          >
            <Upload className="h-4 w-4" /> {restoringZip ? 'Restoring ZIP…' : 'Restore ZIP'}
          </button>
          <button
            type="button"
            onClick={() => {
              const jsonBlob = buildVaultJsonBackup({ profile, assets, attachments, lifecycles, claims });
              downloadBlob(jsonBlob, `BillSafe_Backup_${getTodayIso(new Date(), activeTimezone)}.json`);
              showToast('JSON backup downloaded (metadata only for cloud files)');
            }}
            className="bs-btn-secondary !text-xs sm:!text-sm"
          >
            <Download className="h-4 w-4" /> Export JSON
          </button>
          <input
            ref={restoreInputRef}
            type="file"
            accept="application/json,.json"
            className="hidden"
            onChange={(e) => {
              const file = e.target.files?.[0];
              e.target.value = '';
              if (!file) return;
              void file.text().then(async (text) => {
                try {
                  const backup = parseVaultJsonBackup(text);
                  const res = await restoreBackup(backup);
                  showToast(
                    `Restored ${res.addedAssets} item(s), ${res.addedLifecycles} reminder(s), ${res.addedClaims} claim(s)` +
                      (res.skippedDuplicates > 0 ? ` (${res.skippedDuplicates} duplicate(s) skipped)` : '')
                  );
                } catch (err) {
                  showToast({ message: err instanceof Error ? err.message : 'Restore failed', tone: 'error' });
                }
              });
            }}
          />
          <button
            type="button"
            onClick={() => restoreInputRef.current?.click()}
            className="bs-btn-secondary !text-xs sm:!text-sm"
          >
            <Upload className="h-4 w-4" /> Restore JSON
          </button>
          <button
            type="button"
            onClick={async () => {
              if (pendingOutboxCount > 0) {
                setShowSignOutWarn(true);
                return;
              }
              await signOut();
              showToast({ message: 'Signed out', tone: 'info' });
              navigate('/');
            }}
            className="bs-btn-secondary !text-xs sm:!text-sm !border-vermilion-border !text-vermilion-text hover:!bg-vermilion-soft"
          >
            <LogOut className="h-4 w-4" /> Sign Out
          </button>
          <button
            type="button"
            onClick={() => setShowDeleteConfirm(true)}
            className="inline-flex items-center gap-2 rounded-[4px] border border-vermilion-border bg-vermilion-soft px-4 py-2.5 text-xs sm:text-sm font-semibold text-vermilion-text hover:bg-vermilion hover:text-white hover:border-vermilion transition-colors min-h-[44px]"
          >
            <Trash2 className="h-4 w-4" /> Delete account &amp; files
          </button>
        </div>
      </section>
    </div>
  );
}

function ToggleRow({
  title,
  subtitle,
  checked,
  onChange,
}: {
  title: string;
  subtitle: string;
  checked: boolean;
  onChange: (val: boolean) => void;
}) {
  return (
    <div className="flex items-center justify-between gap-4">
      <div>
        <div className="text-sm font-bold text-ink">{title}</div>
        <div className="text-xs text-ink-muted mt-0.5">{subtitle}</div>
      </div>
      <button
        type="button"
        role="switch"
        aria-checked={checked}
        aria-label={title}
        onClick={() => onChange(!checked)}
        className={`relative inline-flex h-6 w-11 shrink-0 items-center rounded-[2px] border p-0.5 transition-colors duration-150 ${
          checked ? 'bg-ink border-ink' : 'bg-surface-muted border-control-border'
        }`}
      >
        <span
          style={{
            transform: checked ? 'translateX(20px)' : 'translateX(0px)',
            transition: 'transform 180ms cubic-bezier(0.22, 1, 0.36, 1)',
          }}
          className="h-4 w-4 rounded-[1px] bg-white"
        />
      </button>
    </div>
  );
}
