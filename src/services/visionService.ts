/**
 * Vision Service — Offline-First OCR & Handwritten Prescription Routing Layer.
 *
 * 1. Custom Edge HTR (`dawa_htr_int8.onnx` via onnxruntime-web + Rust EMLU matcher):
 *    Runs on-device MobileNetV3-Small--BiLSTM--CTC inference (~6 ms/word) to read
 *    handwritten prescriptions and East African dosing shorthand (`2x3`, `3x1`, `5/7`, `BD`, `TDS`).
 * 2. Native OS OCR (Android ML Kit / iOS Vision) for dense printed packaging text.
 * 3. Tesseract.js Web Worker fallback on web browsers.
 */
import { Capacitor } from "@capacitor/core";
import { NativeOcr } from "@/plugins/nativeOcr";
import { tellWorker, askWorker } from "@/lib/workerBridge";
import {
  preloadEdgeHtrModel,
  recognizeWithEdgeHtr,
  type EdgeHtrResult,
} from "./edgeHtrService";

export type { EdgeHtrResult };

let _ocrWorker: Worker | null = null;

function getOcrWorker(): Worker {
  if (!_ocrWorker) {
    _ocrWorker = new Worker(
      new URL("../workers/ocrWorker.ts", import.meta.url),
      { type: "module" }
    );
  }
  return _ocrWorker;
}

/**
 * Eagerly warms up both the custom INT8 Edge HTR ONNX model and (on web) Tesseract.
 */
export function preloadOCRModel(): void {
  preloadEdgeHtrModel();
  if (Capacitor.isNativePlatform()) return;
  tellWorker(getOcrWorker(), "preload");
}

/**
 * Runs the custom-trained INT8 Edge HTR model + Rust EMLU matcher + East African
 * dosing shorthand parser directly on a prescription or label image.
 */
export async function recognizeHandwrittenPrescription(
  imageUrl: string
): Promise<EdgeHtrResult> {
  return recognizeWithEdgeHtr(imageUrl);
}

/**
 * Extracts text from an image using an offline-first cascade:
 *   1. Custom INT8 Edge HTR (`dawa_htr_int8.onnx` + Rust EMLU matcher) — if it finds
 *      a confident EMLU drug match or East African dosing shorthand, returns immediately.
 *   2. Native OS OCR (Android ML Kit / iOS Vision) for multi-line printed packaging.
 *   3. Tesseract.js Web Worker fallback (falling back to Edge HTR raw text if needed).
 *
 * @param imageUrl  Base64 data URI or object URL of the image to scan.
 * @returns         Trimmed recognized text string.
 */
export async function extractTextFromImage(imageUrl: string): Promise<string> {
  let edgeResult: EdgeHtrResult | null = null;
  try {
    edgeResult = await recognizeWithEdgeHtr(imageUrl);
    const hasStrongEmluMatch =
      Boolean(edgeResult.matchedDrug) && edgeResult.matchScore >= 0.78;
    const hasParsedDosage = Boolean(edgeResult.parsedSchedule.confirmationPrompt);

    if ((hasStrongEmluMatch || hasParsedDosage) && edgeResult.resolvedText.length >= 2) {
      return edgeResult.resolvedText;
    }
  } catch (edgeErr) {
    console.warn(
      "[visionService] Edge HTR ONNX unavailable or skipped, falling back to OCR:",
      edgeErr
    );
  }

  if (Capacitor.isNativePlatform()) {
    try {
      const { text } = await NativeOcr.recognizeText({ imageData: imageUrl });
      const trimmed = text.trim();
      if (trimmed) return trimmed;
    } catch (err) {
      // Native OCR unavailable (e.g. emulator without Play Services) — fall through
      console.warn(
        "[visionService] Native OCR failed, falling back to Tesseract:",
        err
      );
    }
  }

  // Web / fallback path: delegate to the off-thread Tesseract.js worker
  try {
    const result = await askWorker<
      string,
      { topic: string; id: string; text: string }
    >(getOcrWorker(), "recognize", imageUrl);
    const trimmed = result.text.trim();
    if (trimmed) return trimmed;
  } catch (tessErr) {
    if (edgeResult?.resolvedText) return edgeResult.resolvedText;
    throw tessErr;
  }

  return edgeResult?.resolvedText || "";
}
