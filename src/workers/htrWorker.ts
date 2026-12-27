/// <reference lib="webworker" />
/**
 * Off-main-thread ONNX Runtime Web Worker for Dawa Lens Edge HTR.
 * Keeps model loading, tensor normalization, WASM inference, and CTC prefix beam search
 * completely off the browser UI thread.
 */

const DEFAULT_ALPHABET =
  "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789 -./+%()";
const MODEL_URL = "/models/dawa_htr_int8.onnx";
const META_URL = "/models/dawa_htr_meta.json";
const ORT_WASM_BASE = "/ort/";

interface Meta {
  alphabet: string;
  blank_idx: number;
  img_height: number;
  img_width: number;
}

let ortModule: typeof import("onnxruntime-web/wasm") | null = null;
let sessionPromise: Promise<import("onnxruntime-web/wasm").InferenceSession> | null = null;
let meta: Meta = {
  alphabet: DEFAULT_ALPHABET,
  blank_idx: 0,
  img_height: 64,
  img_width: 256,
};

function logAddExp(a: number, b: number): number {
  if (a === -Infinity) return b;
  if (b === -Infinity) return a;
  return a > b ? a + Math.log1p(Math.exp(b - a)) : b + Math.log1p(Math.exp(a - b));
}

function logSoftmaxRow(row: Float32Array, offset: number, length: number): Float32Array {
  let maxVal = -Infinity;
  for (let i = 0; i < length; i++) {
    const v = row[offset + i];
    if (v > maxVal) maxVal = v;
  }
  let sum = 0;
  for (let i = 0; i < length; i++) {
    sum += Math.exp(row[offset + i] - maxVal);
  }
  const logSum = maxVal + Math.log(sum);
  const out = new Float32Array(length);
  for (let i = 0; i < length; i++) {
    out[i] = row[offset + i] - logSum;
  }
  return out;
}

function decodeCtcPrefixBeamSearch(
  logits: Float32Array,
  timesteps: number,
  numClasses: number,
  alphabet: string,
  blankIdx: number,
  beamWidth = 5
): { text: string; confidence: number } {
  let beams = new Map<string, { pb: number; pnb: number }>([
    ["", { pb: 0, pnb: -Infinity }],
  ]);

  for (let t = 0; t < timesteps; t++) {
    const logProbs = logSoftmaxRow(logits, t * numClasses, numClasses);
    const next = new Map<string, { pb: number; pnb: number }>();

    const topIndices: number[] = [];
    for (let c = 0; c < numClasses; c++) topIndices.push(c);
    topIndices.sort((a, b) => logProbs[b] - logProbs[a]);
    const candidates = topIndices.slice(0, Math.min(numClasses, 10));

    for (const [prefix, { pb, pnb }] of beams.entries()) {
      const pTotal = logAddExp(pb, pnb);
      for (const c of candidates) {
        const lp = logProbs[c];
        if (c === blankIdx) {
          const cur = next.get(prefix) || { pb: -Infinity, pnb: -Infinity };
          cur.pb = logAddExp(cur.pb, pTotal + lp);
          next.set(prefix, cur);
          continue;
        }
        const charIdx = blankIdx === 0 ? c - 1 : c;
        if (charIdx < 0 || charIdx >= alphabet.length) continue;
        const ch = alphabet[charIdx];
        const nextPrefix = prefix + ch;
        const lastCh = prefix.length > 0 ? prefix[prefix.length - 1] : null;
        if (ch === lastCh) {
          const curSame = next.get(prefix) || { pb: -Infinity, pnb: -Infinity };
          curSame.pnb = logAddExp(curSame.pnb, pnb + lp);
          next.set(prefix, curSame);

          const curExt = next.get(nextPrefix) || { pb: -Infinity, pnb: -Infinity };
          curExt.pnb = logAddExp(curExt.pnb, pb + lp);
          next.set(nextPrefix, curExt);
        } else {
          const curExt = next.get(nextPrefix) || { pb: -Infinity, pnb: -Infinity };
          curExt.pnb = logAddExp(curExt.pnb, pTotal + lp);
          next.set(nextPrefix, curExt);
        }
      }
    }

    const sorted = Array.from(next.entries()).sort(
      (a, b) => logAddExp(b[1].pb, b[1].pnb) - logAddExp(a[1].pb, a[1].pnb)
    );
    beams = new Map(sorted.slice(0, beamWidth));
  }

  let bestText = "";
  let bestLogProb = -Infinity;
  for (const [prefix, { pb, pnb }] of beams.entries()) {
    const score = logAddExp(pb, pnb);
    if (score > bestLogProb) {
      bestLogProb = score;
      bestText = prefix;
    }
  }
  const conf = Math.max(0, Math.min(1, Math.exp(bestLogProb / Math.max(1, bestText.length + 1))));
  return { text: bestText.trim(), confidence: conf };
}

function normalizeBilinear(
  gray: Uint8Array,
  srcW: number,
  srcH: number,
  targetH: number,
  targetW: number
): Float32Array {
  const out = new Float32Array(targetH * targetW);
  const total = srcW * srcH;
  if (srcW <= 0 || srcH <= 0 || gray.length < total) {
    out.fill(1.0);
    return out;
  }

  const hist = new Int32Array(256);
  for (let i = 0; i < total; i++) hist[gray[i]]++;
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
  out.fill(1.0);

  const scale = targetH / srcH;
  const newW = Math.max(1, Math.min(targetW, Math.round(srcW * scale)));
  const xRatio = newW > 1 ? (srcW - 1) / (newW - 1) : 0;
  const yRatio = targetH > 1 ? (srcH - 1) / (targetH - 1) : 0;

  for (let y = 0; y < targetH; y++) {
    const fy = y * yRatio;
    const y0 = Math.min(srcH - 1, Math.floor(fy));
    const y1 = Math.min(srcH - 1, y0 + 1);
    const dy = fy - y0;
    const dstRow = y * targetW;
    const row0 = y0 * srcW;
    const row1 = y1 * srcW;
    for (let x = 0; x < newW; x++) {
      const fx = x * xRatio;
      const x0 = Math.min(srcW - 1, Math.floor(fx));
      const x1 = Math.min(srcW - 1, x0 + 1);
      const dx = fx - x0;
      const p00 = gray[row0 + x0];
      const p10 = gray[row0 + x1];
      const p01 = gray[row1 + x0];
      const p11 = gray[row1 + x1];
      const raw = p00 + (p10 - p00) * dx + ((p01 + (p11 - p01) * dx) - (p00 + (p10 - p00) * dx)) * dy;
      const stretched = Math.max(0, Math.min(255, ((raw - lo) * 255) / span));
      out[dstRow + x] = stretched / 127.5 - 1.0;
    }
  }
  return out;
}

async function ensureSession() {
  if (sessionPromise) return sessionPromise;
  sessionPromise = (async () => {
    const ort = await import("onnxruntime-web/wasm");
    ortModule = ort;
    ort.env.wasm.wasmPaths = ORT_WASM_BASE;
    ort.env.wasm.simd = true;
    ort.env.wasm.numThreads = 1;
    try {
      const res = await fetch(META_URL);
      if (res.ok) {
        const parsed = (await res.json()) as Partial<Meta>;
        meta = {
          alphabet: parsed.alphabet || DEFAULT_ALPHABET,
          blank_idx: parsed.blank_idx ?? 0,
          img_height: parsed.img_height ?? 64,
          img_width: parsed.img_width ?? 256,
        };
      }
    } catch {
      // Keep built-in metadata defaults
    }
    return ort.InferenceSession.create(MODEL_URL, {
      executionProviders: ["wasm"],
      graphOptimizationLevel: "all",
    });
  })().catch((err) => {
    sessionPromise = null;
    throw err;
  });
  return sessionPromise;
}

self.onmessage = async (event: MessageEvent) => {
  const msg = event.data;
  if (!msg) return;

  if (msg.type === "preload") {
    try {
      await ensureSession();
      self.postMessage({ type: "preloaded", id: msg.id });
    } catch (err) {
      self.postMessage({ type: "error", id: msg.id, error: String(err) });
    }
    return;
  }

  if (msg.type === "recognize") {
    try {
      const session = await ensureSession();
      const ort = ortModule!;
      const gray = new Uint8Array(msg.buffer);
      const inputData = normalizeBilinear(
        gray,
        msg.width,
        msg.height,
        meta.img_height,
        meta.img_width
      );
      const tensor = new ort.Tensor("float32", inputData, [1, 1, meta.img_height, meta.img_width]);
      const outputs = await session.run({ image: tensor });
      const logitsTensor = outputs.logits || Object.values(outputs)[0];
      const dims = logitsTensor.dims;
      const decoded = decodeCtcPrefixBeamSearch(
        logitsTensor.data as Float32Array,
        dims[1],
        dims[2],
        meta.alphabet,
        meta.blank_idx,
        5
      );
      self.postMessage({ type: "result", id: msg.id, ...decoded });
    } catch (err) {
      self.postMessage({ type: "error", id: msg.id, error: String(err) });
    }
  }
};
