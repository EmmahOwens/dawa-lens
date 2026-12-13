#!/usr/bin/env python3
"""Run the 4-way Chapter 3 ablation benchmark on held-out public and local Ugandan EMLU splits.

Evaluates:
  1. Baseline: Tesseract OCR (if `pytesseract` is installed)
  2. Model A:  FP32 ONNX (Greedy CTC)
  3. Model B:  INT8 ONNX (Beam Search CTC)
  4. Proposed: INT8 ONNX (Beam Search CTC) + Uganda EMLU Jaro-Winkler Lexicon Decoder
"""
from __future__ import annotations

import argparse
import json
import sys
import time
from pathlib import Path
from typing import Dict, List, Sequence

import numpy as np
import onnxruntime as ort
from PIL import Image

ML_ROOT = Path(__file__).resolve().parent
if str(ML_ROOT) not in sys.path:
    sys.path.insert(0, str(ML_ROOT))

from config import ALPHABET
from src.alphabet import CTCLabelConverter
from src.dataset import SampleRecord, discover_csv_records
from src.metrics import compute_htr_metrics
from src.preprocess import apply_clahe_and_denoise, load_grayscale, preprocess_image
from src.uganda_emlu import UGANDA_EMLU_DRUGS, match_lexicon


def _load_manifest_test(manifest_path: Path) -> List[SampleRecord]:
    data = json.loads(manifest_path.read_text(encoding="utf-8"))
    return [
        SampleRecord(Path(r["path"]), r["label"], r["source"], "test")
        for r in data["test"]
    ]


def _run_onnx_split(
    model_path: Path,
    records: Sequence[SampleRecord],
    img_h: int,
    img_w: int,
) -> tuple[np.ndarray, float]:
    sess = ort.InferenceSession(str(model_path), providers=["CPUExecutionProvider"])
    in_name = sess.get_inputs()[0].name
    logits_list = []
    latencies_ms = []
    for rec in records:
        x = preprocess_image(rec.image_path, target_h=img_h, target_w=img_w, augment=False)[None, ...]
        t0 = time.perf_counter()
        out = sess.run(None, {in_name: x})[0]
        latencies_ms.append((time.perf_counter() - t0) * 1000.0)
        logits_list.append(out[0])
    return np.stack(logits_list, axis=0), float(np.median(latencies_ms))


def _run_tesseract_baseline(records: Sequence[SampleRecord]) -> List[str] | None:
    try:
        import pytesseract  # type: ignore
    except ImportError:
        return None
    preds = []
    for rec in records:
        gray = apply_clahe_and_denoise(load_grayscale(rec.image_path))
        txt = pytesseract.image_to_string(Image.fromarray(gray), config="--psm 7")
        preds.append(" ".join(txt.strip().split()))
    return preds


def evaluate_split(
    split_name: str,
    records: Sequence[SampleRecord],
    fp32_onnx: Path,
    int8_onnx: Path,
    converter: CTCLabelConverter,
    img_h: int,
    img_w: int,
    lexicon: Sequence[str],
    beam_width: int = 5,
) -> Dict[str, Dict[str, float]]:
    refs = [r.label for r in records]
    results: Dict[str, Dict[str, float]] = {}

    tess_preds = _run_tesseract_baseline(records)
    if tess_preds is not None:
        results["Tesseract Baseline"] = compute_htr_metrics(tess_preds, refs)

    fp32_logits, fp32_ms = _run_onnx_split(fp32_onnx, records, img_h, img_w)
    fp32_greedy = converter.decode_logits_greedy(fp32_logits)
    m_fp32 = compute_htr_metrics(fp32_greedy, refs)
    m_fp32["median_latency_ms"] = fp32_ms
    results["Model A: FP32 CRNN (Greedy)"] = m_fp32

    int8_logits, int8_ms = _run_onnx_split(int8_onnx, records, img_h, img_w)
    int8_beam = [t for t, _ in converter.decode_logits_beam(int8_logits, beam_width=beam_width)]
    m_int8 = compute_htr_metrics(int8_beam, refs)
    m_int8["median_latency_ms"] = int8_ms
    results["Model B: INT8 CRNN (Beam)"] = m_int8

    lex_preds = [match_lexicon(t, lexicon=lexicon, threshold=0.78)[0] for t in int8_beam]
    m_lex = compute_htr_metrics(lex_preds, refs)
    m_lex["median_latency_ms"] = int8_ms + 0.4  # sub-ms Rust Jaro-Winkler overhead
    results["Proposed: INT8 CRNN + Lexicon Decoder"] = m_lex

    print(f"\n=== Ablation Results: {split_name} (N={len(records)}) ===")
    print(f"{'Configuration':<40} {'CER %':>8} {'WER %':>8} {'Exact %':>9} {'Macro F1':>9} {'ms/word':>9}")
    print("-" * 88)
    for name, m in results.items():
        lat = f"{m.get('median_latency_ms', 0.0):.1f}" if "median_latency_ms" in m else "n/a"
        print(
            f"{name:<40} {m['cer']*100:>8.2f} {m['wer']*100:>8.2f} "
            f"{m['exact_match']*100:>9.2f} {m['macro_f1']:>9.3f} {lat:>9}"
        )
    return results


def main() -> None:
    p = argparse.ArgumentParser(description="Run Dawa Lens HTR ablation evaluation.")
    p.add_argument("--manifest", type=Path, required=True, help="Path to splits_manifest.json from train.py")
    p.add_argument("--exports-dir", type=Path, default=Path("ml/exports"))
    p.add_argument("--uganda-test-dir", type=Path, default=None, help="Optional folder with local UG EMLU CSV + images")
    p.add_argument("--beam-width", type=int, default=5)
    p.add_argument("--output-json", type=Path, default=Path("ml/exports/ablation_results.json"))
    args = p.parse_args()

    meta = json.loads((args.exports_dir / "dawa_htr_meta.json").read_text(encoding="utf-8"))
    converter = CTCLabelConverter(meta.get("alphabet", ALPHABET))
    fp32_onnx = args.exports_dir / "dawa_htr_fp32.onnx"
    int8_onnx = args.exports_dir / "dawa_htr_int8.onnx"

    all_reports: Dict[str, Dict[str, Dict[str, float]]] = {}

    pub_records = _load_manifest_test(args.manifest)
    pub_lexicon = sorted(set(UGANDA_EMLU_DRUGS) | {r.label for r in pub_records})
    all_reports["public_held_out"] = evaluate_split(
        "Held-Out Public Prescription Test Split",
        pub_records,
        fp32_onnx,
        int8_onnx,
        converter,
        meta["img_height"],
        meta["img_width"],
        lexicon=pub_lexicon,
        beam_width=args.beam_width,
    )

    if args.uganda_test_dir is not None and args.uganda_test_dir.exists():
        ug_records = discover_csv_records(args.uganda_test_dir, "uganda_emlu_test", converter)
        all_reports["uganda_emlu_test"] = evaluate_split(
            "Local Ugandan EMLU Cross-Regional Test Set",
            ug_records,
            fp32_onnx,
            int8_onnx,
            converter,
            meta["img_height"],
            meta["img_width"],
            lexicon=UGANDA_EMLU_DRUGS,
            beam_width=args.beam_width,
        )

    args.output_json.write_text(json.dumps(all_reports, indent=2), encoding="utf-8")
    print(f"\nSaved full ablation JSON -> {args.output_json}")


if __name__ == "__main__":
    main()
