export interface CompressedImageResult {
  blob: Blob;
  dataUrl: string;
  sizeBytes: number;
  width: number;
  height: number;
}

/**
 * Compresses an invoice image client-side to WebP (< ~250 KB target) with manual 90° rotation.
 * Respects Clean-Slate PRD: no fragile auto-deskewing, instant client-side processing.
 */
export async function compressAndRotateImage(
  file: File | Blob,
  rotationDegrees: 0 | 90 | 180 | 270 = 0,
  maxDimension = 1600
): Promise<CompressedImageResult> {
  const bitmap = await createImageBitmap(file);
  const rotated = rotationDegrees === 90 || rotationDegrees === 270;
  const srcW = rotated ? bitmap.height : bitmap.width;
  const srcH = rotated ? bitmap.width : bitmap.height;

  const scale = Math.min(1, maxDimension / Math.max(srcW, srcH));
  const targetW = Math.max(1, Math.round(srcW * scale));
  const targetH = Math.max(1, Math.round(srcH * scale));

  const canvas = document.createElement('canvas');
  canvas.width = targetW;
  canvas.height = targetH;
  const ctx = canvas.getContext('2d');
  if (!ctx) throw new Error('Canvas 2D context unavailable');

  ctx.fillStyle = '#ffffff';
  ctx.fillRect(0, 0, targetW, targetH);
  ctx.translate(targetW / 2, targetH / 2);
  ctx.rotate((rotationDegrees * Math.PI) / 180);
  const drawW = rotated ? targetH : targetW;
  const drawH = rotated ? targetW : targetH;
  ctx.drawImage(bitmap, -drawW / 2, -drawH / 2, drawW, drawH);
  bitmap.close();

  // Adaptive quality step-down to keep images compact inside 1 GB free storage
  let quality = 0.78;
  let blob = await new Promise<Blob>((resolve, reject) => {
    canvas.toBlob((b) => (b ? resolve(b) : reject(new Error('Image compression failed'))), 'image/webp', quality);
  });

  if (blob.size > 250 * 1024) {
    quality = 0.6;
    blob = await new Promise<Blob>((resolve, reject) => {
      canvas.toBlob((b) => (b ? resolve(b) : reject(new Error('Image compression failed'))), 'image/webp', quality);
    });
  }

  const dataUrl = await new Promise<string>((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result));
    reader.onerror = () => reject(new Error('Failed to read image preview'));
    reader.readAsDataURL(blob);
  });

  return { blob, dataUrl, sizeBytes: blob.size, width: targetW, height: targetH };
}
