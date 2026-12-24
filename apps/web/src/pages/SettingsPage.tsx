import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Copy, Download, LogOut, Mail, RefreshCw, Send, Trash2 } from 'lucide-react';
import { REAUTH_REQUIRED_CODE, useBillSafe } from '../lib/store';
import { INBOUND_EMAIL_DOMAIN } from '../lib/config';
import { buildVaultExportZip } from '../lib/zipExport';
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
  const {
    profile,
    assets,
    attachments,
    lifecycles,
    claims,
    updateProfile,
    rotateInboundToken,
    submitFeedback,
    signOut,
    deleteAccountAndData,
    mode,
  } = useBillSafe();

  const [fbCategory, setFbCategory] = useState<FbCategory>('idea');
  const [fbMessage, setFbMessage] = useState('');
  const [fbStatus, setFbStatus] = useState<MorphStatus>('idle');
  const [copyStatus, setCopyStatus] = useState<MorphStatus>('idle');
  const [exportStatus, setExportStatus] = useState<MorphStatus>('idle');
  const [showDeleteConfirm, setShowDeleteConfirm] = useState(false);
  const [deletePassword, setDeletePassword] = useState('');
  const [deleteError, setDeleteError] = useState<string | null>(null);
  const [deleting, setDeleting] = useState(false);

  const inboundAddress = `${profile?.inbound_email_token ?? 'bs-demo'}@${INBOUND_EMAIL_DOMAIN}`;

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(inboundAddress);
      setCopyStatus('success');
      showToast('Forwarding address copied!');
      window.setTimeout(() => setCopyStatus('idle'), 1800);
    } catch {
      showToast({ message: 'Could not copy address', tone: 'error' });
    }
  };

  const handleRotate = async () => {
    try {
      const { serverEnforced } = await rotateInboundToken();
      if (mode === 'firebase' && !serverEnforced) {
        showToast({
          message: 'New secure address saved. Server uniqueness rule pending deployment.',
          tone: 'info',
        });
      } else {
        showToast({ message: 'New forwarding address generated', tone: 'info' });
      }
    } catch (err) {
      showToast({
        message: err instanceof Error ? err.message : 'Could not rotate forwarding address',
        tone: 'error',
      });
    }
  };

  const handleExportZip = () => {
    setExportStatus('loading');
    try {
      const zip = buildVaultExportZip({ profile, assets, attachments, lifecycles, claims });
      downloadBlob(zip, `BillSafe_Vault_Export_${new Date().toISOString().slice(0, 10)}.zip`);
      setExportStatus('success');
      showToast('Vault ZIP backup exported!');
      window.setTimeout(() => setExportStatus('idle'), 1800);
    } catch {
      setExportStatus('idle');
      showToast({ message: 'Could not build ZIP backup', tone: 'error' });
    }
  };

  const handleDeleteConfirmed = async () => {
    setDeleteError(null);
    setDeleting(true);
    try {
      await deleteAccountAndData(mode === 'firebase' ? deletePassword : undefined);
      setShowDeleteConfirm(false);
      setDeletePassword('');
      showToast({
        message: mode === 'firebase' ? 'Account & cloud vault deleted' : 'Local demo vault erased',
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
    await submitFeedback({
      category: fbCategory,
      page_path: '/app/settings',
      message: fbMessage.trim(),
    });
    setFbMessage('');
    setFbStatus('success');
    showToast('Feedback sent — thank you!');
    window.setTimeout(() => setFbStatus('idle'), 2000);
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
              className="inline-flex items-center justify-center gap-2 rounded-[0.95rem] bg-pop-coral px-4 py-2.5 text-sm font-bold text-white transition active:scale-[0.97] hover:opacity-95 disabled:opacity-60"
            >
              {deleting ? 'Deleting…' : 'Permanently Delete'}
            </button>
          </>
        }
      >
        <div className="space-y-3">
          {mode === 'firebase' && (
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
            <p role="alert" className="text-xs font-semibold text-rose-700">
              {deleteError}
            </p>
          )}
        </div>
      </Modal>

      <div>
        <h1 className="font-display text-2xl sm:text-3xl font-extrabold tracking-tight text-ink">
          Settings &amp; Privacy
        </h1>
        <p className="mt-0.5 text-sm text-ink-muted">
          Manage your forwarding inbox, alerts, DPDP data export, and account.
        </p>
      </div>

      {/* Inbound Email Dark Card */}
      <section className="bento-card-dark p-5 sm:p-6 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2 font-display font-extrabold text-white">
            <span className="inline-flex h-8 w-8 items-center justify-center rounded-xl bg-mint/15 text-mint">
              <Mail className="h-4 w-4" />
            </span>
            Auto-Forward Invoice Inbox
          </div>
          <div className="flex gap-2">
            <MorphButton
              status={copyStatus}
              idleLabel="Copy"
              successLabel="Copied!"
              idleIcon={<Copy className="h-3.5 w-3.5" />}
              onClick={handleCopy}
              className="inline-flex items-center gap-1.5 rounded-xl bg-white px-3 py-1.5 text-xs font-bold text-ink hover:bg-mint-soft transition-colors"
            />
            <button
              type="button"
              onClick={handleRotate}
              className="inline-flex items-center gap-1.5 rounded-xl border border-white/20 bg-white/10 px-3 py-1.5 text-xs font-bold text-white hover:bg-white/20 transition-colors active:scale-95"
            >
              <RefreshCw className="h-3.5 w-3.5" /> Rotate
            </button>
          </div>
        </div>

        <div className="rounded-2xl bg-white/10 border border-white/15 px-4 py-3 font-mono text-xs sm:text-sm font-semibold text-mint-soft break-all">
          {inboundAddress}
        </div>

        {profile?.last_verification_code && (
          <div className="rounded-2xl bg-mint/15 border border-mint/30 px-4 py-3 text-xs text-mint-soft">
            <strong>Gmail Forwarding Verification Detected:</strong> {profile.last_verification_code}
          </div>
        )}

        <p className="text-xs text-white/65 leading-relaxed">
          <strong className="text-white">30-second Gmail filter tip:</strong> Search{' '}
          <code className="rounded bg-white/10 px-1.5 py-0.5 font-mono text-mint-soft">
            subject:(invoice OR receipt) has:attachment
          </code>{' '}
          → Create filter → Forward to the address above. Confirmation codes appear here automatically.
        </p>
      </section>

      {/* Alerts with Tactile Switches */}
      <section className="bento-card p-5 sm:p-6 space-y-4">
        <h2 className="font-display text-base font-extrabold text-ink">Reminders (Daily 08:00 IST)</h2>

        <ToggleRow
          title="Email reminders (30 / 7 / 1 days)"
          subtitle="Delivered via Resend with strict duplicate suppression."
          checked={profile?.email_reminders ?? true}
          onChange={(val) => {
            updateProfile({ email_reminders: val });
            showToast(val ? 'Email reminders enabled' : 'Email reminders paused');
          }}
        />

        <div className="border-t border-line pt-4">
          <ToggleRow
            title="Web Push alerts"
            subtitle="Optional browser/PWA notifications (VAPID key required in production)."
            checked={profile?.push_reminders ?? false}
            onChange={(val) => {
              updateProfile({ push_reminders: val });
              showToast(val ? 'Push alerts enabled' : 'Push alerts paused');
            }}
          />
        </div>
      </section>

      {/* Feedback */}
      <section className="bento-card p-5 sm:p-6">
        <h2 className="font-display text-base font-extrabold text-ink">
          Send Feedback / Data Fix
        </h2>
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
            loadingLabel="Packing…"
            successLabel="Exported!"
            idleIcon={<Download className="h-4 w-4" />}
            onClick={handleExportZip}
            className="bs-btn-secondary !text-xs sm:!text-sm"
          />
          <button
            type="button"
            onClick={async () => {
              await signOut();
              showToast({ message: 'Signed out', tone: 'info' });
              navigate('/');
            }}
            className="bs-btn-secondary !text-xs sm:!text-sm text-ink-muted"
          >
            <LogOut className="h-4 w-4" /> Sign Out
          </button>
          <button
            type="button"
            onClick={() => setShowDeleteConfirm(true)}
            className="inline-flex items-center gap-2 rounded-[0.95rem] border border-rose-200 bg-tint-coral px-4 py-2.5 text-xs sm:text-sm font-bold text-rose-700 hover:bg-rose-100 transition-colors active:scale-95"
          >
            <Trash2 className="h-4 w-4" /> Delete Account &amp; Files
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
        className={`relative inline-flex h-7 w-12 shrink-0 items-center rounded-full p-0.5 transition-colors duration-200 ${
          checked ? 'bg-brand-600' : 'bg-line-strong'
        }`}
      >
        <span
          style={{
            transform: checked ? 'translateX(20px)' : 'translateX(0px)',
            transition: 'transform 220ms cubic-bezier(0.22, 1, 0.36, 1)',
          }}
          className="h-6 w-6 rounded-full bg-white shadow-sm"
        />
      </button>
    </div>
  );
}
