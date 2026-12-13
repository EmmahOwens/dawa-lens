import { describe, it, expect, vi, beforeEach } from "vitest";
import {
  decodeCtcGreedy,
  decodeCtcPrefixBeamSearch,
  normalizeGrayscaleToHtrTensor,
  resolveEdgeHtrText,
} from "./edgeHtrService";
import { NativeSearch } from "@/plugins/nativeSearch";

vi.mock("@/plugins/nativeSearch", () => ({
  NativeSearch: {
    fuzzySearch: vi.fn(),
    isAvailable: vi.fn().mockResolvedValue({ available: true }),
  },
}));

const ALPHABET =
  "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789 -./+%()";

describe("edgeHtrService pure decoding, preprocessing, and Rust EMLU bridge", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it("decodes CTC greedy and prefix beam search identically on sharp logits", () => {
    const target = "Napa";
    const C = ALPHABET.length + 1;
    const T = 12;
    const logits = new Float32Array(T * C).fill(-10.0);
    // Default blank (0) dominant
    for (let t = 0; t < T; t++) logits[t * C] = 5.0;

    const positions = [1, 3, 6, 9];
    for (let i = 0; i < target.length; i++) {
      const tokId = ALPHABET.indexOf(target[i]) + 1;
      const t = positions[i];
      logits[t * C] = -10.0;
      logits[t * C + tokId] = 8.0;
    }

    expect(decodeCtcGreedy(logits, T, C, ALPHABET, 0)).toBe("Napa");
    const beam = decodeCtcPrefixBeamSearch(logits, T, C, ALPHABET, 0, 5);
    expect(beam.text).toBe("Napa");
    expect(beam.confidence).toBeGreaterThan(0.9);
  });

  it("normalizes grayscale image to 64x256 Float32 tensor in [-1, 1]", () => {
    const srcW = 120;
    const srcH = 40;
    const gray = new Uint8Array(srcW * srcH).fill(230);
    // Draw a dark stroke band
    for (let i = 400; i < 600; i++) gray[i] = 20;

    const tensor = normalizeGrayscaleToHtrTensor(gray, srcW, srcH, 64, 256);
    expect(tensor.length).toBe(64 * 256);
    let minV = Infinity;
    let maxV = -Infinity;
    for (let i = 0; i < tensor.length; i++) {
      if (tensor[i] < minV) minV = tensor[i];
      if (tensor[i] > maxV) maxV = tensor[i];
    }
    expect(minV).toBeGreaterThanOrEqual(-1.001);
    expect(maxV).toBeLessThanOrEqual(1.001);
  });

  it("snaps noisy handwritten text via Rust NativeSearch and parses East African shorthand", async () => {
    vi.mocked(NativeSearch.fuzzySearch).mockResolvedValueOnce({
      results: [{ name: "Ciprofloxacin", score: 0.91, rxcui: "2551" }],
    });

    const result = await resolveEdgeHtrText("Ciproflaxcn 500mg 2x3 5/7", 0.87, 6.1);
    expect(NativeSearch.fuzzySearch).toHaveBeenCalledWith({
      query: "Ciproflaxcn",
      limit: 3,
    });
    expect(result.matchedDrug).toBe("Ciprofloxacin");
    expect(result.matchScore).toBe(0.91);
    expect(result.rxcui).toBe("2551");
    expect(result.resolvedText).toBe("Ciprofloxacin 500mg 2x3 5/7");
    expect(result.parsedSchedule.doseQty).toBe(2);
    expect(result.parsedSchedule.timesPerDay).toBe(3);
    expect(result.parsedSchedule.durationDays).toBe(5);
    expect(result.engine).toBe("dawa-htr-int8-onnx");
  });
});
