import { useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { m } from 'framer-motion';
import { AlertTriangle, Camera, CheckCircle2, FileUp, Loader2, RotateCw } from 'lucide-react';
import {
  ASSET_BENCHMARKS,
  type AssetCategory,
  addDays,
  computeWarrantyExpiry,
  getPresetsForCategory,
  getTodayIstIso,
  parseIndianInvoiceText,
  rupeesToPaise,
  validateGstin,
} from '@billsafe/core';
import { compressAndRotateImage } from '../lib/imageCompress';
import { extractPdfText } from '../lib/pdfExtract';
import { useBillSafe } from '../lib/store';
import { BS_EASE, MorphButton, type MorphStatus } from '../components/ui/MotionPrimitives';
import { useToast } from '../components/ui/Toast';

export function AddAssetPage() {
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const { addAsset } = useBillSafe();
  const { showToast } = useToast();

  const isFromShare = params.get('source') === 'share';
  const sharedTitle = params.get('title') ?? '';
  const sharedText = params.get('text') ?? '';

  const [name, setName] = useState(sharedTitle);
  const [brand, setBrand] = useState('');
  const [category, setCategory] = useState<AssetCategory>('ac');
  const [sellerName, setSellerName] = useState('');
  const [invoiceNumber, setInvoiceNumber] = useState('');
  const [gstin, setGstin] = useState('');
  const [purchaseDate, setPurchaseDate] = useState(getTodayIstIso());
  const [amountRs, setAmountRs] = useState('');
  const [warrantyMonths, setWarrantyMonths] = useState('12');
  const [serialNumber, setSerialNumber] = useState('');
  const [notes, setNotes] = useState(sharedText);
  const [selectedPresetIds, setSelectedPresetIds] = useState<string[]>([]);

  const [rawFile, setRawFile] = useState<File | null>(null);
  const [previewUrl, setPreviewUrl] = useState<string | null>(null);
  const [compressedBlob, setCompressedBlob] = useState<Blob | null>(null);
  const [compressedSize, setCompressedSize] = useState<number | null>(null);
  const [rotation, setRotation] = useState<0 | 90 | 180 | 270>(0);
  const [extractedText, setExtractedText] = useState('');
  const [extracting, setExtracting] = useState(false);
  const [extractNote, setExtractNote] = useState<string | null>(null);
  const [dragging, setDragging] = useState(false);
  const [saveStatus, setSaveStatus] = useState<MorphStatus>('idle');

  const gstinResult = gstin.trim() ? validateGstin(gstin) : null;
  const presets = getPresetsForCategory(category).filter((p) => p.kind !== 'extended_warranty_cutoff');

  useEffect(() => {
    const bm = ASSET_BENCHMARKS[category];
    setWarrantyMonths(String(bm.defaultWarrantyMonths));
  }, [category]);

  const handleFileChange = async (file: File | null) => {
    if (!file) return;
    setRawFile(file);
    setRotation(0);
    setExtractNote(null);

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
          if (parsed.sellerName && !sellerName) setSellerName(parsed.sellerName);
          if (parsed.brand && !brand) setBrand(parsed.brand);
          if (parsed.category !== 'other') setCategory(parsed.category);
          if (parsed.invoiceNumber && !invoiceNumber) setInvoiceNumber(parsed.invoiceNumber);
          if (parsed.gstin && !gstin) setGstin(parsed.gstin);
          if (parsed.purchaseDate) setPurchaseDate(parsed.purchaseDate);
          if (parsed.amountPaise && !amountRs) setAmountRs(String(Math.round(parsed.amountPaise / 100)));
          if (parsed.serialNumber && !serialNumber) setSerialNumber(parsed.serialNumber);
          if (!name && parsed.brand) setName(`${parsed.brand} ${ASSET_BENCHMARKS[parsed.category].label}`);
          setExtractNote(`Auto-filled from digital PDF (${parsed.confidence}% match). Verify below.`);
          showToast('Invoice auto-filled from PDF!');
        } else {
          setExtractNote('Scanned PDF attached — fill in key fields below and save.');
        }
      } catch {
        setExtractNote('Could not read PDF text locally — file is attached.');
      } finally {
        setExtracting(false);
      }
      return;
    }

    const compressed = await compressAndRotateImage(file, 0);
    setCompressedBlob(compressed.blob);
    setCompressedSize(compressed.sizeBytes);
    setPreviewUrl(compressed.dataUrl);
    setExtractNote(`Compressed to ${(compressed.sizeBytes / 1024).toFixed(0)} KB WebP. Tap Rotate if sideways.`);
    showToast({ message: `Image shrunk to ${(compressed.sizeBytes / 1024).toFixed(0)} KB`, tone: 'info' });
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
    setSelectedPresetIds((prev) => (prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]));
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaveStatus('loading');
    try {
      const bm = ASSET_BENCHMARKS[category];
      const wMonths = Math.max(0, Number(warrantyMonths) || 0);
      const warrantyExpiry = computeWarrantyExpiry(purchaseDate || null, wMonths);
      const today = getTodayIstIso();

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
        purchase_date: purchaseDate || null,
        amount_paise: rupeesToPaise(amountRs),
        warranty_months: wMonths,
        warranty_expires_on: warrantyExpiry,
        expected_lifespan_months: bm.expectedLifespanMonths,
        serial_number: serialNumber.trim() || null,
        ingest_source: isFromShare ? 'share' : rawFile?.type.startsWith('image/') ? 'camera' : 'upload',
        notes: notes.trim() || null,
        attachment:
          rawFile && compressedBlob
            ? {
                file: compressedBlob,
                file_name:
                  rawFile.type === 'application/pdf'
                    ? rawFile.name
                    : `${rawFile.name.replace(/\.[^.]+$/, '')}.webp`,
                mime_type: rawFile.type === 'application/pdf' ? 'application/pdf' : 'image/webp',
                size_bytes: compressedSize ?? compressedBlob.size,
                data_url: previewUrl ?? undefined,
                extracted_text: extractedText,
              }
            : undefined,
        extraLifecycles,
      });

      setSaveStatus('success');
      showToast(duplicateWarning ? 'Saved (possible duplicate flagged)' : 'Saved to your vault!');
      window.setTimeout(() => {
        navigate(`/app/assets/${asset.id}${duplicateWarning ? '?dup=1' : ''}`);
      }, 260);
    } catch {
      setSaveStatus('idle');
      showToast({ message: 'Could not save bill. Please try again.', tone: 'error' });
    }
  };

  return (
    <div className="max-w-3xl space-y-5">
      <div>
        <h1 className="font-display text-2xl sm:text-3xl font-extrabold tracking-tight text-ink">
          Add Bill &amp; Track Asset
        </h1>
        <p className="mt-0.5 text-sm text-ink-muted">
          Drop a digital PDF (auto-fills locally) or snap a bill photo (shrunk to &lt;250 KB WebP).
        </p>
      </div>

      {/* Bouncy Dashed Dropzone */}
      <m.div
        animate={dragging ? { scale: 1.015 } : { scale: 1 }}
        transition={{ duration: 0.18, ease: BS_EASE }}
        onDragOver={(e) => {
          e.preventDefault();
          setDragging(true);
        }}
        onDragLeave={() => setDragging(false)}
        onDrop={(e) => {
          e.preventDefault();
          setDragging(false);
          const f = e.dataTransfer.files?.[0] ?? null;
          handleFileChange(f);
        }}
        className={`rounded-3xl border-2 border-dashed p-5 sm:p-6 transition-colors ${
          dragging
            ? 'border-brand-600 bg-tint-mint'
            : rawFile
            ? 'border-brand-200 bg-white'
            : 'border-brand-600/35 bg-white hover:border-brand-600/60'
        }`}
      >
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div className="flex items-center gap-3.5 min-w-0">
            <div className="flex h-12 w-12 shrink-0 items-center justify-center rounded-2xl bg-brand-50 text-brand-700">
              {extracting ? (
                <Loader2 className="h-5 w-5 animate-spin" />
              ) : rawFile ? (
                <CheckCircle2 className="h-5 w-5 text-brand-600" />
              ) : (
                <FileUp className="h-5 w-5" />
              )}
            </div>
            <div className="min-w-0">
              <p className="font-display text-sm font-extrabold text-ink truncate">
                {rawFile ? rawFile.name : 'Drop PDF invoice or snap a photo'}
              </p>
              <p className="text-xs text-ink-muted">
                {compressedSize
                  ? `Ready to save (${(compressedSize / 1024).toFixed(0)} KB)`
                  : 'PDF up to 10 MB, or JPG/PNG/WebP auto-compressed'}
              </p>
            </div>
          </div>

          <div className="flex gap-2 shrink-0">
            <label className="cursor-pointer bs-btn-primary !text-xs !py-2 !px-3.5">
              <FileUp className="h-3.5 w-3.5" /> PDF / File
              <input
                type="file"
                accept="application/pdf,image/*"
                className="hidden"
                onChange={(e) => handleFileChange(e.target.files?.[0] ?? null)}
              />
            </label>
            <label className="cursor-pointer bs-btn-secondary !text-xs !py-2 !px-3.5">
              <Camera className="h-3.5 w-3.5" /> Camera
              <input
                type="file"
                accept="image/*"
                capture="environment"
                className="hidden"
                onChange={(e) => handleFileChange(e.target.files?.[0] ?? null)}
              />
            </label>
          </div>
        </div>

        {extractNote && (
          <p className="mt-3.5 rounded-2xl bg-tint-mint border border-brand-200 px-3.5 py-2 text-xs font-medium text-brand-900">
            {extractNote}
          </p>
        )}

        {previewUrl && (
          <div className="mt-4 flex flex-col sm:flex-row items-start gap-4">
            <img
              src={previewUrl}
              alt="Compressed bill preview"
              className="max-h-52 rounded-2xl border border-line object-contain bg-canvas"
            />
            <button type="button" onClick={handleRotate} className="bs-btn-secondary !text-xs !py-2">
              <RotateCw className="h-3.5 w-3.5" /> Rotate 90°
            </button>
          </div>
        )}
      </m.div>

      {/* Form Card */}
      <form onSubmit={handleSave} className="bento-card p-5 sm:p-6 space-y-5">
        <div className="grid gap-4 sm:grid-cols-2">
          <div className="sm:col-span-2">
            <label className="block text-xs font-bold text-ink mb-1.5">Product / Asset Name *</label>
            <input
              type="text"
              required
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="e.g., Daikin 1.5 Ton 5 Star Inverter AC"
              className="bs-input"
            />
          </div>

          <div>
            <label className="block text-xs font-bold text-ink mb-1.5">Category</label>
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
          </div>

          <div>
            <label className="block text-xs font-bold text-ink mb-1.5">Brand</label>
            <input
              type="text"
              value={brand}
              onChange={(e) => setBrand(e.target.value)}
              placeholder="e.g., Daikin, LG, Apple"
              className="bs-input"
            />
          </div>

          <div>
            <label className="block text-xs font-bold text-ink mb-1.5">Amount Paid (₹)</label>
            <input
              type="number"
              min={0}
              value={amountRs}
              onChange={(e) => setAmountRs(e.target.value)}
              placeholder="39990"
              className="bs-input tabular-nums"
            />
          </div>

          <div>
            <label className="block text-xs font-bold text-ink mb-1.5">Purchase Date</label>
            <input
              type="date"
              value={purchaseDate}
              onChange={(e) => setPurchaseDate(e.target.value)}
              className="bs-input"
            />
          </div>

          <div>
            <label className="block text-xs font-bold text-ink mb-1.5">Warranty (Months)</label>
            <input
              type="number"
              min={0}
              value={warrantyMonths}
              onChange={(e) => setWarrantyMonths(e.target.value)}
              className="bs-input tabular-nums"
            />
          </div>

          <div>
            <label className="block text-xs font-bold text-ink mb-1.5">Serial / IMEI Number</label>
            <input
              type="text"
              value={serialNumber}
              onChange={(e) => setSerialNumber(e.target.value.toUpperCase())}
              placeholder="Optional but recommended"
              className="bs-input font-mono"
            />
          </div>

          <div>
            <label className="block text-xs font-bold text-ink mb-1.5">Seller / Marketplace</label>
            <input
              type="text"
              value={sellerName}
              onChange={(e) => setSellerName(e.target.value)}
              placeholder="Appario Retail / Croma / Flipkart"
              className="bs-input"
            />
          </div>

          <div>
            <label className="block text-xs font-bold text-ink mb-1.5">Invoice Number</label>
            <input
              type="text"
              value={invoiceNumber}
              onChange={(e) => setInvoiceNumber(e.target.value)}
              placeholder="BLR8-449021"
              className="bs-input"
            />
          </div>

          <div className="sm:col-span-2">
            <label className="block text-xs font-bold text-ink mb-1.5">
              Seller GSTIN (non-blocking check)
            </label>
            <input
              type="text"
              value={gstin}
              onChange={(e) => setGstin(e.target.value.toUpperCase())}
              placeholder="15-character GSTIN from tax invoice"
              className="bs-input font-mono"
            />
            {gstinResult && (
              <p
                className={`mt-1.5 flex items-center gap-1.5 text-xs font-semibold ${
                  gstinResult.valid ? 'text-brand-700' : 'text-amber-800'
                }`}
              >
                {gstinResult.valid ? (
                  <CheckCircle2 className="h-3.5 w-3.5" />
                ) : (
                  <AlertTriangle className="h-3.5 w-3.5" />
                )}
                {gstinResult.valid
                  ? `Valid GSTIN · ${gstinResult.stateName} (${gstinResult.entityType ?? 'Entity'})`
                  : gstinResult.issues[0]}
              </p>
            )}
          </div>
        </div>

        {/* Maintenance Presets */}
        {presets.length > 0 && (
          <div className="border-t border-line pt-4">
            <h3 className="text-[11px] font-bold uppercase tracking-widest text-ink-muted">
              Optional 1-Tap Maintenance Alerts
            </h3>
            <div className="mt-2.5 grid gap-2 sm:grid-cols-2">
              {presets.map((p) => {
                const selected = selectedPresetIds.includes(p.id);
                return (
                  <label
                    key={p.id}
                    className={`flex items-start gap-2.5 rounded-2xl border p-3 text-xs cursor-pointer transition-colors ${
                      selected
                        ? 'border-brand-600 bg-tint-mint'
                        : 'border-line bg-canvas/50 hover:bg-white'
                    }`}
                  >
                    <input
                      type="checkbox"
                      checked={selected}
                      onChange={() => togglePreset(p.id)}
                      className="mt-0.5 accent-brand-700"
                    />
                    <div>
                      <div className="font-bold text-ink">{p.title}</div>
                      <div className="text-ink-muted mt-0.5">
                        Every {p.repeatIntervalDays}d · {p.estimatedCostHint}
                      </div>
                    </div>
                  </label>
                );
              })}
            </div>
          </div>
        )}

        <div>
          <label className="block text-xs font-bold text-ink mb-1.5">Notes</label>
          <textarea
            rows={2}
            value={notes}
            onChange={(e) => setNotes(e.target.value)}
            placeholder="Installation job sheet ID, extended cover notes, etc."
            className="bs-input"
          />
        </div>

        <MorphButton
          type="submit"
          status={saveStatus}
          idleLabel="Save Asset & Set Warranty Alerts"
          loadingLabel="Saving to Vault…"
          successLabel="Saved!"
          className="bs-btn-dark w-full !py-3.5 !rounded-2xl"
        />
      </form>
    </div>
  );
}
