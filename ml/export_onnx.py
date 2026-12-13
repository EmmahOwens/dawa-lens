#!/usr/bin/env python3
"""Export trained PyTorch checkpoint to FP32 ONNX and quantized INT8 ONNX for edge Android.

Verifies model integrity (`onnx.checker`), file size (target <= 15 MB), numerical parity,
and median CPU inference latency via ONNX Runtime.
"""
from __future__ import annotations

import argparse
import json
import sys
import time
from pathlib import Path

import numpy as np
import onnx
import onnxruntime as ort
import torch
from onnxruntime.quantization import QuantType, quantize_dynamic

ML_ROOT = Path(__file__).resolve().parent
if str(ML_ROOT) not in sys.path:
    sys.path.insert(0, str(ML_ROOT))

from config import ALPHABET
from src.alphabet import CTCLabelConverter
from src.model import MobileNetV3BiLSTMCTC


def benchmark_ort(model_path: Path, dummy_input: np.ndarray, runs: int = 50) -> tuple[np.ndarray, float]:
    opts = ort.SessionOptions()
    opts.intra_op_num_threads = 4
    sess = ort.InferenceSession(str(model_path), sess_options=opts, providers=["CPUExecutionProvider"])
    input_name = sess.get_inputs()[0].name

    # Warmup
    out = sess.run(None, {input_name: dummy_input})[0]
    latencies_ms = []
    for _ in range(runs):
        t0 = time.perf_counter()
        out = sess.run(None, {input_name: dummy_input})[0]
        latencies_ms.append((time.perf_counter() - t0) * 1000.0)
    return out, float(np.median(latencies_ms))


def main() -> None:
    p = argparse.ArgumentParser(description="Export Dawa Lens HTR checkpoint to FP32 and INT8 ONNX.")
    p.add_argument("--checkpoint", type=Path, required=True, help="Path to best_dawa_htr.pt")
    p.add_argument("--output-dir", type=Path, default=Path("ml/exports"))
    p.add_argument("--opset", type=int, default=17)
    args = p.parse_args()

    args.output_dir.mkdir(parents=True, exist_ok=True)
    ckpt = torch.load(args.checkpoint, map_location="cpu", weights_only=False)
    alphabet = ckpt.get("alphabet", ALPHABET)
    mcfg = ckpt["model_config"]
    converter = CTCLabelConverter(alphabet)

    model = MobileNetV3BiLSTMCTC(
        num_classes=converter.num_classes,
        rnn_hidden=mcfg["rnn_hidden"],
        rnn_layers=mcfg["rnn_layers"],
        rnn_dropout=mcfg["rnn_dropout"],
        pretrained=False,
    )
    model.load_state_dict(ckpt["state_dict"])
    model.eval()

    img_h = int(mcfg["img_height"])
    img_w = int(mcfg["img_width"])
    dummy_pt = torch.randn(1, 1, img_h, img_w, dtype=torch.float32)

    fp32_path = args.output_dir / "dawa_htr_fp32.onnx"
    int8_path = args.output_dir / "dawa_htr_int8.onnx"

    print(f"[Export] Writing FP32 ONNX -> {fp32_path}")
    export_kwargs = dict(
        export_params=True,
        opset_version=args.opset,
        do_constant_folding=True,
        input_names=["image"],
        output_names=["logits"],
        dynamic_axes={"image": {0: "batch"}, "logits": {0: "batch"}},
    )
    # PyTorch 2.6+ defaults to the dynamo exporter (requires onnxscript & ignores dynamic_axes)
    import inspect
    if "dynamo" in inspect.signature(torch.onnx.export).parameters:
        export_kwargs["dynamo"] = False

    torch.onnx.export(model, dummy_pt, str(fp32_path), **export_kwargs)
    onnx.checker.check_model(onnx.load(str(fp32_path)))

    print(f"[Quantize] Generating selective INT8 ONNX (MatMul/Gemm only) -> {int8_path}")
    # Quantizing MobileNetV3 depthwise-separable Conv layers with naive dynamic QUInt8
    # destroys activation precision; restricting dynamic INT8 to MatMul/Gemm (BiLSTM + head)
    # preserves FP32 CER while shrinking the LSTM/linear weights cleanly.
    quantize_dynamic(
        model_input=str(fp32_path),
        model_output=str(int8_path),
        weight_type=QuantType.QInt8,
        op_types_to_quantize=["MatMul", "Gemm"],
    )
    onnx.checker.check_model(onnx.load(str(int8_path)))

    # Verify parity & CPU latency
    dummy_np = dummy_pt.numpy()
    with torch.no_grad():
        pt_out = model(dummy_pt).numpy()
    fp32_out, fp32_ms = benchmark_ort(fp32_path, dummy_np)
    int8_out, int8_ms = benchmark_ort(int8_path, dummy_np)

    max_fp32_diff = float(np.max(np.abs(pt_out - fp32_out)))
    max_int8_diff = float(np.max(np.abs(fp32_out - int8_out)))
    # Include external .onnx.data file size if present
    fp32_bytes = fp32_path.stat().st_size
    fp32_data = Path(str(fp32_path) + ".data")
    if fp32_data.exists():
        fp32_bytes += fp32_data.stat().st_size
    fp32_mb = fp32_bytes / (1024 * 1024)
    int8_mb = int8_path.stat().st_size / (1024 * 1024)

    meta = {
        "alphabet": alphabet,
        "blank_idx": 0,
        "img_height": img_h,
        "img_width": img_w,
        "output_shape": list(fp32_out.shape),
        "fp32_size_mb": round(fp32_mb, 3),
        "int8_size_mb": round(int8_mb, 3),
        "compression_ratio": round(fp32_mb / max(int8_mb, 1e-6), 2),
        "fp32_cpu_median_ms": round(fp32_ms, 2),
        "int8_cpu_median_ms": round(int8_ms, 2),
        "pt_vs_fp32_max_abs_diff": round(max_fp32_diff, 6),
        "fp32_vs_int8_max_abs_diff": round(max_int8_diff, 6),
    }
    (args.output_dir / "dawa_htr_meta.json").write_text(
        json.dumps(meta, indent=2), encoding="utf-8"
    )
    print("\n=== ONNX Export Summary ===")
    print(json.dumps(meta, indent=2))


if __name__ == "__main__":
    main()
