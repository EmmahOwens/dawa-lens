#!/usr/bin/env python3
"""Two-phase PyTorch trainer for Dawa Lens MobileNetV3-Small--BiLSTM--CTC.

Example (Kaggle GPU):
    python3 ml/train.py \
      --rxhandbd-dir /kaggle/input/rxhandbd \
      --bd-dir /kaggle/input/doctors-handwritten-prescription-bd-dataset \
      --output-dir /kaggle/working/dawa_htr_out
"""
from __future__ import annotations

import argparse
import json
import random
import sys
import time
from pathlib import Path
from typing import Dict, List

import numpy as np
import torch
import torch.nn as nn
from torch.utils.data import DataLoader

# Ensure `ml/` is importable regardless of working directory
ML_ROOT = Path(__file__).resolve().parent
if str(ML_ROOT) not in sys.path:
    sys.path.insert(0, str(ML_ROOT))

from config import ALPHABET, ModelConfig, TrainConfig
from src.alphabet import CTCLabelConverter
from src.dataset import PrescriptionHTRDataset, build_combined_splits, make_ctc_collate_fn
from src.metrics import compute_htr_metrics
from src.model import MobileNetV3BiLSTMCTC
from src.synthetic_dosage import generate_synthetic_dosage_dataset


def seed_everything(seed: int) -> None:
    random.seed(seed)
    np.random.seed(seed)
    torch.manual_seed(seed)
    torch.cuda.manual_seed_all(seed)


@torch.no_grad()
def evaluate_loader(
    model: nn.Module,
    loader: DataLoader,
    ctc_loss: nn.CTCLoss,
    converter: CTCLabelConverter,
    device: torch.device,
) -> Dict[str, float]:
    model.eval()
    total_loss = 0.0
    steps = 0
    all_preds: List[str] = []
    all_refs: List[str] = []

    for imgs, targets, target_lengths, labels, _ in loader:
        imgs = imgs.to(device, non_blocking=True)
        targets = targets.to(device, non_blocking=True)
        target_lengths = target_lengths.to(device, non_blocking=True)

        logits = model(imgs)  # (B, T, C)
        log_probs = logits.log_softmax(dim=-1).permute(1, 0, 2)  # (T, B, C)
        input_lengths = torch.full(
            (imgs.size(0),), log_probs.size(0), dtype=torch.long, device=device
        )
        loss = ctc_loss(log_probs, targets, input_lengths, target_lengths)
        if torch.isfinite(loss):
            total_loss += float(loss.item())
            steps += 1

        preds = converter.decode_logits_greedy(logits.cpu().numpy())
        all_preds.extend(preds)
        all_refs.extend(labels)

    metrics = compute_htr_metrics(all_preds, all_refs)
    metrics["loss"] = total_loss / max(1, steps)
    return metrics


def train_one_epoch(
    model: nn.Module,
    loader: DataLoader,
    optimizer: torch.optim.Optimizer,
    ctc_loss: nn.CTCLoss,
    device: torch.device,
    grad_clip: float,
    scaler: torch.cuda.amp.GradScaler,
    use_amp: bool,
) -> float:
    model.train()
    total_loss = 0.0
    steps = 0

    for imgs, targets, target_lengths, _, _ in loader:
        imgs = imgs.to(device, non_blocking=True)
        targets = targets.to(device, non_blocking=True)
        target_lengths = target_lengths.to(device, non_blocking=True)

        optimizer.zero_grad(set_to_none=True)
        with torch.amp.autocast(device_type=device.type, enabled=use_amp):
            logits = model(imgs)  # (B, T, C)
            # Compute CTC in FP32 for numerical stability
            log_probs = logits.float().log_softmax(dim=-1).permute(1, 0, 2)
            input_lengths = torch.full(
                (imgs.size(0),), log_probs.size(0), dtype=torch.long, device=device
            )
            loss = ctc_loss(log_probs, targets, input_lengths, target_lengths)

        if not torch.isfinite(loss):
            continue

        scaler.scale(loss).backward()
        scaler.unscale_(optimizer)
        nn.utils.clip_grad_norm_(model.parameters(), grad_clip)
        scaler.step(optimizer)
        scaler.update()

        total_loss += float(loss.item())
        steps += 1

    return total_loss / max(1, steps)


def parse_args() -> argparse.Namespace:
    p = argparse.ArgumentParser(description="Train Dawa Lens MobileNetV3-Small--BiLSTM--CTC HTR model.")
    p.add_argument("--rxhandbd-dir", type=Path, default=None, help="Path to RxHandBD dataset folder")
    p.add_argument("--bd-dir", type=Path, default=None, help="Path to Doctor's Handwritten Prescription BD folder")
    p.add_argument(
        "--synthetic-dosage-count",
        type=int,
        default=1800,
        help="Synthetic East African dosing shorthand images (2x3, 3x1, 5/7, BD, TDS, 500mg) to mix into train/val (0 to disable)",
    )
    p.add_argument("--output-dir", type=Path, default=Path("ml/checkpoints"), help="Checkpoint and log directory")
    p.add_argument("--batch-size", type=int, default=TrainConfig.batch_size)
    p.add_argument("--warmup-epochs", type=int, default=TrainConfig.warmup_epochs)
    p.add_argument("--finetune-epochs", type=int, default=TrainConfig.finetune_epochs)
    p.add_argument("--patience", type=int, default=TrainConfig.early_stop_patience)
    p.add_argument("--num-workers", type=int, default=TrainConfig.num_workers)
    p.add_argument("--no-pretrained", action="store_true", help="Disable ImageNet MobileNetV3 initialization")
    p.add_argument("--seed", type=int, default=TrainConfig.seed)
    return p.parse_args()


def main() -> None:
    args = parse_args()
    seed_everything(args.seed)
    args.output_dir.mkdir(parents=True, exist_ok=True)

    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    use_amp = device.type == "cuda"
    print(f"[Dawa HTR] Device: {device} | AMP: {use_amp}")

    converter = CTCLabelConverter(ALPHABET)
    synthetic_dir = None
    if args.synthetic_dosage_count > 0:
        synthetic_dir, n_syn_tr, n_syn_val = generate_synthetic_dosage_dataset(
            output_dir=args.output_dir / "synthetic_dosage",
            total_count=args.synthetic_dosage_count,
            seed=args.seed,
            custom_fonts_dir=ML_ROOT / "fonts",
        )
        print(f"[Synthetic Dosage] Generated {n_syn_tr} train + {n_syn_val} val East African shorthand crops")

    train_recs, val_recs, test_recs = build_combined_splits(
        rxhandbd_dir=args.rxhandbd_dir,
        bd_dir=args.bd_dir,
        synthetic_dosage_dir=synthetic_dir,
        seed=args.seed,
        converter=converter,
    )
    print(
        f"[Dataset] Train: {len(train_recs)} | Val: {len(val_recs)} | Test: {len(test_recs)}"
    )

    # Save manifest of splits for exact reproducibility during evaluation
    splits_manifest = {
        "train": [{"path": str(r.image_path), "label": r.label, "source": r.source} for r in train_recs],
        "val": [{"path": str(r.image_path), "label": r.label, "source": r.source} for r in val_recs],
        "test": [{"path": str(r.image_path), "label": r.label, "source": r.source} for r in test_recs],
    }
    (args.output_dir / "splits_manifest.json").write_text(
        json.dumps(splits_manifest, indent=2), encoding="utf-8"
    )

    mcfg = ModelConfig(pretrained_backbone=not args.no_pretrained)
    collate_fn = make_ctc_collate_fn(converter)

    train_loader = DataLoader(
        PrescriptionHTRDataset(train_recs, mcfg.img_height, mcfg.img_width, augment=True),
        batch_size=args.batch_size,
        shuffle=True,
        num_workers=args.num_workers,
        pin_memory=(device.type == "cuda"),
        collate_fn=collate_fn,
    )
    val_loader = DataLoader(
        PrescriptionHTRDataset(val_recs, mcfg.img_height, mcfg.img_width, augment=False),
        batch_size=args.batch_size,
        shuffle=False,
        num_workers=args.num_workers,
        pin_memory=(device.type == "cuda"),
        collate_fn=collate_fn,
    )

    model = MobileNetV3BiLSTMCTC(
        num_classes=converter.num_classes,
        rnn_hidden=mcfg.rnn_hidden,
        rnn_layers=mcfg.rnn_layers,
        rnn_dropout=mcfg.rnn_dropout,
        pretrained=mcfg.pretrained_backbone,
    ).to(device)

    total_params = sum(p.numel() for p in model.parameters())
    print(f"[Model] MobileNetV3-Small--BiLSTM--CTC | Parameters: {total_params:,}")

    ctc_loss = nn.CTCLoss(blank=converter.blank_idx, zero_infinity=True)
    scaler = torch.amp.GradScaler(enabled=use_amp)

    best_cer = float("inf")
    stale_epochs = 0
    history: List[Dict[str, float]] = []
    ckpt_path = args.output_dir / "best_dawa_htr.pt"

    def save_checkpoint(epoch_idx: int, phase_name: str, val_m: Dict[str, float]) -> None:
        torch.save(
            {
                "epoch": epoch_idx,
                "phase": phase_name,
                "alphabet": ALPHABET,
                "model_config": mcfg.__dict__,
                "val_metrics": val_m,
                "state_dict": model.state_dict(),
            },
            ckpt_path,
        )

    # ---- Phase 1: Warmup (freeze early MobileNetV3 blocks) ----
    if args.warmup_epochs > 0:
        print(f"\n=== Phase 1: Warmup ({args.warmup_epochs} epochs) ===")
        model.freeze_early_backbone(freeze_until_block=6)
        opt_warmup = torch.optim.AdamW(
            [p for p in model.parameters() if p.requires_grad],
            lr=TrainConfig.warmup_lr,
            weight_decay=TrainConfig.weight_decay,
        )
        for ep in range(1, args.warmup_epochs + 1):
            t0 = time.time()
            tr_loss = train_one_epoch(
                model, train_loader, opt_warmup, ctc_loss, device, TrainConfig.grad_clip, scaler, use_amp
            )
            val_m = evaluate_loader(model, val_loader, ctc_loss, converter, device)
            dt = time.time() - t0
            print(
                f"Warmup {ep:02d}/{args.warmup_epochs} | train_loss={tr_loss:.4f} | "
                f"val_loss={val_m['loss']:.4f} | val_CER={val_m['cer']*100:.2f}% | "
                f"val_Exact={val_m['exact_match']*100:.2f}% | {dt:.1f}s"
            )
            history.append({"phase": 1, "epoch": ep, "train_loss": tr_loss, **val_m})
            if val_m["cer"] < best_cer:
                best_cer = val_m["cer"]
                save_checkpoint(ep, "warmup", val_m)

    # ---- Phase 2: Full Fine-Tuning ----
    print(f"\n=== Phase 2: Full Fine-Tuning (up to {args.finetune_epochs} epochs) ===")
    model.unfreeze_all()
    opt_ft = torch.optim.AdamW(
        [
            {"params": model.cnn.parameters(), "lr": TrainConfig.backbone_lr},
            {"params": list(model.rnn.parameters()) + list(model.head.parameters()), "lr": TrainConfig.head_lr},
        ],
        weight_decay=TrainConfig.weight_decay,
    )
    scheduler = torch.optim.lr_scheduler.CosineAnnealingLR(
        opt_ft, T_max=max(1, args.finetune_epochs), eta_min=1e-5
    )

    for ep in range(1, args.finetune_epochs + 1):
        t0 = time.time()
        tr_loss = train_one_epoch(
            model, train_loader, opt_ft, ctc_loss, device, TrainConfig.grad_clip, scaler, use_amp
        )
        scheduler.step()
        val_m = evaluate_loader(model, val_loader, ctc_loss, converter, device)
        dt = time.time() - t0
        improved = val_m["cer"] < best_cer
        marker = " *BEST*" if improved else ""
        print(
            f"Epoch {ep:02d}/{args.finetune_epochs} | train_loss={tr_loss:.4f} | "
            f"val_loss={val_m['loss']:.4f} | val_CER={val_m['cer']*100:.2f}% | "
            f"val_WER={val_m['wer']*100:.2f}% | val_Exact={val_m['exact_match']*100:.2f}% | "
            f"{dt:.1f}s{marker}"
        )
        history.append({"phase": 2, "epoch": ep, "train_loss": tr_loss, **val_m})

        if improved:
            best_cer = val_m["cer"]
            stale_epochs = 0
            save_checkpoint(ep, "finetune", val_m)
        else:
            stale_epochs += 1
            if stale_epochs >= args.patience:
                print(f"[Early Stop] No validation CER improvement for {args.patience} epochs.")
                break

    (args.output_dir / "train_history.json").write_text(
        json.dumps(history, indent=2), encoding="utf-8"
    )
    print(f"\n[Done] Best Val CER: {best_cer*100:.2f}% | Saved checkpoint: {ckpt_path}")


if __name__ == "__main__":
    main()
