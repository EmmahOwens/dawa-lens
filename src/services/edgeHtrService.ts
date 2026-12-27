/**
 * Edge HTR Service — On-Device Handwritten Prescription Recognition
 *
 * Runs the custom-trained Dawa Lens INT8 ONNX model (`MobileNetV3-Small + 2-Layer BiLSTM + CTC`,
 * trained on RxHandBD + Doctor's Handwritten Prescription BD + synthetic East African dosages)
 * 100% offline via `onnxruntime-web` (WASM) and couples its CTC beam-search output with:
 *   1. Compiled Rust EMLU Jaro-Winkler matcher (`NativeSearch` -> JNI `libdawa_search.so` / WASM)
 *   2. Deterministic East African dosage shorthand parser (`2x3`, `3x1`, `5/7`, `BD`, `TDS`, `500mg`)
 */

import { NativeSearch } from "@/plugins/nativeSearch";
import {
  parseEastAfricanDosage,
  type ParsedScheduleHint,
} from "./eastAfricanDosageParser";

const DEFAULT_ALPHABET =
  "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789 -./+%()";

export interface EdgeHtrMetadata {
  alphabet: string;
  blank_idx: number;
  img_height: number;
  img_width: number;
  output_shape?: number[];
}

export interface EdgeHtrResult {
  rawText: string;
  resolvedText: string;
  matchedDrug: string | null;
  matchScore: number;
  rxcui?: string;
  confidence: number;
  latencyMs: number;
  parsedSchedule: ParsedScheduleHint;
  engine: "dawa-htr-int8-onnx";
}

const MODEL_URL = "/models/dawa_htr_int8.onnx";
const META_URL = "/models/dawa_htr_meta.json";
const ORT_WASM_BASE = "/ort/";
const EMLU_SNAP_THRESHOLD = 0.78;

// Lazy-loaded singleton state
let _ortModule: typeof import("onnxruntime-web/wasm") | null = null;
let _sessionPromise: Promise<import("onnxruntime-web/wasm").InferenceSession> | null = null;
let _meta: EdgeHtrMetadata = {
  alphabet: DEFAULT_ALPHABET,
  blank_idx: 0,
  img_height: 64,
  img_width: 256,
};

function logAdd(a: number, b: number): number {
  if (a === -Infinity) return b;
  if (b === -Infinity) return a;
  if (a > b) return a + Math.log1p(Math.exp(b - a));
  return b + Math.log1p(Math.exp(a - b));
}

/**
 * Pure greedy CTC decoder for a single sample's flattened (T * C) logits.
 */
export function decodeCtcGreedy(
  logits: ArrayLike<number>,
  timesteps: number,
  numClasses: number,
  alphabet: string = DEFAULT_ALPHABET,
  blankIdx: number = 0
): string {
  const chars: string[] = [];
  let prev = blankIdx;

  for (let t = 0; t < timesteps; t++) {
    const offset = t * numClasses;
    let bestIdx = 0;
    let bestVal = logits[offset];
    for (let c = 1; c < numClasses; c++) {
      const v = logits[offset + c];
      if (v > bestVal) {
        bestVal = v;
        bestIdx = c;
      }
    }
    if (bestIdx !== blankIdx && bestIdx !== prev) {
      const charIdx = bestIdx - 1;
      if (charIdx >= 0 && charIdx < alphabet.length) {
        chars.push(alphabet[charIdx]);
      }
    }
    prev = bestIdx;
  }

  return chars.join("").trim();
}

/**
 * Pure CTC prefix beam search decoder matching `ml/src/alphabet.py`.
 */
export function decodeCtcPrefixBeamSearch(
  logits: ArrayLike<number>,
  timesteps: number,
  numClasses: number,
  alphabet: string = DEFAULT_ALPHABET,
  blankIdx: number = 0,
  beamWidth: number = 5
): { text: string; confidence: number } {
  // Prefix encoded as comma-separated token IDs ("" = empty prefix)
  let beams = new Map<string, [number, number]>([["", [0.0, -Infinity]]]);
  const topK = Math.min(numClasses, Math.max(beamWidth * 2, 10));

  for (let t = 0; t < timesteps; t++) {
    const offset = t * numClasses;
    // Log-softmax for timestep t
    let maxLogit = -Infinity;
    for (let c = 0; c < numClasses; c++) {
      const v = logits[offset + c];
      if (v > maxLogit) maxLogit = v;
    }
    let sumExp = 0;
    const logProbs = new Float32Array(numClasses);
    for (let c = 0; c < numClasses; c++) {
      sumExp += Math.exp(logits[offset + c] - maxLogit);
    }
    const logNorm = maxLogit + Math.log(sumExp);
    const ranked: Array<[number, number]> = new Array(numClasses);
    for (let c = 0; c < numClasses; c++) {
      const lp = logits[offset + c] - logNorm;
      logProbs[c] = lp;
      ranked[c] = [c, lp];
    }
    ranked.sort((a, b) => b[1] - a[1]);
    const candidates = ranked.slice(0, topK);

    const nextBeams = new Map<string, [number, number]>();
    const updateBeam = (key: string, pbAdd: number, pnbAdd: number) => {
      const cur = nextBeams.get(key);
      if (!cur) {
        nextBeams.set(key, [pbAdd, pnbAdd]);
      } else {
        nextBeams.set(key, [logAdd(cur[0], pbAdd), logAdd(cur[1], pnbAdd)]);
      }
    };

    for (const [prefix, [pB, pNB]] of beams.entries()) {
      const pTotal = logAdd(pB, pNB);
      const lastTok = prefix ? parseInt(prefix.slice(prefix.lastIndexOf(",") + 1), 10) : -1;

      for (let k = 0; k < candidates.length; k++) {
        const [c, p] = candidates[k];
        if (c === blankIdx) {
          updateBeam(prefix, pTotal + p, -Infinity);
        } else {
          const newPrefix = prefix ? `${prefix},${c}` : `${c}`;
          if (c === lastTok) {
            updateBeam(prefix, -Infinity, pNB + p);
            updateBeam(newPrefix, -Infinity, pB + p);
          } else {
            updateBeam(newPrefix, -Infinity, pTotal + p);
          }
        }
      }
    }

    const sorted = Array.from(nextBeams.entries()).sort(
      (a, b) => logAdd(b[1][0], b[1][1]) - logAdd(a[1][0], a[1][1])
    );
    beams = new Map(sorted.slice(0, beamWidth));
  }

  let bestKey = "";
  let bestLogProb = -Infinity;
  for (const [key, [pB, pNB]] of beams.entries()) {
    const score = logAdd(pB, pNB);
    if (score > bestLogProb) {
      bestLogProb = score;
      bestKey = key;
    }
  }

  if (!bestKey) return { text: "", confidence: 0 };

  const tokenIds = bestKey.split(",").map((s) => parseInt(s, 10));
  const text = tokenIds
    .map((id) => {
      const idx = id - 1;
      return idx >= 0 && idx < alphabet.length ? alphabet[idx] : "";
    })
    .join("")
    .trim();

  const confidence = Math.min(
    1,
    Math.max(0, Math.exp(bestLogProb / Math.max(1, tokenIds.length)))
  );
  return { text, confidence: Math.round(confidence * 1000) / 1000 };
}

/**
 * Pure grayscale pixel array -> normalized Float32Array(1 * 1 * targetH * targetW) in [-1, 1].
 * Applies fast percentile contrast stretch (mirroring CLAHE) + median border right-padding.
 */
export function normalizeGrayscaleToHtrTensor(
  grayPixels: Uint8Array,
  srcW: number,
  srcH: number,
  targetH: number = 64,
  targetW: number = 256
): Float32Array {
  const out = new Float32Array(targetH * targetW);
  if (srcW <= 0 || srcH <= 0 || grayPixels.length < srcW * srcH) {
    out.fill(1.0);
    return out;
  }

  // 1. Percentile contrast stretch (1%..99%) to normalize uneven phone lighting
  const hist = new Uint32Array(256);
  const total = srcW * srcH;
  for (let i = 0; i < total; i++) hist[grayPixels[i]]++;

  const loCut = Math.floor(total * 0.01);
  const hiCut = Math.ceil(total * 0.99);
  let lo = 0;
  let hi = 255;
  let acc = 0;
  for (let v = 0; v < 256; v++) {
    acc += hist[v];
    if (acc >= loCut) {
      lo = v;
      break;
    }
  }
  acc = 0;
  for (let v = 0; v < 256; v++) {
    acc += hist[v];
    if (acc >= hiCut) {
      hi = v;
      break;
    }
  }
  const span = Math.max(1, hi - lo);

  // 2. Compute median border value for paper-matched right padding
  const borderSamples: number[] = [];
  for (let x = 0; x < srcW; x++) {
    borderSamples.push(grayPixels[x]);
    borderSamples.push(grayPixels[(srcH - 1) * srcW + x]);
  }
  for (let y = 0; y < srcH; y++) {
    borderSamples.push(grayPixels[y * srcW]);
    borderSamples.push(grayPixels[y * srcW + (srcW - 1)]);
  }
  borderSamples.sort((a, b) => a - b);
  const rawPad = borderSamples[Math.floor(borderSamples.length / 2)] ?? 240;
  const normPad = Math.min(255, Math.max(0, ((rawPad - lo) * 255) / span));
  const padFloat = normPad / 127.5 - 1.0;
  out.fill(padFloat);

  // 3. Aspect-preserving bilinear resize into [0..newW) x [0..targetH)
  const scale = targetH / srcH;
  const newW = Math.min(targetW, Math.max(1, Math.round(srcW * scale)));

  for (let y = 0; y < targetH; y++) {
    const sy = Math.min(srcH - 1, Math.floor((y / targetH) * srcH));
    const dstRow = y * targetW;
    const srcRow = sy * srcW;
    for (let x = 0; x < newW; x++) {
      const sx = Math.min(srcW - 1, Math.floor((x / newW) * srcW));
      const raw = grayPixels[srcRow + sx];
      const stretched = Math.min(255, Math.max(0, ((raw - lo) * 255) / span));
      out[dstRow + x] = stretched / 127.5 - 1.0;
    }
  }

  return out;
}

async function imageUrlToGrayscale(
  imageUrl: string
): Promise<{ gray: Uint8Array; width: number; height: number }> {
  return new Promise((resolve, reject) => {
    const img = new Image();
    img.crossOrigin = "anonymous";
    img.onload = () => {
      const width = img.naturalWidth || img.width;
      const height = img.naturalHeight || img.height;
      const canvas = document.createElement("canvas");
      canvas.width = width;
      canvas.height = height;
      const ctx = canvas.getContext("2d");
      if (!ctx) {
        reject(new Error("2D canvas context unavailable"));
        return;
      }
      ctx.drawImage(img, 0, 0, width, height);
      const { data } = ctx.getImageData(0, 0, width, height);
      const gray = new Uint8Array(width * height);
      for (let i = 0, p = 0; i < gray.length; i++, p += 4) {
        gray[i] = Math.round(0.299 * data[p] + 0.587 * data[p + 1] + 0.114 * data[p + 2]);
      }
      resolve({ gray, width, height });
    };
    img.onerror = () => reject(new Error("Failed to decode image for Edge HTR"));
    img.src = imageUrl;
  });
}

async function getOrCreateSession(): Promise<import("onnxruntime-web/wasm").InferenceSession> {
  if (_sessionPromise) return _sessionPromise;

  _sessionPromise = (async () => {
    const ort = await import("onnxruntime-web/wasm");
    _ortModule = ort;

    // Force single-threaded local WASM so offline Android WebView / PWA needs zero CDN or COOP/COEP headers
    ort.env.wasm.wasmPaths = ORT_WASM_BASE;
    ort.env.wasm.numThreads = 1;

    try {
      const metaRes = await fetch(META_URL);
      if (metaRes.ok) {
        const parsed = (await metaRes.json()) as Partial<EdgeHtrMetadata>;
        _meta = {
          alphabet: parsed.alphabet || DEFAULT_ALPHABET,
          blank_idx: parsed.blank_idx ?? 0,
          img_height: parsed.img_height ?? 64,
          img_width: parsed.img_width ?? 256,
          output_shape: parsed.output_shape,
        };
      }
    } catch {
      // Keep built-in defaults if metadata fetch fails
    }

    return ort.InferenceSession.create(MODEL_URL, {
      executionProviders: ["wasm"],
      graphOptimizationLevel: "all",
    });
  })().catch((err) => {
    _sessionPromise = null;
    throw err;
  });

  return _sessionPromise;
}

let _htrWorker: Worker | null = null;
let _htrReqId = 1;
const _htrPending = new Map<number, { resolve: (v: { text: string; confidence: number }) => void; reject: (e: Error) => void }>();

function getOrCreateHtrWorker(): Worker | null {
  if (typeof window === "undefined" || typeof Worker === "undefined") return null;
  if (_htrWorker) return _htrWorker;
  try {
    _htrWorker = new Worker(new URL("../workers/htrWorker.ts", import.meta.url), {
      type: "module",
    });
    _htrWorker.onmessage = (event: MessageEvent) => {
      const data = event.data;
      if (!data || typeof data.id !== "number") return;
      const pending = _htrPending.get(data.id);
      if (!pending) return;
      _htrPending.delete(data.id);
      if (data.type === "error") {
        pending.reject(new Error(data.error || "HTR worker error"));
      } else {
        pending.resolve({ text: data.text || "", confidence: data.confidence ?? 0 });
      }
    };
    _htrWorker.onerror = () => {
      for (const [, pending] of _htrPending) {
        pending.reject(new Error("HTR worker crashed"));
      }
      _htrPending.clear();
      _htrWorker = null;
    };
    return _htrWorker;
  } catch {
    return null;
  }
}

/**
 * Eagerly warm up the INT8 ONNX HTR session in the background (off-main-thread when Workers exist).
 */
export function preloadEdgeHtrModel(): void {
  if (typeof window === "undefined" || typeof fetch === "undefined") return;
  const worker = getOrCreateHtrWorker();
  if (worker) {
    worker.postMessage({ type: "preload", id: _htrReqId++ });
    return;
  }
  void getOrCreateSession().catch((err) => {
    console.warn("[edgeHtrService] Background preload skipped:", err);
  });
}

/**
 * Post-process raw CTC text using the compiled Rust Uganda EMLU matcher (`NativeSearch`)
 * and the East African dosing shorthand parser (`2x3`, `3x1`, `5/7`, `BD`, `TDS`, `500mg`).
 */
export async function resolveEdgeHtrText(
  rawText: string,
  confidence: number,
  latencyMs: number
): Promise<EdgeHtrResult> {
  const cleaned = rawText.trim();
  const parsedSchedule = parseEastAfricanDosage(cleaned);

  let matchedDrug: string | null = null;
  let matchScore = 0;
  let rxcui: string | undefined;

  // Query compiled Rust EMLU Jaro-Winkler matcher (JNI on Android, WASM on Web)
  if (cleaned.length >= 3) {
    try {
      // Strip dosage tokens before querying drug name lexicon
      const drugQuery = cleaned
        .replace(/\b\d+(?:\.\d+)?\s*(?:mg|mcg|g|ml|iu)\b/gi, "")
        .replace(/\b(?:1\/2|\d+)\s*[xX*]\s*\d+\b/g, "")
        .replace(/\b(?:x?\d{1,2}\/(?:7|52|12)|OD|BD|BID|TDS|TID|QID|QDS|STAT|PRN|NOCTE|MANE)\b/gi, "")
        .trim();

      if (drugQuery.length >= 3) {
        const { results } = await NativeSearch.fuzzySearch({
          query: drugQuery,
          limit: 3,
        });
        const top = results?.[0];
        if (top && top.score >= EMLU_SNAP_THRESHOLD) {
          matchedDrug = top.name;
          matchScore = Math.round(top.score * 1000) / 1000;
          rxcui = top.rxcui;
        }
      }
    } catch (err) {
      console.warn("[edgeHtrService] Rust EMLU matcher unavailable:", err);
    }
  }

  // Construct clean resolved text preserving matched EMLU drug + any parsed dosage/duration
  const resolvedParts: string[] = [];
  if (matchedDrug) {
    resolvedParts.push(matchedDrug);
    if (parsedSchedule.strength) resolvedParts.push(parsedSchedule.strength);
    if (parsedSchedule.shorthandCode) resolvedParts.push(parsedSchedule.shorthandCode);
    if (parsedSchedule.durationDays !== null) {
      resolvedParts.push(`${parsedSchedule.durationDays}/7`);
    }
  }
  const resolvedText =
    resolvedParts.length > 0 ? resolvedParts.join(" ") : cleaned;

  return {
    rawText: cleaned,
    resolvedText,
    matchedDrug,
    matchScore,
    rxcui,
    confidence,
    latencyMs: Math.round(latencyMs * 10) / 10,
    parsedSchedule,
    engine: "dawa-htr-int8-onnx",
  };
}

/**
 * Run end-to-end offline handwritten prescription recognition on an image data URI or URL.
 * Executes ONNX Runtime WASM inference inside a dedicated Web Worker (zero-copy ArrayBuffer transfer)
 * with graceful inline fallback when Web Workers are unavailable (e.g., jsdom tests).
 */
export async function recognizeWithEdgeHtr(imageUrl: string): Promise<EdgeHtrResult> {
  const t0 = typeof performance !== "undefined" ? performance.now() : Date.now();
  const { gray, width, height } = await imageUrlToGrayscale(imageUrl);

  const worker = getOrCreateHtrWorker();
  if (worker) {
    try {
      const id = _htrReqId++;
      const buffer = gray.buffer.slice(gray.byteOffset, gray.byteOffset + gray.byteLength);
      const decoded = await new Promise<{ text: string; confidence: number }>((resolve, reject) => {
        _htrPending.set(id, { resolve, reject });
        worker.postMessage({ type: "recognize", id, buffer, width, height }, [buffer]);
      });
      const elapsed = (typeof performance !== "undefined" ? performance.now() : Date.now()) - t0;
      return resolveEdgeHtrText(decoded.text, decoded.confidence, elapsed);
    } catch {
      // Fall through to inline execution if worker fails
    }
  }

  const session = await getOrCreateSession();
  const ort = _ortModule!;
  const inputData = normalizeGrayscaleToHtrTensor(
    gray,
    width,
    height,
    _meta.img_height,
    _meta.img_width
  );

  const tensor = new ort.Tensor("float32", inputData, [
    1,
    1,
    _meta.img_height,
    _meta.img_width,
  ]);
  const outputs = await session.run({ image: tensor });
  const logitsTensor = outputs.logits || Object.values(outputs)[0];
  const dims = logitsTensor.dims; // [1, T, C]
  const timesteps = dims[1];
  const numClasses = dims[2];
  const logitsData = logitsTensor.data as Float32Array;

  const { text, confidence } = decodeCtcPrefixBeamSearch(
    logitsData,
    timesteps,
    numClasses,
    _meta.alphabet,
    _meta.blank_idx,
    5
  );

  const elapsed = (typeof performance !== "undefined" ? performance.now() : Date.now()) - t0;
  return resolveEdgeHtrText(text, confidence, elapsed);
}
