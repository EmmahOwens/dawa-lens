import jsPDF from "jspdf";
import html2canvas from "html2canvas";

export interface PreparedPdfResult {
  signature: string;
  pdf: jsPDF;
  blob: Blob;
  fileName: string;
  createdAt: number;
}

// In-memory cache for pre-compiled PDFs
let activePreparedPdf: PreparedPdfResult | null = null;
let activeCompilationPromise: Promise<PreparedPdfResult> | null = null;
let activeCompilationSignature: string | null = null;

/**
 * Calculates page cuts across the report content so that pages are split
 * strictly at .pdf-block element boundaries rather than slicing through text or cards.
 */
export function calculateBlockAwarePageCuts(
  container: HTMLElement,
  maxPageHeightPx: number = 1120
): number[] {
  const containerRect = container.getBoundingClientRect();
  const totalHeightPx = container.scrollHeight || container.offsetHeight;
  const blocks = Array.from(container.querySelectorAll(".pdf-block")) as HTMLElement[];

  if (blocks.length === 0 || totalHeightPx <= maxPageHeightPx) {
    return [0, totalHeightPx];
  }

  const cuts: number[] = [0];
  let currentCut = 0;

  while (currentCut < totalHeightPx) {
    const targetCut = currentCut + maxPageHeightPx;
    if (targetCut >= totalHeightPx) {
      cuts.push(totalHeightPx);
      break;
    }

    // Find the furthest block that ends comfortably before targetCut
    let bestCut = targetCut;
    let foundBoundary = false;

    for (const block of blocks) {
      const rect = block.getBoundingClientRect();
      const blockTop = rect.top - containerRect.top;
      const blockBottom = blockTop + rect.height;

      // Check if block starts after currentCut and ends before or at targetCut
      if (blockBottom > currentCut + 100 && blockBottom <= targetCut) {
        bestCut = Math.max(bestCut === targetCut ? 0 : bestCut, blockBottom + 12);
        foundBoundary = true;
      }
    }

    const nextCut = foundBoundary ? Math.min(bestCut, totalHeightPx) : targetCut;
    if (nextCut <= currentCut + 50) {
      // Prevent zero or micro progress if a single block is huge
      const fallbackCut = Math.min(currentCut + maxPageHeightPx, totalHeightPx);
      cuts.push(fallbackCut);
      currentCut = fallbackCut;
    } else {
      cuts.push(nextCut);
      currentCut = nextCut;
    }
  }

  return cuts;
}

/**
 * Generates an A4 PDF from an offscreen or onscreen container.
 * If container has .pdf-page elements, it renders each page cleanly without slicing.
 * Otherwise, it falls back to single-pass block-aware canvas slicing.
 */
export async function compilePdfFromElement(
  container: HTMLElement,
  _fileName: string
): Promise<{ pdf: jsPDF; blob: Blob }> {
  // Wait for custom editorial fonts (Inter, Instrument Serif, JetBrains Mono) before rasterizing
  if (typeof document !== "undefined" && document.fonts && document.fonts.status !== "loaded") {
    try {
      await Promise.race([
        document.fonts.ready,
        new Promise((resolve) => setTimeout(resolve, 500)),
      ]);
    } catch {}
  }

  const pages = Array.from(container.querySelectorAll(".pdf-page")) as HTMLElement[];

  const pdf = new jsPDF({
    orientation: "portrait",
    unit: "mm",
    format: "a4",
  });

  const pdfWidth = pdf.internal.pageSize.getWidth();
  const pdfHeight = pdf.internal.pageSize.getHeight();
  const marginX = 6;
  const marginY = 6;
  const printableWidth = pdfWidth - 2 * marginX; // 198mm
  const printableHeight = pdfHeight - 2 * marginY; // 285mm

  if (pages.length > 0) {
    // Multi-page deterministic flow: render each A4 folio cleanly at crisp 2x DPI
    for (let i = 0; i < pages.length; i++) {
      const pageEl = pages[i];
      if (i > 0) {
        pdf.addPage();
      }

      const canvas = await html2canvas(pageEl, {
        scale: 2,
        useCORS: true,
        logging: false,
        backgroundColor: "#ffffff",
        width: 800,
        windowWidth: 800,
        onclone: (_clonedDoc, clonedEl) => {
          clonedEl.style.position = "static";
          clonedEl.style.left = "0";
          clonedEl.style.top = "0";
          clonedEl.style.width = "800px";
          clonedEl.style.opacity = "1";
          clonedEl.style.visibility = "visible";
          clonedEl.style.pointerEvents = "auto";
          clonedEl.style.overflow = "visible";
          clonedEl.style.margin = "0";
          clonedEl.style.boxShadow = "none";
          clonedEl.style.border = "none";

          // Ensure parent container in cloned document is also visible
          let parent = clonedEl.parentElement;
          while (parent) {
            parent.style.opacity = "1";
            parent.style.visibility = "visible";
            parent = parent.parentElement;
          }
        },
      });

      const imgPdfHeight = printableWidth * (canvas.height / canvas.width);

      if (imgPdfHeight <= printableHeight + 1) {
        const imgData = canvas.toDataURL("image/jpeg", 0.94);
        pdf.addImage(
          imgData,
          "JPEG",
          marginX,
          marginY,
          printableWidth,
          imgPdfHeight,
          undefined,
          "FAST"
        );
      } else {
        // Overflow pagination: split tall .pdf-page into continuation sheets instead of squashing
        const sliceHeightPx = Math.floor((printableHeight / printableWidth) * canvas.width);
        let offsetY = 0;
        let subPage = 0;
        while (offsetY < canvas.height) {
          if (subPage > 0) pdf.addPage();
          const h = Math.min(sliceHeightPx, canvas.height - offsetY);
          const sc = document.createElement("canvas");
          sc.width = canvas.width;
          sc.height = h;
          const ctx = sc.getContext("2d");
          if (ctx) {
            ctx.fillStyle = "#ffffff";
            ctx.fillRect(0, 0, sc.width, sc.height);
            ctx.drawImage(canvas, 0, offsetY, canvas.width, h, 0, 0, canvas.width, h);
          }
          const slicePdfH = printableWidth * (h / canvas.width);
          pdf.addImage(sc.toDataURL("image/jpeg", 0.93), "JPEG", marginX, marginY, printableWidth, slicePdfH, undefined, "FAST");
          offsetY += h;
          subPage++;
        }
      }
    }

    const totalPages = pdf.getNumberOfPages();
    if (totalPages > 2) {
      for (let p = 1; p <= totalPages; p++) {
        pdf.setPage(p);
        pdf.setFontSize(8);
        pdf.setTextColor(120, 120, 120);
        pdf.text(`Page ${p} of ${totalPages}`, pdfWidth - marginX, pdfHeight - 3, { align: "right" });
      }
    }

    const blob = pdf.output("blob");
    return { pdf, blob };
  }

  // Fallback: calculate clean cuts based on .pdf-block sections
  const cuts = calculateBlockAwarePageCuts(container, 1120);

  // Single-pass html2canvas capture (1.5x scale offers crisp 150 DPI with 50% less RAM & ~3x faster than 2.0x)
  const fullCanvas = await html2canvas(container, {
    scale: 1.5,
    useCORS: true,
    logging: false,
    backgroundColor: "#ffffff",
    width: 800,
    windowWidth: 800,
    onclone: (_clonedDoc, clonedEl) => {
      clonedEl.style.position = "static";
      clonedEl.style.left = "0";
      clonedEl.style.top = "0";
      clonedEl.style.width = "800px";
      clonedEl.style.opacity = "1";
      clonedEl.style.visibility = "visible";
      clonedEl.style.pointerEvents = "auto";
      clonedEl.style.overflow = "visible";
    },
  });

  const scale = 1.5;
  const totalPages = cuts.length - 1;

  for (let i = 0; i < totalPages; i++) {
    const sliceStartY = cuts[i];
    const sliceEndY = cuts[i + 1];
    const sliceHeightPx = sliceEndY - sliceStartY;

    // Slice canvas in memory (< 2ms per page)
    const sliceCanvas = document.createElement("canvas");
    sliceCanvas.width = fullCanvas.width;
    sliceCanvas.height = Math.round(sliceHeightPx * scale);

    const sCtx = sliceCanvas.getContext("2d");
    if (sCtx) {
      sCtx.fillStyle = "#ffffff";
      sCtx.fillRect(0, 0, sliceCanvas.width, sliceCanvas.height);
      sCtx.drawImage(
        fullCanvas,
        0,
        Math.round(sliceStartY * scale),
        fullCanvas.width,
        Math.round(sliceHeightPx * scale),
        0,
        0,
        sliceCanvas.width,
        sliceCanvas.height
      );
    }

    if (i > 0) {
      pdf.addPage();
    }

    const imgData = sliceCanvas.toDataURL("image/jpeg", 0.90);
    const slicePdfHeight = printableWidth * (sliceHeightPx / 800);

    pdf.addImage(
      imgData,
      "JPEG",
      marginX,
      marginY,
      printableWidth,
      slicePdfHeight,
      undefined,
      "FAST"
    );

    // Subtle pagination
    pdf.setFontSize(8);
    pdf.setTextColor(150, 150, 150);
    pdf.text(
      `Page ${i + 1} of ${totalPages}`,
      pdfWidth / 2,
      pdfHeight - 10,
      { align: "center" }
    );
  }

  const blob = pdf.output("blob");
  return { pdf, blob };
}

/**
 * Checks if a pre-compiled report is already available for the given signature.
 */
export function getPreparedReport(signature: string): PreparedPdfResult | null {
  if (activePreparedPdf && activePreparedPdf.signature === signature) {
    // Only valid if generated within the last 15 minutes
    if (Date.now() - activePreparedPdf.createdAt < 15 * 60 * 1000) {
      return activePreparedPdf;
    }
  }
  return null;
}

/**
 * Triggers background/speculative pre-compilation of the Care Report PDF.
 * If tapped before completion, listeners can await the returned promise.
 */
export function precompileReport(
  signature: string,
  container: HTMLElement,
  fileName: string,
  _nativeReportData?: any
): Promise<PreparedPdfResult> {
  // If already compiled for this exact signature, return immediately
  const existing = getPreparedReport(signature);
  if (existing) {
    return Promise.resolve(existing);
  }

  // If already in flight for this exact signature, join the promise
  if (activeCompilationPromise && activeCompilationSignature === signature) {
    return activeCompilationPromise;
  }

  activeCompilationSignature = signature;
  activeCompilationPromise = (async () => {
    try {
      const { pdf, blob } = await compilePdfFromElement(container, fileName);

      const prepared: PreparedPdfResult = {
        signature,
        pdf,
        blob,
        fileName,
        createdAt: Date.now(),
      };

      activePreparedPdf = prepared;
      return prepared;
    } finally {
      activeCompilationPromise = null;
    }
  })();

  return activeCompilationPromise;
}

/**
 * Downloads or shares the PDF instantly. If precompiled, executes with 0ms delay.
 * If still compiling, smoothly awaits in-flight compilation.
 */
export async function downloadOrSharePdf({
  signature,
  container,
  fileName,
  patientName,
  nativeReportData,
  preferShare = false,
}: {
  signature: string;
  container: HTMLElement;
  fileName: string;
  patientName: string;
  nativeReportData?: any;
  preferShare?: boolean;
}): Promise<"shared" | "downloaded"> {
  let prepared = getPreparedReport(signature);

  if (!prepared) {
    if (activeCompilationPromise && activeCompilationSignature === signature) {
      prepared = await activeCompilationPromise;
    } else {
      prepared = await precompileReport(signature, container, fileName, nativeReportData);
    }
  }

  if (preferShare && typeof navigator !== "undefined" && typeof File !== "undefined") {
    try {
      const file = new File([prepared.blob], fileName, { type: "application/pdf" });
      if (navigator.canShare && navigator.canShare({ files: [file] })) {
        await navigator.share({
          files: [file],
          title: `Care Report - ${patientName}`,
          text: `Dawa Lens Clinical Care Report for ${patientName}`,
        });
        return "shared";
      }
    } catch (shareErr: any) {
      if (shareErr?.name === "AbortError") return "shared";
    }
  }

  // Delivery: instant web blob download
  const blobUrl = URL.createObjectURL(prepared.blob);
  const link = document.createElement("a");
  link.href = blobUrl;
  link.download = fileName;
  link.click();
  setTimeout(() => URL.revokeObjectURL(blobUrl), 1000);
  return "downloaded";
}

export async function generateTravelCustomsLetterPdf({
  patientName,
  destination,
  departureDate,
  medicines,
  customsNote,
}: {
  patientName: string;
  destination: string;
  departureDate: string;
  medicines: Array<{
    name: string;
    genericName?: string;
    dosage?: string;
    currentQuantity?: number;
    unit?: string;
    batchNumber?: string;
    expiryDate?: string;
  }>;
  customsNote?: string;
}): Promise<void> {
  const pdf = new jsPDF({ orientation: "portrait", unit: "mm", format: "a4" });
  const w = pdf.internal.pageSize.getWidth();
  const margin = 18;
  let y = 20;

  pdf.setFillColor(7, 20, 38);
  pdf.rect(0, 0, w, 30, "F");
  pdf.setTextColor(255, 255, 255);
  pdf.setFontSize(14);
  pdf.setFont("helvetica", "bold");
  pdf.text("MEDICAL TRAVEL DECLARATION", margin, 14);
  pdf.setFontSize(9);
  pdf.setFont("helvetica", "normal");
  pdf.text("CUSTOMS MEDICATION LETTER · DAWA LENS CLINICAL RECORD", margin, 21);

  y = 42;
  pdf.setTextColor(15, 23, 42);
  pdf.setFontSize(10);
  pdf.setFont("helvetica", "bold");
  pdf.text(`Passenger / Patient: ${patientName}`, margin, y);
  y += 6;
  pdf.setFont("helvetica", "normal");
  pdf.text(`Destination: ${destination || "International Travel"}`, margin, y);
  pdf.text(`Departure Date: ${departureDate}`, w - margin, y, { align: "right" });
  y += 8;

  pdf.setFontSize(9);
  const intro =
    "To Whom It May Concern (Airport Customs & Immigration Health Officers): The medications listed below are declared for the personal therapeutic use of the named passenger during travel. Please keep medications in original labeled packaging where possible.";
  const introLines = pdf.splitTextToSize(intro, w - margin * 2);
  pdf.text(introLines, margin, y);
  y += introLines.length * 4.6 + 6;

  // Table header
  pdf.setFillColor(241, 245, 249);
  pdf.rect(margin, y - 4, w - margin * 2, 8, "F");
  pdf.setFont("helvetica", "bold");
  pdf.setFontSize(8);
  pdf.text("BRAND / MEDICINE", margin + 2, y + 1);
  pdf.text("GENERIC (INN)", margin + 52, y + 1);
  pdf.text("DOSAGE", margin + 100, y + 1);
  pdf.text("QTY", margin + 128, y + 1);
  pdf.text("BATCH / EXP", margin + 144, y + 1);
  y += 8;

  pdf.setFont("helvetica", "normal");
  const rows = medicines.length > 0 ? medicines : [{ name: "No active medications recorded" }];
  for (const m of rows) {
    if (y > 250) {
      pdf.addPage();
      y = 20;
    }
    pdf.text(String(m.name || "").slice(0, 26), margin + 2, y);
    pdf.text(String(m.genericName || "—").slice(0, 24), margin + 52, y);
    pdf.text(String(m.dosage || "—").slice(0, 14), margin + 100, y);
    const qtyStr = m.currentQuantity != null ? `${m.currentQuantity} ${m.unit || ""}`.trim() : "—";
    pdf.text(qtyStr.slice(0, 10), margin + 128, y);
    const batchExp = [m.batchNumber, m.expiryDate].filter(Boolean).join(" / ") || "—";
    pdf.text(batchExp.slice(0, 18), margin + 144, y);
    y += 7;
    pdf.setDrawColor(226, 232, 240);
    pdf.line(margin, y - 4.5, w - margin, y - 4.5);
  }

  if (customsNote) {
    y += 6;
    pdf.setFont("helvetica", "bold");
    pdf.setFontSize(8.5);
    pdf.text("DESTINATION CUSTOMS ADVISORY", margin, y);
    y += 5;
    pdf.setFont("helvetica", "normal");
    const noteLines = pdf.splitTextToSize(customsNote.replace(/\*\*/g, ""), w - margin * 2).slice(0, 8);
    pdf.text(noteLines, margin, y);
    y += noteLines.length * 4.5 + 8;
  }

  y = Math.max(y + 10, 240);
  pdf.setDrawColor(148, 163, 184);
  pdf.line(margin, y, margin + 75, y);
  pdf.line(w - margin - 60, y, w - margin, y);
  pdf.setFontSize(8);
  pdf.setTextColor(71, 85, 105);
  pdf.text("Prescribing Physician Signature & Stamp", margin, y + 5);
  pdf.text("Date Verified", w - margin - 60, y + 5);

  const safeDest = (destination || "Travel").replace(/[^a-z0-9]/gi, "-");
  const blobUrl = URL.createObjectURL(pdf.output("blob"));
  const link = document.createElement("a");
  link.href = blobUrl;
  link.download = `DawaLens-Customs-Letter-${safeDest}-${departureDate}.pdf`;
  link.click();
  setTimeout(() => URL.revokeObjectURL(blobUrl), 1000);
}

/**
 * Invalidates the current prepared PDF cache (e.g. when patient changes or logs update).
 */
export function invalidatePreparedPdfCache() {
  activePreparedPdf = null;
  activeCompilationPromise = null;
  activeCompilationSignature = null;
}
