import { parseGs1Barcode, type Gs1PackData } from "@/lib/gs1Parser";

type NativeBarcodeDetector = {
  detect: (source: ImageBitmapSource) => Promise<Array<{ rawValue?: string }>>;
};

function getNativeBarcodeDetector(): NativeBarcodeDetector | null {
  if (typeof window === "undefined") return null;
  const ctor = (window as unknown as { BarcodeDetector?: new (opts: { formats: string[] }) => NativeBarcodeDetector })
    .BarcodeDetector;
  if (typeof ctor !== "function") return null;
  try {
    return new ctor({
      formats: ["data_matrix", "ean_13", "ean_8", "code_128", "upc_a", "qr_code"],
    });
  } catch {
    return null;
  }
}

async function dataUrlToBlob(dataUrl: string): Promise<Blob> {
  const res = await fetch(dataUrl);
  return res.blob();
}

/**
 * Decodes pharmaceutical GS1 DataMatrix or retail barcodes from an image data URL.
 * Prefers native BarcodeDetector when available, falling back cleanly to lazy-loaded `zxing-wasm/reader`.
 * Never throws; returns null if no barcode is detected or decoding is unavailable.
 */
export async function decodeBarcodeFromDataUrl(
  dataUrl: string
): Promise<Gs1PackData | null> {
  if (!dataUrl || typeof window === "undefined") return null;

  try {
    const blob = await dataUrlToBlob(dataUrl);

    // 1. Fast native BarcodeDetector (Chrome/Edge/Android WebView)
    const detector = getNativeBarcodeDetector();
    if (detector && typeof createImageBitmap === "function") {
      try {
        const bitmap = await createImageBitmap(blob);
        const found = await detector.detect(bitmap);
        bitmap.close?.();
        for (const item of found) {
          const parsed = parseGs1Barcode(item.rawValue || "");
          if (parsed) return parsed;
        }
      } catch {
        // Fall through to zxing-wasm
      }
    }

    // 2. Cross-browser fallback via lazy-loaded zxing-wasm/reader
    const { readBarcodes } = await import("zxing-wasm/reader");
    const results = await readBarcodes(blob, {
      formats: ["DataMatrix", "EAN-13", "EAN-8", "Code128", "UPC-A", "QRCode"],
      tryHarder: true,
      maxNumberOfSymbols: 3,
    });

    for (const r of results) {
      const parsed = parseGs1Barcode(r.text || "");
      if (parsed) return parsed;
    }
    return null;
  } catch {
    return null;
  }
}
