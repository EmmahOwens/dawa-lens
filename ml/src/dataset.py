"""Auto-discovering dataset loader for RxHandBD, Doctor's Handwritten Prescription BD,
and local Ugandan EMLU handwritten test sets.

Handles nested Kaggle/Mendeley folders (including curly-apostrophe folder names) and
automatically resolves CSV image/label columns while preferring handwritten surface
text (`MEDICINE_NAME` / `label` / `text`) over `GENERIC_NAME`.
"""
from __future__ import annotations

import csv
import random
from dataclasses import dataclass
from pathlib import Path
from typing import Dict, List, Optional, Sequence, Tuple

import numpy as np

from src.alphabet import CTCLabelConverter
from src.preprocess import preprocess_image

IMAGE_EXTENSIONS = {".png", ".jpg", ".jpeg", ".bmp", ".webp", ".tif", ".tiff"}

# Ordered by priority: handwritten image text first, never GENERIC_NAME when MEDICINE_NAME exists
IMAGE_COL_CANDIDATES = ("image", "images", "filename", "file_name", "file", "img", "image_name", "path")
LABEL_COL_CANDIDATES = ("medicine_name", "label", "text", "transcription", "word", "ground_truth", "gt")


@dataclass(frozen=True)
class SampleRecord:
    image_path: Path
    label: str
    source: str
    split_hint: str  # "train" | "val" | "test" | "unknown"


def _infer_split_hint(path: Path) -> str:
    low = str(path).lower()
    if "test" in low:
        return "test"
    if "val" in low or "dev" in low:
        return "val"
    if "train" in low:
        return "train"
    return "unknown"


def _pick_column(headers: Sequence[str], candidates: Sequence[str]) -> Optional[str]:
    lower_map = {h.strip().lower(): h for h in headers}
    for cand in candidates:
        if cand in lower_map:
            return lower_map[cand]
    return None


def _index_images(root: Path) -> Dict[str, Path]:
    """Index all images under `root` by both relative lowercase stem/filename and basename."""
    by_name: Dict[str, Path] = {}
    for p in root.rglob("*"):
        if p.is_file() and p.suffix.lower() in IMAGE_EXTENSIONS:
            by_name[p.name.lower()] = p
    return by_name


def discover_csv_records(
    dataset_root: Path,
    source_name: str,
    converter: Optional[CTCLabelConverter] = None,
) -> List[SampleRecord]:
    """Recursively discover CSV label files under `dataset_root` and resolve image paths."""
    root = Path(dataset_root)
    if not root.exists():
        raise FileNotFoundError(f"Dataset path not found: {root}")

    converter = converter or CTCLabelConverter()
    csv_files = sorted(root.rglob("*.csv"))
    if not csv_files:
        raise FileNotFoundError(f"No CSV label files found under: {root}")

    global_image_index: Optional[Dict[str, Path]] = None
    records: List[SampleRecord] = []

    for csv_path in csv_files:
        split_hint = _infer_split_hint(csv_path)
        local_index = _index_images(csv_path.parent)

        with csv_path.open("r", encoding="utf-8-sig", errors="replace", newline="") as f:
            reader = csv.DictReader(f)
            if not reader.fieldnames:
                continue
            img_col = _pick_column(reader.fieldnames, IMAGE_COL_CANDIDATES)
            lbl_col = _pick_column(reader.fieldnames, LABEL_COL_CANDIDATES)
            if img_col is None or lbl_col is None:
                continue

            for row in reader:
                raw_img = (row.get(img_col) or "").strip()
                raw_lbl = (row.get(lbl_col) or "").strip()
                if not raw_img or not raw_lbl:
                    continue

                norm_lbl = converter.normalize_label(raw_lbl)
                if not norm_lbl:
                    continue

                # 1. Try direct relative path from CSV directory
                candidate = csv_path.parent / raw_img
                resolved: Optional[Path] = candidate if candidate.is_file() else None

                # 2. Try basename in the CSV's split directory
                base_low = Path(raw_img).name.lower()
                if resolved is None:
                    resolved = local_index.get(base_low)

                # 3. Fallback: search entire dataset root once
                if resolved is None:
                    if global_image_index is None:
                        global_image_index = _index_images(root)
                    resolved = global_image_index.get(base_low)

                if resolved is not None:
                    records.append(
                        SampleRecord(
                            image_path=resolved,
                            label=norm_lbl,
                            source=source_name,
                            split_hint=split_hint,
                        )
                    )

    return records


def build_combined_splits(
    rxhandbd_dir: Optional[Path] = None,
    bd_dir: Optional[Path] = None,
    synthetic_dosage_dir: Optional[Path] = None,
    val_ratio_from_train: float = 0.15,
    seed: int = 42,
    converter: Optional[CTCLabelConverter] = None,
) -> Tuple[List[SampleRecord], List[SampleRecord], List[SampleRecord]]:
    """Load RxHandBD, Prescription BD, and optional synthetic East African dosage crops.

    Respects official test splits from real datasets so zero test samples leak into training,
    and keeps synthetic dosage samples strictly in train/val (never in the real test split).
    """
    converter = converter or CTCLabelConverter()
    all_records: List[SampleRecord] = []

    if rxhandbd_dir is not None and Path(rxhandbd_dir).exists():
        all_records.extend(discover_csv_records(Path(rxhandbd_dir), "rxhandbd", converter))
    if bd_dir is not None and Path(bd_dir).exists():
        all_records.extend(discover_csv_records(Path(bd_dir), "prescription_bd", converter))
    if synthetic_dosage_dir is not None and Path(synthetic_dosage_dir).exists():
        syn_records = discover_csv_records(Path(synthetic_dosage_dir), "synthetic_dosage", converter)
        # Never place synthetic images into the held-out real test split
        all_records.extend(r for r in syn_records if r.split_hint != "test")

    if not all_records:
        raise ValueError(
            "No records loaded. Verify --rxhandbd-dir and/or --bd-dir point to valid dataset directories."
        )

    train_pool: List[SampleRecord] = []
    val_records: List[SampleRecord] = []
    test_records: List[SampleRecord] = []

    for rec in all_records:
        if rec.split_hint == "test":
            test_records.append(rec)
        elif rec.split_hint == "val":
            val_records.append(rec)
        else:
            train_pool.append(rec)

    rng = random.Random(seed)
    rng.shuffle(train_pool)

    # Carve validation share from datasets that lack a dedicated val split (e.g., RxHandBD)
    no_val_sources = {r.source for r in train_pool} - {r.source for r in val_records}
    final_train: List[SampleRecord] = []
    for src in sorted({r.source for r in train_pool}):
        src_recs = [r for r in train_pool if r.source == src]
        if src in no_val_sources and len(src_recs) >= 4:
            n_val = max(1, int(round(len(src_recs) * val_ratio_from_train)))
            val_records.extend(src_recs[:n_val])
            final_train.extend(src_recs[n_val:])
        else:
            final_train.extend(src_recs)

    # If still no test split (e.g., custom single-CSV folder), carve 15% from train
    if not test_records and len(final_train) >= 10:
        n_test = max(1, int(round(len(final_train) * 0.15)))
        test_records = final_train[:n_test]
        final_train = final_train[n_test:]

    rng.shuffle(final_train)
    return final_train, val_records, test_records


try:
    import torch
    from torch.utils.data import Dataset

    class PrescriptionHTRDataset(Dataset):
        """PyTorch Dataset returning normalized (1, 64, 256) tensors and string labels."""

        def __init__(
            self,
            records: Sequence[SampleRecord],
            img_height: int = 64,
            img_width: int = 256,
            augment: bool = False,
        ) -> None:
            self.records = list(records)
            self.img_height = img_height
            self.img_width = img_width
            self.augment = augment

        def __len__(self) -> int:
            return len(self.records)

        def __getitem__(self, idx: int) -> Tuple[torch.Tensor, str, str]:
            rec = self.records[idx]
            arr = preprocess_image(
                rec.image_path,
                target_h=self.img_height,
                target_w=self.img_width,
                augment=self.augment,
            )
            return torch.from_numpy(arr), rec.label, rec.source


    def make_ctc_collate_fn(converter: CTCLabelConverter):
        def collate(batch):
            images, labels, sources = zip(*batch)
            imgs_tensor = torch.stack(images, dim=0)  # (B, 1, H, W)
            targets_flat, target_lengths = converter.encode_batch(labels)
            return (
                imgs_tensor,
                torch.tensor(targets_flat, dtype=torch.long),
                torch.tensor(target_lengths, dtype=torch.long),
                list(labels),
                list(sources),
            )

        return collate

except ImportError:
    # Allow pure-Python / NumPy unit tests when PyTorch is not installed locally
    PrescriptionHTRDataset = None  # type: ignore
    make_ctc_collate_fn = None  # type: ignore
