import { useEffect, useMemo, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { AlertTriangle, Camera, Check, FileUp, Loader2, RotateCw } from 'lucide-react';
import {
  ASSET_BENCHMARKS,
  type AssetCategory,
  addDays,
  computeWarrantyExpiry,
  findLikelyDuplicateAsset,
  formatDisplayDate,
  getPresetsForCategory,
  getTodayIso,
  normalizeDateInput,
  parseIndianInvoiceText,
  rupeesToPaise,
  validateGstin,
} from '@billsafe/core';
import { compressAndRotateImage } from '../lib/imageCompress';
import { extractPdfText } from '../lib/pdfExtract';
import { useBillSafe } from '../lib/store';
import { useToast } from '../components/ui/Toast';

type AddStep = 1 | 2 | 3;

function getAddDraftStorageKey(mode: 'supabase' | 'demo', userId: string | undefined): string {
  const scope = mode === 'demo' ? 'demo' : userId || 'signed-out';
  return `billsafe_add_draft_v2_${scope}`;
}

interface SavedAddDraft {
  step?: AddStep;
  name?: string;
  brand?: string;
  category?: AssetCategory | '';
  sellerName?: string;
  invoiceNumber?: string;
  gstin?: string;
  purchaseDate?: string;
  amountRs?: string;
  warrantyMonths?: string;
  serialNumber?: string;
  notes?: string;
}

function loadAddDraft(storageKey: string): SavedAddDraft | null {
  try {
    const raw = sessionStorage.getItem(storageKey);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as unknown;
    return parsed && typeof parsed === 'object' ? (parsed as SavedAddDraft) : null;
  } catch {
    return null;
  }
}

function clearAddDraft(storageKey: string): void {
  try {
    sessionStorage.removeItem(storageKey);
  } catch {
    // ignore storage errors
  }
}

export function AddAssetPage() {
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const { addAsset, assets, profile, mode } = useBillSafe();
  const { showToast } = useToast();
  const activeTimezone = profile?.timezone;
  const draftStorageKey = useMemo(
    () => getAddDraftStorageKey(mode, profile?.user_id),
    [mode, profile?.user_id]
  );

  const isFromShare = params.get('source') === 'share';
  const sharedTitle = params.get('title') ?? '';
  const sharedText = params.get('text') ?? '';

  const initialDraft = useMemo(
    () => (isFromShare ? null : loadAddDraft(draftStorageKey)),
    [isFromShare, draftStorageKey]
  );

  const [step, setStep] = useState<AddStep>(
    isFromShare ? 2 : initialDraft?.step === 2 || initialDraft?.step === 3 ? initialDraft.step : 1
  );
  const [name, setName] = useState(sharedTitle || initialDraft?.name || '');
  const [brand, setBrand] = useState(initialDraft?.brand ?? '');
  const [category, setCategory] = useState<AssetCategory | ''>(initialDraft?.category ?? '');
  const [sellerName, setSellerName] = useState(initialDraft?.sellerName ?? '');
  const [invoiceNumber, setInvoiceNumber] = useState(initialDraft?.invoiceNumber ?? '');
  const [gstin, setGstin] = useState(initialDraft?.gstin ?? '');
  const [purchaseDate, setPurchaseDate] = useState(initialDraft?.purchaseDate ?? '');
  const [amountRs, setAmountRs] = useState(initialDraft?.amountRs ?? '');
  const [warrantyMonths, setWarrantyMonths] = useState(initialDraft?.warrantyMonths ?? '');
  const [serialNumber, setSerialNumber] = useState(initialDraft?.serialNumber ?? '');
  const [notes, setNotes] = useState(sharedText || initialDraft?.notes || '');
  const [selectedPresetIds, setSelectedPresetIds] = useState<string[]>([]);
  const [allowDuplicateSave, setAllowDuplicateSave] = useState(false);

  const [uncertainFields, setUncertainFields] = useState<string[]>([]);
  const [rawFile, setRawFile] = useState<File | null>(null);
  const [previewUrl, setPreviewUrl] = useState<string | null>(null);
  const [rotation, setRotation] = useState<0 | 90 | 180 | 270>(0);
  const [extractedText, setExtractedText] = useState('');
  const [extracting, setExtracting] = useState(false);
  const [extractNote, setExtractNote] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [quickSaving, setQuickSaving] = useState(false);

  const [formError, setFormError] = useState<string | null>(null);

  // Save in-progress draft to sessionStorage so interrupted capture is preserved.
  useEffect(() => {
    const hasContent = Boolean(
      name ||
        brand ||
        category ||
        sellerName ||
        invoiceNumber ||
        gstin ||
        purchaseDate ||
        amountRs ||
        warrantyMonths ||
        serialNumber ||
        notes
    );
    if (!hasContent) {
      clearAddDraft(draftStorageKey);
      return;
    }
    try {
      const payload: SavedAddDraft = {
        step,
        name,
        brand,
        category,
        sellerName,
        invoiceNumber,
        gstin,
        purchaseDate,
        amountRs,
        warrantyMonths,
        serialNumber,
        notes,
      };
      sessionStorage.setItem(draftStorageKey, JSON.stringify(payload));
    } catch {
      // ignore storage errors
    }
  }, [
    draftStorageKey,
    step,
    name,
    brand,
    category,
    sellerName,
    invoiceNumber,
    gstin,
    purchaseDate,
    amountRs,
    warrantyMonths,
    serialNumber,
    notes,
  ]);

  const effectiveCategory: AssetCategory = category || 'other';
  const gstinResult = gstin.trim() ? validateGstin(gstin) : null;
  const normalizedPurchaseDate = normalizeDateInput(purchaseDate);
  const purchaseDateInvalid = Boolean(purchaseDate.trim()) && !normalizedPurchaseDate;
  const hasWarrantyMonths = warrantyMonths.trim() !== '';
  const parsedWarrantyMonths = hasWarrantyMonths ? Number(warrantyMonths) : 0;
  const warrantyInvalid =
    hasWarrantyMonths &&
    (!Number.isInteger(parsedWarrantyMonths) || parsedWarrantyMonths < 0 || parsedWarrantyMonths > 600);
  const presets = category
    ? getPresetsForCategory(category).filter((p) => p.kind !== 'extended_warranty_cutoff')
    : [];

  const warrantyExpiry =
    normalizedPurchaseDate && hasWarrantyMonths && !warrantyInvalid && parsedWarrantyMonths > 0
      ? computeWarrantyExpiry(normalizedPurchaseDate, parsedWarrantyMonths)
      : null;

  const likelyDuplicate = useMemo(
    () =>
      findLikelyDuplicateAsset({
        existingAssets: assets.map((a) => ({
          id: a.id,
          name: a.name,
          sellerName: a.seller_name,
          invoiceNumber: a.invoice_number,
          duplicateKey: a.duplicate_key,
          purchaseDate: a.purchase_date,
          amountPaise: a.amount_paise,
        })),
        sellerName: sellerName.trim() || null,
        invoiceNumber: invoiceNumber.trim() || null,
        purchaseDate: normalizedPurchaseDate,
        amountPaise: rupeesToPaise(amountRs),
      }),
    [assets, sellerName, invoiceNumber, normalizedPurchaseDate, amountRs]
  );

  // Reset duplicate override if identifying fields change.
  useEffect(() => {
    setAllowDuplicateSave(false);
  }, [sellerName, invoiceNumber, purchaseDate, amountRs]);

  const markFieldChecked = (field: string) => {
    setUncertainFields((prev) => prev.filter((f) => f !== field));
  };

  const resetDraft = () => {
    clearAddDraft(draftStorageKey);
    setStep(1);
    setName('');
    setBrand('');
    setCategory('');
    setSellerName('');
    setInvoiceNumber('');
    setGstin('');
    setPurchaseDate('');
    setAmountRs('');
    setWarrantyMonths('');
    setSerialNumber('');
    setNotes('');
    setSelectedPresetIds([]);
    setUncertainFields([]);
    setRawFile(null);
    setPreviewUrl(null);
    setExtractedText('');
    setExtractNote(null);
    setFormError(null);
    setAllowDuplicateSave(false);
  };

  const handleFileChange = async (file: File | null) => {
    if (!file) return;
    if (!file.size || (file.type !== 'application/pdf' && !file.type.startsWith('image/'))) {
      showToast({ message: 'Choose a non-empty PDF or image.', tone: 'error' });
      return;
    }
    setRawFile(file);
    setRotation(0);
    setExtractNote(null);
    setUncertainFields([]);

    if (file.type === 'application/pdf') {
      setPreviewUrl(null);
      setExtracting(true);
      try {
        const text = await extractPdfText(file);
        setExtractedText(text);
        if (text.length > 30) {
          const parsed = parseIndianInvoiceText(text);
          const flagged: string[] = [];
          if (parsed.sellerName && !sellerName) setSellerName(parsed.sellerName);
          if (parsed.brand && !brand) setBrand(parsed.brand);
          if (parsed.category !== 'other' && !category) {
            setCategory(parsed.category);
            flagged.push('category');
          }
          if (parsed.invoiceNumber && !invoiceNumber) setInvoiceNumber(parsed.invoiceNumber);
          if (parsed.gstin && !gstin) setGstin(parsed.gstin);
          if (parsed.purchaseDate) setPurchaseDate(parsed.purchaseDate);
          if (parsed.amountPaise && !amountRs) {
            setAmountRs(String(Math.round(parsed.amountPaise / 100)));
            if (parsed.confidence < 80) flagged.push('amount');
          } else if (!parsed.amountPaise) {
            flagged.push('amount');
          }
          if (parsed.serialNumber && !serialNumber) {
            setSerialNumber(parsed.serialNumber);
          } else if (!parsed.serialNumber) {
            flagged.push('serial');
          }
          if (!name && parsed.brand) {
            setName(`${parsed.brand} ${ASSET_BENCHMARKS[parsed.category].label}`);
          } else if (!name) {
            flagged.push('name');
          }
          setUncertainFields(flagged);
          setExtractNote(
            flagged.length > 0
              ? `Read PDF (${parsed.confidence}% match). Please check ${flagged.length} highlighted field${flagged.length === 1 ? '' : 's'}.`
              : `Read PDF (${parsed.confidence}% match). Review the fields below.`
          );
        } else {
          setUncertainFields(['name', 'amount', 'serial']);
          setExtractNote('Scanned PDF attached. Please fill in the highlighted fields below.');
        }
      } catch {
        setUncertainFields(['name', 'amount']);
        setExtractNote('Could not read PDF text locally. File is attached — enter details below.');
      } finally {
        setExtracting(false);
        setStep(2);
      }
      return;
    }

    setUncertainFields(['name', 'amount', 'serial']);
    try {
      const compressed = await compressAndRotateImage(file, 0);
      setPreviewUrl(compressed.dataUrl);
      setExtractNote(`Original photo selected (${(file.size / 1024).toFixed(0)} KB). Preview generated at ${(compressed.sizeBytes / 1024).toFixed(0)} KB. Enter or confirm details below.`);
    } catch {
      setPreviewUrl(null);
      setExtractNote('Preview unavailable. The original file can still be saved. Confirm its details manually.');
    }
    setStep(2);
  };

  const handleQuickSave = async (file: File) => {
    if (!file.size || (file.type !== 'application/pdf' && !file.type.startsWith('image/'))) {
      showToast({ message: 'Choose a non-empty PDF or image.', tone: 'error' });
      return;
    }
    setQuickSaving(true);
    setFormError(null);
    try {
      const bm = ASSET_BENCHMARKS.other;
      const cleanTitle = file.name.replace(/\.[^.]+$/, '').replace(/[_-]+/g, ' ').trim();
      const { asset } = await addAsset({
        name: cleanTitle || 'Receipt (needs review)',
        brand: null,
        category: 'other',
        seller_name: null,
        invoice_number: null,
        gstin: null,
        purchase_date: null,
        amount_paise: 0,
        warranty_months: 0,
        warranty_expires_on: null,
        expected_lifespan_months: bm.expectedLifespanMonths,
        serial_number: null,
        ingest_source: file.type.startsWith('image/') ? 'camera' : 'upload',
        notes: 'Quick-saved — review details in Inbox.',
        attachment: {
          file,
          file_name: file.name,
          mime_type: file.type || 'application/octet-stream',
          size_bytes: file.size,
          is_original: true,
        },
      });
      clearAddDraft(draftStorageKey);
      showToast('Saved on this device — review later in Inbox');
      navigate(`/app/inbox?saved=${encodeURIComponent(asset.id)}`);
    } catch (err) {
      showToast({
        message: err instanceof Error ? err.message : 'Could not quick-save this file.',
        tone: 'error',
      });
    } finally {
      setQuickSaving(false);
    }
  };

  const handleRotate = async () => {
    if (!rawFile || rawFile.type === 'application/pdf') return;
    const nextRot = ((rotation + 90) % 360) as 0 | 90 | 180 | 270;
    setRotation(nextRot);
    // Only rotates the preview thumbnail — original saved file bytes stay immutable.
    const compressed = await compressAndRotateImage(rawFile, nextRot);
    setPreviewUrl(compressed.dataUrl);
  };

  const togglePreset = (id: string) => {
    setSelectedPresetIds((prev) =>
      prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]
    );
  };

  const handleSave = async () => {
    if (purchaseDateInvalid) {
      setFormError('Enter a valid purchase date (YYYY-MM-DD or DD-MM-YYYY).');
      setStep(2);
      return;
    }
    if (warrantyInvalid) {
      setFormError('Warranty length must be a whole number between 0 and 600 months.');
      setStep(2);
      return;
    }
    if (likelyDuplicate && !allowDuplicateSave) {
      setFormError(
        `This looks like a duplicate of "${likelyDuplicate.asset.name}" (${likelyDuplicate.reason}). Review it or check "Save anyway" below.`
      );
      return;
    }
    setFormError(null);
    setSaving(true);
    try {
      const bm = ASSET_BENCHMARKS[effectiveCategory];
      const wMonths = hasWarrantyMonths ? Math.max(0, parsedWarrantyMonths || 0) : 0;
      const today = getTodayIso(new Date(), activeTimezone);

      const extraLifecycles = selectedPresetIds
        .map((id) => presets.find((p) => p.id === id))
        .filter((p): p is NonNullable<typeof p> => Boolean(p))
        .map((p) => ({
          kind: p.kind,
          title: `${p.title} — ${name || brand || bm.label}`,
          due_date: addDays(today, p.repeatIntervalDays ?? 180),
          repeat_interval_days: p.repeatIntervalDays,
          remind_days: p.defaultRemindDays,
        }));

      const { asset, duplicateWarning } = await addAsset({
        name: name.trim() || `${brand || 'Household'} ${bm.label}`,
        brand: brand.trim() || null,
        category: effectiveCategory,
        seller_name: sellerName.trim() || null,
        invoice_number: invoiceNumber.trim() || null,
        gstin: gstin.trim() || null,
        purchase_date: normalizedPurchaseDate,
        amount_paise: rupeesToPaise(amountRs),
        warranty_months: wMonths,
        warranty_expires_on: warrantyExpiry,
        expected_lifespan_months: bm.expectedLifespanMonths,
        serial_number: serialNumber.trim() || null,
        ingest_source: isFromShare
          ? 'share'
          : rawFile?.type.startsWith('image/')
          ? 'camera'
          : 'upload',
        notes: notes.trim() || null,
        attachment: rawFile
          ? {
              file: rawFile,
              file_name: rawFile.name,
              mime_type:
                rawFile.type ||
                (rawFile.name.toLowerCase().endsWith('.pdf')
                  ? 'application/pdf'
                  : 'application/octet-stream'),
              size_bytes: rawFile.size,
              data_url: previewUrl ?? undefined,
              extracted_text: extractedText,
              is_original: true,
            }
          : undefined,
        extraLifecycles,
      });

      clearAddDraft(draftStorageKey);
      showToast(duplicateWarning ? 'Saved (duplicate confirmed)' : 'Saved to your file');
      navigate(`/app/assets/${asset.id}${duplicateWarning ? '?dup=1' : ''}`);
    } catch {
      setSaving(false);
      showToast({ message: 'Could not save bill. Your draft is still here — please retry.', tone: 'error' });
    }
  };

  return (
    <div className="space-y-6">
      {/* Header + 3-Step Swiss Rail (01 Capture -> 02 Confirm -> 03 Save) */}
      <section className="border-b border-ink pb-5">
        <div className="flex items-start justify-between gap-4">
          <div>
            <p className="bs-eyebrow">New Entry</p>
            <h1 className="mt-1.5 font-display text-3xl font-bold tracking-[-0.03em] text-ink">
              Add bill
            </h1>
          </div>
          {(name || brand || category || amountRs || invoiceNumber || purchaseDate || sellerName) && (
            <button
              type="button"
              onClick={resetDraft}
              className="text-xs font-semibold text-ink-muted underline underline-offset-4 hover:text-ink"
            >
              Clear draft
            </button>
          )}
        </div>
        <ol className="mt-4 flex flex-wrap items-center gap-4 text-xs font-semibold" aria-label="Add bill steps">
          <StepCrumb number={1} label="Scan" active={step === 1} done={step > 1} onClick={() => setStep(1)} />
          <span className="h-[1px] w-6 bg-line-strong" aria-hidden="true" />
          <StepCrumb number={2} label="Confirm" active={step === 2} done={step > 2} onClick={() => setStep(2)} />
          <span className="h-[1px] w-6 bg-line-strong" aria-hidden="true" />
          <StepCrumb number={3} label="Save" active={step === 3} done={false} onClick={() => setStep(3)} />
        </ol>
      </section>

      {/* Step 1: Scan — Framed Dropzone (Moodboard Screen 2) */}
      {step === 1 && (
        <section className="bento-card p-6 sm:p-8 space-y-6">
          <div>
            <h2 className="font-display text-xl font-bold text-ink">
              Add your invoice or receipt
            </h2>
            <p className="mt-1 text-sm text-ink-muted">
              Digital PDFs are read on your device. Photo OCR is not enabled on web — enter or confirm photo details manually.
            </p>
          </div>

          <label className="group block cursor-pointer rounded-[6px] border border-dashed border-control-border bg-canvas p-8 sm:p-12 text-center transition-colors hover:border-vermilion hover:bg-surface-subtle">
            <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-[4px] border border-line bg-surface text-ink group-hover:border-vermilion group-hover:text-vermilion transition-colors">
              {extracting ? (
                <Loader2 className="h-5 w-5 animate-spin" />
              ) : (
                <FileUp className="h-5 w-5" strokeWidth={1.75} />
              )}
            </div>
            <p className="mt-4 font-display text-base font-semibold text-ink">
              {extracting ? 'Reading PDF locally…' : 'Tap to upload PDF or invoice image'}
            </p>
            <p className="mt-1 text-xs text-ink-muted">
              PDF, JPG, PNG, or WebP · Read privately on your device
            </p>
            <input
              type="file"
              accept="application/pdf,image/*"
              className="hidden"
              onChange={(e) => handleFileChange(e.target.files?.[0] ?? null)}
            />
          </label>

          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 pt-2">
            <label className="cursor-pointer bs-btn-secondary w-full sm:w-auto">
              <Camera className="h-4 w-4" /> Take photo with camera
              <input
                type="file"
                accept="image/*"
                capture="environment"
                className="hidden"
                onChange={(e) => handleFileChange(e.target.files?.[0] ?? null)}
              />
            </label>

            <label className={`cursor-pointer bs-btn-accent w-full sm:w-auto ${quickSaving ? 'opacity-60 pointer-events-none' : ''}`}>
              {quickSaving ? <Loader2 className="h-4 w-4 animate-spin" /> : null}
              {quickSaving ? 'Saving original…' : 'Quick Save (review later)'}
              <input
                type="file"
                accept="application/pdf,image/*"
                className="hidden"
                onChange={(e) => {
                  const f = e.target.files?.[0];
                  e.target.value = '';
                  if (f) void handleQuickSave(f);
                }}
              />
            </label>

            <button
              type="button"
              onClick={() => {
                setUncertainFields(['name', 'category', 'amount', 'purchaseDate', 'warrantyMonths']);
                setStep(2);
              }}
              className="text-sm font-semibold text-ink underline underline-offset-4 hover:text-vermilion-text transition-colors"
            >
              Skip scan and enter details manually →
            </button>
          </div>
        </section>
      )}

      {/* Step 2: Confirm */}
      {step === 2 && (
        <div className="space-y-4">
          {uncertainFields.length > 0 && (
            <div
              role="status"
              className="rounded-lg border border-status-warn-border bg-status-warn-bg px-4 py-3 text-sm font-semibold text-status-warn-text"
            >
              Check {uncertainFields.length} highlighted field
              {uncertainFields.length === 1 ? '' : 's'} below.
            </div>
          )}

          {extractNote && uncertainFields.length === 0 && (
            <div className="rounded-lg border border-line-strong bg-white px-4 py-3 text-xs font-medium text-ink-muted">
              {extractNote}
            </div>
          )}

          {previewUrl && (
            <div className="bento-card p-4 flex flex-col sm:flex-row items-start gap-4">
              <img
                src={previewUrl}
                alt="Bill preview"
                className="max-h-48 rounded-md border border-line object-contain bg-canvas"
              />
              <div className="flex flex-wrap gap-2">
                <button type="button" onClick={handleRotate} className="bs-btn-secondary !text-xs">
                  <RotateCw className="h-3.5 w-3.5" /> Rotate 90°
                </button>
                <button type="button" onClick={() => setStep(1)} className="bs-btn-secondary !text-xs">
                  Retake photo
                </button>
              </div>
            </div>
          )}

          <div className="bento-card overflow-hidden divide-y divide-line">
            <FieldRow
              label="Item name"
              uncertain={uncertainFields.includes('name')}
              uncertainNote="Please enter or confirm"
            >
              <input
                type="text"
                required
                value={name}
                onChange={(e) => {
                  setName(e.target.value);
                  markFieldChecked('name');
                }}
                placeholder="e.g., Voltas 1.5T Inverter Split AC"
                className="bs-input"
              />
            </FieldRow>

            <div className="grid sm:grid-cols-2 divide-y sm:divide-y-0 sm:divide-x divide-line">
              <FieldRow
                label="Category"
                uncertain={uncertainFields.includes('category')}
                uncertainNote="Choose or confirm"
              >
                <select
                  value={category}
                  onChange={(e) => {
                    setCategory(e.target.value as AssetCategory | '');
                    markFieldChecked('category');
                  }}
                  className="bs-input"
                >
                  <option value="">Select category…</option>
                  {Object.values(ASSET_BENCHMARKS).map((b) => (
                    <option key={b.category} value={b.category}>
                      {b.label}
                    </option>
                  ))}
                </select>
              </FieldRow>
              <FieldRow label="Brand">
                <input
                  type="text"
                  value={brand}
                  onChange={(e) => setBrand(e.target.value)}
                  placeholder="e.g., Voltas, Samsung, Apple"
                  className="bs-input"
                />
              </FieldRow>
            </div>

            <FieldRow
              label="Amount paid (₹)"
              uncertain={uncertainFields.includes('amount')}
              uncertainNote={rawFile ? 'Low scan confidence' : 'Confirm invoice total'}
            >
              <input
                type="number"
                min={0}
                value={amountRs}
                onChange={(e) => {
                  setAmountRs(e.target.value);
                  markFieldChecked('amount');
                }}
                placeholder="41990"
                className="bs-input tabular-nums"
              />
            </FieldRow>

            <div className="grid sm:grid-cols-2 divide-y sm:divide-y-0 sm:divide-x divide-line">
              <FieldRow
                label="Purchase date"
                uncertain={uncertainFields.includes('purchaseDate')}
                uncertainNote="Confirm exact bill date"
              >
                <input
                  type="date"
                  value={purchaseDate}
                  onChange={(e) => {
                    setPurchaseDate(e.target.value);
                    markFieldChecked('purchaseDate');
                    setFormError(null);
                  }}
                  aria-invalid={purchaseDateInvalid}
                  className="bs-input tabular-nums"
                />
                {purchaseDateInvalid && (
                  <p role="alert" className="mt-1.5 text-xs font-semibold text-status-error-text">
                    Enter a real calendar date (YYYY-MM-DD or DD-MM-YYYY).
                  </p>
                )}
              </FieldRow>
              <FieldRow
                label="Warranty (months)"
                uncertain={uncertainFields.includes('warrantyMonths')}
                uncertainNote="Confirm or leave blank if unknown"
              >
                <input
                  type="number"
                  min={0}
                  max={600}
                  step={1}
                  value={warrantyMonths}
                  onChange={(e) => {
                    setWarrantyMonths(e.target.value);
                    markFieldChecked('warrantyMonths');
                    setFormError(null);
                  }}
                  placeholder="Blank = unknown"
                  aria-invalid={warrantyInvalid}
                  className="bs-input tabular-nums"
                />
                {category && !hasWarrantyMonths && (
                  <button
                    type="button"
                    onClick={() => {
                      setWarrantyMonths(String(ASSET_BENCHMARKS[category].defaultWarrantyMonths));
                      markFieldChecked('warrantyMonths');
                    }}
                    className="mt-1.5 text-[11px] font-semibold text-ink underline underline-offset-4 hover:text-vermilion-text"
                  >
                    Use typical {ASSET_BENCHMARKS[category].label} warranty ({ASSET_BENCHMARKS[category].defaultWarrantyMonths} mo)
                  </button>
                )}
                {warrantyInvalid && (
                  <p role="alert" className="mt-1.5 text-xs font-semibold text-status-error-text">
                    Enter a whole number between 0 and 600.
                  </p>
                )}
              </FieldRow>
            </div>

            <FieldRow
              label="Serial / IMEI number"
              uncertain={uncertainFields.includes('serial')}
              uncertainNote="Confirm digits from box or bill"
            >
              <input
                type="text"
                value={serialNumber}
                onChange={(e) => {
                  setSerialNumber(e.target.value.toUpperCase());
                  markFieldChecked('serial');
                }}
                placeholder="Optional but recommended for claims"
                className="bs-input font-mono"
              />
            </FieldRow>

            <div className="grid sm:grid-cols-2 divide-y sm:divide-y-0 sm:divide-x divide-line">
              <FieldRow label="Seller / store">
                <input
                  type="text"
                  value={sellerName}
                  onChange={(e) => setSellerName(e.target.value)}
                  placeholder="Reliance Digital / Amazon"
                  className="bs-input"
                />
              </FieldRow>
              <FieldRow label="Invoice number">
                <input
                  type="text"
                  value={invoiceNumber}
                  onChange={(e) => setInvoiceNumber(e.target.value)}
                  placeholder="INV-RD-2026-4812"
                  className="bs-input font-mono"
                />
              </FieldRow>
            </div>

            <FieldRow label="Seller GSTIN (optional structure check)">
              <input
                type="text"
                value={gstin}
                onChange={(e) => setGstin(e.target.value.toUpperCase())}
                placeholder="15-character GSTIN from tax invoice"
                className="bs-input font-mono"
              />
              {gstinResult && (
                <p
                  className={`mt-1.5 text-xs font-semibold ${
                    gstinResult.valid ? 'text-status-ok-text' : 'text-status-error-text'
                  }`}
                >
                  {gstinResult.valid
                    ? `Format & checksum valid · ${gstinResult.stateName} (not live seller verification)`
                    : gstinResult.issues[0]}
                </p>
              )}
            </FieldRow>

            <div className="p-4 bg-canvas">
              <p className="text-xs font-semibold text-ink-muted">Computed warranty end date</p>
              <p className="mt-0.5 text-sm font-bold text-ink tabular-nums">
                {warrantyExpiry ? `Warranty ends ${formatDisplayDate(warrantyExpiry)}` : 'Unknown (confirm date & months above)'}
              </p>
            </div>
          </div>

          {likelyDuplicate && (
            <div
              role="alert"
              className="rounded-lg border border-status-warn-border bg-status-warn-bg px-4 py-3 text-xs font-medium text-status-warn-text flex flex-wrap items-start gap-2.5"
            >
              <AlertTriangle className="h-4 w-4 shrink-0 mt-0.5" />
              <div className="space-y-1">
                <p className="font-bold">
                  Possible duplicate found: “{likelyDuplicate.asset.name}”
                </p>
                <p>
                  Matches by {likelyDuplicate.reason}.{' '}
                  <Link
                    to={`/app/assets/${likelyDuplicate.asset.id}`}
                    className="font-bold underline underline-offset-4"
                  >
                    Open existing record →
                  </Link>
                </p>
              </div>
            </div>
          )}

          {formError && (
            <div
              role="alert"
              className="rounded-lg border border-status-error-border bg-status-error-bg px-4 py-3 text-sm font-semibold text-status-error-text"
            >
              {formError}
            </div>
          )}

          <div className="flex flex-col sm:flex-row gap-3">
            <button
              type="button"
              onClick={() => {
                if (purchaseDateInvalid) {
                  setFormError('Enter a valid purchase date (YYYY-MM-DD or DD-MM-YYYY).');
                  return;
                }
                if (warrantyInvalid) {
                  setFormError('Warranty length must be a whole number between 0 and 600 months.');
                  return;
                }
                setFormError(null);
                setStep(3);
              }}
              className="bs-btn-primary flex-1"
            >
              Confirm &amp; continue to Save
            </button>
            <button
              type="button"
              onClick={() => setStep(1)}
              className="bs-btn-secondary"
            >
              Change file
            </button>
          </div>
        </div>
      )}

      {/* Step 3: Save */}
      {step === 3 && (
        <div className="space-y-4">
          <section className="bento-card overflow-hidden">
            <div className="p-5 border-b border-line">
              <h2 className="font-display text-lg font-bold text-ink">Ready to save</h2>
              <p className="mt-0.5 text-sm text-ink-muted">
                Review once before adding this bill to your file.
              </p>
            </div>
            <dl className="divide-y divide-line">
              <SummaryRow label="Item" value={name.trim() || `${brand || 'Household'} ${ASSET_BENCHMARKS[effectiveCategory].label}`} />
              <SummaryRow label="Category" value={category ? ASSET_BENCHMARKS[category].label : 'Not specified'} />
              <SummaryRow label="Amount paid" value={amountRs ? `₹${Number(amountRs).toLocaleString('en-IN')}` : 'Not entered'} />
              <SummaryRow label="Purchased" value={normalizedPurchaseDate ? formatDisplayDate(normalizedPurchaseDate) : 'Not recorded'} />
              <SummaryRow
                label="Warranty ends"
                value={warrantyExpiry ? formatDisplayDate(warrantyExpiry) : 'Unknown'}
              />
              <SummaryRow label="Attachment" value={rawFile ? rawFile.name : 'None'} />
            </dl>
          </section>

          {likelyDuplicate && (
            <div
              role="alert"
              className="rounded-lg border border-status-warn-border bg-status-warn-bg p-4 text-xs text-status-warn-text space-y-2.5"
            >
              <p className="font-bold">
                This looks like a duplicate of “{likelyDuplicate.asset.name}” ({likelyDuplicate.reason}).
              </p>
              <div className="flex flex-wrap items-center justify-between gap-3">
                <Link
                  to={`/app/assets/${likelyDuplicate.asset.id}`}
                  className="font-bold underline underline-offset-4"
                >
                  Open existing record →
                </Link>
                <label className="inline-flex items-center gap-2 font-semibold cursor-pointer">
                  <input
                    type="checkbox"
                    checked={allowDuplicateSave}
                    onChange={(e) => {
                      setAllowDuplicateSave(e.target.checked);
                      setFormError(null);
                    }}
                    className="h-4 w-4 accent-ink"
                  />
                  Save as a separate record anyway
                </label>
              </div>
            </div>
          )}

          {formError && (
            <div
              role="alert"
              className="rounded-lg border border-status-error-border bg-status-error-bg px-4 py-3 text-sm font-semibold text-status-error-text"
            >
              {formError}
            </div>
          )}

          {presets.length > 0 && (
            <section className="bento-card p-5 space-y-3">
              <h3 className="text-[11px] font-bold uppercase tracking-widest text-secondary-text">
                Optional maintenance reminders
              </h3>
              <div className="space-y-2">
                {presets.map((p) => {
                  const selected = selectedPresetIds.includes(p.id);
                  return (
                    <label
                      key={p.id}
                      className={`flex items-start gap-2.5 rounded-[4px] border p-3 text-xs cursor-pointer ${
                        selected ? 'border-ink bg-surface-muted' : 'border-line bg-surface-subtle'
                      }`}
                    >
                      <input
                        type="checkbox"
                        checked={selected}
                        onChange={() => togglePreset(p.id)}
                        className="mt-0.5 h-4 w-4 accent-ink"
                      />
                      <div>
                        <p className="font-semibold text-ink">{p.title}</p>
                        <p className="text-ink-muted mt-0.5">
                          Every {p.repeatIntervalDays} days · {p.estimatedCostHint}
                        </p>
                      </div>
                    </label>
                  );
                })}
              </div>
            </section>
          )}

          <div className="bento-card p-5">
            <label htmlFor="bill-notes" className="block text-xs font-semibold text-ink mb-1.5">
              Notes (optional)
            </label>
            <textarea
              id="bill-notes"
              rows={2}
              value={notes}
              onChange={(e) => setNotes(e.target.value)}
              placeholder="Installation job sheet ID, extended warranty note, etc."
              className="bs-input"
            />
          </div>

          <div className="flex flex-col sm:flex-row gap-3">
            <button
              type="button"
              disabled={saving || Boolean(likelyDuplicate && !allowDuplicateSave)}
              onClick={handleSave}
              className="bs-btn-primary flex-1 disabled:opacity-50 disabled:cursor-not-allowed"
            >
              {saving ? <Loader2 className="h-4 w-4 animate-spin" /> : null}
              {saving ? 'Saving bill…' : 'Save bill to file'}
            </button>
            <button type="button" onClick={() => setStep(2)} className="bs-btn-secondary">
              Back to Confirm
            </button>
          </div>
        </div>
      )}
    </div>
  );
}

function StepCrumb({
  number,
  label,
  active,
  done,
  onClick,
}: {
  number: number;
  label: string;
  active: boolean;
  done: boolean;
  onClick: () => void;
}) {
  return (
    <li>
      <button
        type="button"
        onClick={onClick}
        className={`inline-flex items-center gap-1.5 rounded-[2px] px-2 py-1 font-mono text-[11px] uppercase tracking-[0.06em] ${
          done
            ? 'text-ink font-semibold'
            : active
              ? 'bg-ink text-white font-semibold'
              : 'text-ink-muted'
        }`}
      >
        {done ? <Check className="h-3.5 w-3.5" strokeWidth={2.25} /> : null}
        <span>
          0{number} {label}
        </span>
      </button>
    </li>
  );
}

function FieldRow({
  label,
  uncertain = false,
  uncertainNote,
  children,
}: {
  label: string;
  uncertain?: boolean;
  uncertainNote?: string;
  children: React.ReactNode;
}) {
  return (
    <div
      className={`p-4 ${
        uncertain ? 'bg-status-warn-row border-l-4 border-l-status-warn-text' : 'bg-white'
      }`}
    >
      <div className="flex flex-wrap items-center justify-between gap-2 mb-1.5">
        <label className={`text-xs font-bold ${uncertain ? 'text-status-warn-text' : 'text-ink-muted'}`}>
          {label}
        </label>
        {uncertain && uncertainNote && (
          <span className="rounded border border-status-warn-border bg-status-warn-bg px-2 py-0.5 text-[10px] font-bold text-status-warn-text">
            {uncertainNote}
          </span>
        )}
      </div>
      {children}
    </div>
  );
}

function SummaryRow({ label, value }: { label: string; value: string }) {
  return (
    <div className="flex items-baseline justify-between gap-4 py-3 px-5 text-sm">
      <dt className="text-ink-muted shrink-0">{label}</dt>
      <dd className="font-semibold text-ink text-right tabular-nums break-all">{value}</dd>
    </div>
  );
}

