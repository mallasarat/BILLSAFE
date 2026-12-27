import { useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { Camera, Check, FileUp, Loader2, RotateCw } from 'lucide-react';
import {
  ASSET_BENCHMARKS,
  type AssetCategory,
  addDays,
  computeWarrantyExpiry,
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

export function AddAssetPage() {
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const { addAsset, profile } = useBillSafe();
  const { showToast } = useToast();
  const activeTimezone = profile?.timezone;

  const isFromShare = params.get('source') === 'share';
  const sharedTitle = params.get('title') ?? '';
  const sharedText = params.get('text') ?? '';

  const [step, setStep] = useState<AddStep>(isFromShare ? 2 : 1);
  const [name, setName] = useState(sharedTitle);
  const [brand, setBrand] = useState('');
  const [category, setCategory] = useState<AssetCategory>('ac');
  const [sellerName, setSellerName] = useState('');
  const [invoiceNumber, setInvoiceNumber] = useState('');
  const [gstin, setGstin] = useState('');
  const [purchaseDate, setPurchaseDate] = useState(() => getTodayIso(new Date(), activeTimezone));
  const [amountRs, setAmountRs] = useState('');
  const [warrantyMonths, setWarrantyMonths] = useState('12');
  const [serialNumber, setSerialNumber] = useState('');
  const [notes, setNotes] = useState(sharedText);
  const [selectedPresetIds, setSelectedPresetIds] = useState<string[]>([]);

  const [uncertainFields, setUncertainFields] = useState<string[]>([]);
  const [rawFile, setRawFile] = useState<File | null>(null);
  const [previewUrl, setPreviewUrl] = useState<string | null>(null);
  const [compressedBlob, setCompressedBlob] = useState<Blob | null>(null);
  const [compressedSize, setCompressedSize] = useState<number | null>(null);
  const [rotation, setRotation] = useState<0 | 90 | 180 | 270>(0);
  const [extractedText, setExtractedText] = useState('');
  const [extracting, setExtracting] = useState(false);
  const [extractNote, setExtractNote] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  const [formError, setFormError] = useState<string | null>(null);

  const gstinResult = gstin.trim() ? validateGstin(gstin) : null;
  const normalizedPurchaseDate = normalizeDateInput(purchaseDate);
  const purchaseDateInvalid = Boolean(purchaseDate.trim()) && !normalizedPurchaseDate;
  const parsedWarrantyMonths = Number(warrantyMonths);
  const warrantyInvalid =
    warrantyMonths.trim() !== '' &&
    (!Number.isInteger(parsedWarrantyMonths) || parsedWarrantyMonths < 0 || parsedWarrantyMonths > 600);
  const presets = getPresetsForCategory(category).filter(
    (p) => p.kind !== 'extended_warranty_cutoff'
  );

  useEffect(() => {
    const bm = ASSET_BENCHMARKS[category];
    setWarrantyMonths(String(bm.defaultWarrantyMonths));
  }, [category]);

  const warrantyExpiry = computeWarrantyExpiry(
    normalizedPurchaseDate,
    warrantyInvalid ? 0 : Math.max(0, parsedWarrantyMonths || 0)
  );

  const markFieldChecked = (field: string) => {
    setUncertainFields((prev) => prev.filter((f) => f !== field));
  };

  const handleFileChange = async (file: File | null) => {
    if (!file) return;
    setRawFile(file);
    setRotation(0);
    setExtractNote(null);
    setUncertainFields([]);

    if (file.type === 'application/pdf') {
      setPreviewUrl(null);
      setCompressedBlob(file);
      setCompressedSize(file.size);
      setExtracting(true);
      try {
        const text = await extractPdfText(file);
        setExtractedText(text);
        if (text.length > 30) {
          const parsed = parseIndianInvoiceText(text);
          const flagged: string[] = [];
          if (parsed.sellerName && !sellerName) setSellerName(parsed.sellerName);
          if (parsed.brand && !brand) setBrand(parsed.brand);
          if (parsed.category !== 'other') setCategory(parsed.category);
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

    const compressed = await compressAndRotateImage(file, 0);
    setCompressedBlob(compressed.blob);
    setCompressedSize(compressed.sizeBytes);
    setPreviewUrl(compressed.dataUrl);
    setUncertainFields(['name', 'amount', 'serial']);
    setExtractNote(
      `Photo attached (${(compressed.sizeBytes / 1024).toFixed(0)} KB). Enter or confirm the highlighted details below.`
    );
    setStep(2);
  };

  const handleRotate = async () => {
    if (!rawFile || rawFile.type === 'application/pdf') return;
    const nextRot = ((rotation + 90) % 360) as 0 | 90 | 180 | 270;
    setRotation(nextRot);
    const compressed = await compressAndRotateImage(rawFile, nextRot);
    setCompressedBlob(compressed.blob);
    setCompressedSize(compressed.sizeBytes);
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
    setFormError(null);
    setSaving(true);
    try {
      const bm = ASSET_BENCHMARKS[category];
      const wMonths = Math.max(0, parsedWarrantyMonths || 0);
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
        category,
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
        attachment:
          rawFile && compressedBlob
            ? {
                file: compressedBlob,
                file_name:
                  rawFile.type === 'application/pdf'
                    ? rawFile.name
                    : `${rawFile.name.replace(/\.[^.]+$/, '')}.webp`,
                mime_type:
                  rawFile.type === 'application/pdf' ? 'application/pdf' : 'image/webp',
                size_bytes: compressedSize ?? compressedBlob.size,
                data_url: previewUrl ?? undefined,
                extracted_text: extractedText,
              }
            : undefined,
        extraLifecycles,
      });

      showToast(duplicateWarning ? 'Saved (possible duplicate flagged)' : 'Saved to your file');
      navigate(`/app/assets/${asset.id}${duplicateWarning ? '?dup=1' : ''}`);
    } catch {
      setSaving(false);
      showToast({ message: 'Could not save bill. Please try again.', tone: 'error' });
    }
  };

  return (
    <div className="space-y-6">
      {/* Header + 3-Step Swiss Rail (01 Capture -> 02 Confirm -> 03 Save) */}
      <section className="border-b border-ink pb-5">
        <p className="bs-eyebrow">New Entry</p>
        <h1 className="mt-1.5 font-display text-3xl font-bold tracking-[-0.03em] text-ink">
          Add bill
        </h1>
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

            <button
              type="button"
              onClick={() => {
                setUncertainFields(['name', 'amount', 'purchaseDate', 'warrantyMonths']);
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
              <FieldRow label="Category">
                <select
                  value={category}
                  onChange={(e) => setCategory(e.target.value as AssetCategory)}
                  className="bs-input"
                >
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
              uncertainNote="Low scan confidence"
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
                uncertainNote="Confirm duration on bill"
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
                  aria-invalid={warrantyInvalid}
                  className="bs-input tabular-nums"
                />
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

            <FieldRow label="Seller GSTIN (optional check)">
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
                    ? `Valid GSTIN · ${gstinResult.stateName}`
                    : gstinResult.issues[0]}
                </p>
              )}
            </FieldRow>

            <div className="p-4 bg-canvas">
              <p className="text-xs font-semibold text-ink-muted">Computed warranty end date</p>
              <p className="mt-0.5 text-sm font-bold text-ink tabular-nums">
                {warrantyExpiry ? `Warranty ends ${formatDisplayDate(warrantyExpiry)}` : 'Not set'}
              </p>
            </div>
          </div>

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
              <SummaryRow label="Item" value={name.trim() || `${brand || 'Household'} ${ASSET_BENCHMARKS[category].label}`} />
              <SummaryRow label="Amount paid" value={amountRs ? `₹${Number(amountRs).toLocaleString('en-IN')}` : 'Not entered'} />
              <SummaryRow label="Purchased" value={formatDisplayDate(purchaseDate)} />
              <SummaryRow
                label="Warranty ends"
                value={warrantyExpiry ? formatDisplayDate(warrantyExpiry) : 'Not set'}
              />
              <SummaryRow label="Attachment" value={rawFile ? rawFile.name : 'None'} />
            </dl>
          </section>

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
              disabled={saving}
              onClick={handleSave}
              className="bs-btn-primary flex-1"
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
