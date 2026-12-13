#!/usr/bin/env python3
"""Synthetic East African handwritten dosing shorthand image generator.

Generates realistic handwritten-style cropped images of Ugandan / East African
prescription dosing notations (`2x3`, `3x1`, `1x2`, `5/7`, `x7/7`, `500mg`, `BD`,
`TDS`, `1+0+1`, etc.) so the character-level CRNN learns digits, `x`, `/`, `+`,
and clinical abbreviations alongside RxHandBD and Doctor's Handwritten Prescription BD.

Can be invoked automatically by `ml/train.py --synthetic-dosage-count 1800` or
run standalone:
    python3 ml/src/synthetic_dosage.py --output-dir ml/data/synthetic_dosage --count 1800
"""
from __future__ import annotations

import argparse
import csv
import math
import random
from pathlib import Path
from typing import List, Optional, Sequence, Tuple

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

# Weighted East African / Ugandan dosing shorthand tokens
REGIMEN_TOKENS: Tuple[str, ...] = (
    "1x1", "1x2", "1x3", "1x4",
    "2x1", "2x2", "2x3", "2x4",
    "3x1", "3x2", "3x3",
    "1/2x2", "1/2x3",
    "1 x 2", "2 x 3", "3 x 1", "1 x 3", "2 x 2",
    "1X2", "2X3", "3X1",
)

FREQUENCY_ABBR_TOKENS: Tuple[str, ...] = (
    "OD", "BD", "BID", "TDS", "TID", "QID", "QDS",
    "STAT", "PRN", "NOCTE", "MANE",
    "od", "bd", "tds", "qid", "prn",
)

DURATION_TOKENS: Tuple[str, ...] = (
    "3/7", "5/7", "7/7", "10/7", "14/7",
    "x3/7", "x5/7", "x7/7", "x14/7",
    "1/52", "2/52", "4/52", "1/12",
)

STRENGTH_TOKENS: Tuple[str, ...] = (
    "50mg", "100mg", "200mg", "250mg", "400mg",
    "500mg", "625mg", "850mg", "1000mg",
    "250 mg", "500 mg", "1g", "5ml", "10ml", "15ml",
)

SLOT_TOKENS: Tuple[str, ...] = (
    "1+0+1", "1+1+1", "0+0+1", "1+0+0", "2+0+2", "2+2+2",
)

COMPOUND_TOKENS: Tuple[str, ...] = (
    "500mg BD", "500mg TDS", "250mg TDS", "500mg 1x3", "500mg 2x3",
    "2x3 5/7", "1x2 7/7", "1x3 x5/7", "3x1 x3/7", "2x2 5/7",
    "400mg BD", "100mg OD", "20mg OD", "5mg OD", "10mg NOCTE",
)

ALL_DOSAGE_TOKENS: Tuple[str, ...] = (
    REGIMEN_TOKENS
    + FREQUENCY_ABBR_TOKENS
    + DURATION_TOKENS
    + STRENGTH_TOKENS
    + SLOT_TOKENS
    + COMPOUND_TOKENS
)


def discover_fonts(custom_fonts_dir: Optional[Path] = None) -> List[Path]:
    """Find italic, calligraphic, and sans/serif TrueType/OpenType fonts."""
    candidates: List[Path] = []
    search_roots = []
    if custom_fonts_dir and custom_fonts_dir.exists():
        search_roots.append(custom_fonts_dir)
    search_roots.append(Path("/usr/share/fonts"))

    preferred_keywords = ("italic", "oblique", "chancery", "z003", "script", "hand", "caveat", "comic")
    fallback_fonts: List[Path] = []

    for root in search_roots:
        if not root.exists():
            continue
        for ext in ("*.ttf", "*.otf"):
            for p in root.rglob(ext):
                low = p.name.lower()
                # Skip CJK / symbol / math-only fonts that lack crisp Latin digits
                if any(bad in low for bad in ("emoji", "symbol", "dingbat", "gb18030", "noto-cjk", "braille")):
                    continue
                if any(k in low for k in preferred_keywords):
                    candidates.append(p)
                else:
                    fallback_fonts.append(p)

    # Deduplicate and keep a diverse subset
    seen = set()
    ordered: List[Path] = []
    for p in candidates + fallback_fonts[:12]:
        if p not in seen:
            seen.add(p)
            ordered.append(p)
    return ordered[:25]


def _load_font(font_paths: Sequence[Path], size: int, rng: random.Random) -> ImageFont.FreeTypeFont | ImageFont.ImageFont:
    if font_paths:
        chosen = rng.choice(font_paths)
        try:
            return ImageFont.truetype(str(chosen), size=size)
        except OSError:
            pass
    return ImageFont.load_default()


def _apply_handwriting_warp(gray: np.ndarray, rng: random.Random) -> np.ndarray:
    """Apply subtle shear + sinusoidal stroke wobble + paper noise to mimic real pen strokes."""
    h, w = gray.shape
    paper_val = int(np.median(gray))

    # 1. Slight horizontal shear (handwriting slant)
    shear = rng.uniform(-0.18, 0.22)
    pil = Image.fromarray(gray, mode="L")
    pil = pil.transform(
        (w, h),
        Image.Transform.AFFINE,
        (1.0, shear, -shear * h * 0.5, 0.0, 1.0, 0.0),
        resample=Image.Resampling.BILINEAR,
        fillcolor=paper_val,
    )
    arr = np.array(pil, dtype=np.float32)

    # 2. Gentle elastic sinusoidal vertical wobble
    amp = rng.uniform(0.6, 1.8)
    freq = rng.uniform(0.04, 0.09)
    phase = rng.uniform(0.0, 2.0 * math.pi)
    xs = np.arange(w, dtype=np.float32)
    shifts = (amp * np.sin(freq * xs + phase)).astype(np.int32)
    warped = np.full_like(arr, float(paper_val))
    for col in range(w):
        s = int(shifts[col])
        if s >= 0:
            if s < h:
                warped[s:, col] = arr[: h - s, col]
        else:
            if -s < h:
                warped[: h + s, col] = arr[-s:, col]

    # 3. Uneven paper illumination gradient + subtle Gaussian grain
    grad = np.linspace(rng.uniform(0.86, 1.02), rng.uniform(0.86, 1.02), w, dtype=np.float32)
    warped = warped * grad[None, :]
    noise = np.random.default_rng(rng.randint(0, 2**31 - 1)).normal(0.0, rng.uniform(2.0, 6.5), (h, w))
    warped = np.clip(warped + noise, 0, 255).astype(np.uint8)

    # 4. Mild camera blur on some samples
    if rng.random() < 0.45:
        warped = np.array(
            Image.fromarray(warped, mode="L").filter(ImageFilter.GaussianBlur(radius=rng.uniform(0.3, 0.8))),
            dtype=np.uint8,
        )
    return warped


def render_dosage_sample(
    text: str,
    font_paths: Sequence[Path],
    rng: random.Random,
) -> Image.Image:
    """Render a single realistic handwritten-style grayscale crop of `text`."""
    font_size = rng.randint(28, 42)
    font = _load_font(font_paths, font_size, rng)

    paper_tone = rng.randint(218, 250)
    ink_tone = rng.randint(15, 78)  # dark blue-black or faded ballpoint pen luminance

    # Draw character-by-character with slight baseline & spacing jitter
    canvas_w = max(96, len(text) * (font_size + 4) + 40)
    canvas_h = font_size + 36
    img = Image.new("L", (canvas_w, canvas_h), color=paper_tone)
    draw = ImageDraw.Draw(img)

    # Optional faint ruled exercise-book horizontal line behind text (common in Uganda!)
    if rng.random() < 0.4:
        line_y = canvas_h - rng.randint(10, 16)
        line_tone = max(165, paper_tone - rng.randint(18, 35))
        draw.line([(0, line_y), (canvas_w, line_y)], fill=line_tone, width=1)

    cursor_x = rng.randint(12, 22)
    base_y = rng.randint(10, 18)

    for ch in text:
        dy = rng.randint(-3, 3)
        draw.text((cursor_x, base_y + dy), ch, fill=ink_tone, font=font)
        bbox = draw.textbbox((0, 0), ch, font=font)
        ch_w = max(6, bbox[2] - bbox[0])
        cursor_x += ch_w + rng.randint(-1, 3)

    # Crop tightly around the rendered text with natural margin
    crop_w = min(canvas_w, cursor_x + rng.randint(12, 22))
    cropped = img.crop((0, 0, crop_w, canvas_h))

    # Slight rotation (+/- 5 deg)
    angle = rng.uniform(-5.0, 5.0)
    cropped = cropped.rotate(angle, resample=Image.Resampling.BILINEAR, expand=True, fillcolor=paper_tone)

    warped = _apply_handwriting_warp(np.array(cropped, dtype=np.uint8), rng)
    return Image.fromarray(warped, mode="L")


def generate_synthetic_dosage_dataset(
    output_dir: Path,
    total_count: int = 1800,
    val_ratio: float = 0.12,
    seed: int = 42,
    custom_fonts_dir: Optional[Path] = None,
) -> Tuple[Path, int, int]:
    """Generate synthetic East African dosage crops with `train_labels.csv` and `val_labels.csv`."""
    out = Path(output_dir)
    train_img_dir = out / "train_images"
    val_img_dir = out / "val_images"
    train_img_dir.mkdir(parents=True, exist_ok=True)
    val_img_dir.mkdir(parents=True, exist_ok=True)

    rng = random.Random(seed)
    fonts = discover_fonts(custom_fonts_dir)

    # Weight regimen (`2x3`, `3x1`, `1x2`) and compound shorthand highest
    weighted_pool: List[str] = (
        list(REGIMEN_TOKENS) * 4
        + list(COMPOUND_TOKENS) * 3
        + list(FREQUENCY_ABBR_TOKENS) * 2
        + list(DURATION_TOKENS) * 2
        + list(STRENGTH_TOKENS) * 2
        + list(SLOT_TOKENS) * 2
    )

    n_val = max(1, int(round(total_count * val_ratio)))
    n_train = max(1, total_count - n_val)

    def _write_split(split_name: str, count: int, img_dir: Path, csv_path: Path) -> None:
        with csv_path.open("w", encoding="utf-8", newline="") as f:
            writer = csv.writer(f)
            writer.writerow(["filename", "label"])
            for idx in range(count):
                token = rng.choice(weighted_pool)
                fname = f"syn_{split_name}_{idx:05d}.png"
                img = render_dosage_sample(token, fonts, rng)
                img.save(img_dir / fname)
                writer.writerow([f"{img_dir.name}/{fname}", token])

    _write_split("train", n_train, train_img_dir, out / "train_labels.csv")
    _write_split("val", n_val, val_img_dir, out / "val_labels.csv")
    return out, n_train, n_val


def main() -> None:
    p = argparse.ArgumentParser(description="Generate synthetic East African dosing shorthand images.")
    p.add_argument("--output-dir", type=Path, default=Path("ml/data/synthetic_dosage"))
    p.add_argument("--count", type=int, default=1800, help="Total images to generate (train + val)")
    p.add_argument("--val-ratio", type=float, default=0.12)
    p.add_argument("--seed", type=int, default=42)
    p.add_argument("--fonts-dir", type=Path, default=Path("ml/fonts"))
    args = p.parse_args()

    out, n_tr, n_val = generate_synthetic_dosage_dataset(
        output_dir=args.output_dir,
        total_count=args.count,
        val_ratio=args.val_ratio,
        seed=args.seed,
        custom_fonts_dir=args.fonts_dir,
    )
    print(f"[Synthetic Dosage] Generated {n_tr} train + {n_val} val images -> {out}")


if __name__ == "__main__":
    main()
