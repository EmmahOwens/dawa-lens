"""Deterministic prescription image preprocessing and training augmentation.

Matches Chapter 3 of the Dawa Lens proposal:
  1. Grayscale luminance conversion
  2. CLAHE illumination equalization (with PIL/NumPy fallback if OpenCV is absent)
  3. Mild median denoising
  4. Aspect-preserving resize to height=64, right-padded to width=256
  5. Normalization to [-1.0, 1.0]
"""
from __future__ import annotations

import random
from pathlib import Path
from typing import Tuple, Union

import numpy as np
from PIL import Image, ImageFilter, ImageOps

try:
    import cv2  # type: ignore
    HAS_CV2 = True
except ImportError:
    HAS_CV2 = False


def load_grayscale(image_or_path: Union[str, Path, Image.Image, np.ndarray]) -> np.ndarray:
    """Load an image as a 2D uint8 grayscale NumPy array."""
    if isinstance(image_or_path, np.ndarray):
        arr = image_or_path
        if arr.ndim == 3:
            if HAS_CV2:
                return cv2.cvtColor(arr, cv2.COLOR_RGB2GRAY)
            return np.mean(arr[..., :3], axis=-1).astype(np.uint8)
        return arr.astype(np.uint8)

    if isinstance(image_or_path, Image.Image):
        return np.array(image_or_path.convert("L"), dtype=np.uint8)

    img = Image.open(image_or_path).convert("L")
    return np.array(img, dtype=np.uint8)


def apply_clahe_and_denoise(gray: np.ndarray) -> np.ndarray:
    """Enhance local contrast under uneven smartphone lighting and suppress grain."""
    if HAS_CV2:
        clahe = cv2.createCLAHE(clipLimit=2.0, tileGridSize=(8, 8))
        enhanced = clahe.apply(gray)
        return cv2.medianBlur(enhanced, 3)

    # Pure PIL fallback for environments without OpenCV
    pil = Image.fromarray(gray, mode="L")
    pil = ImageOps.autocontrast(pil, cutoff=1)
    pil = pil.filter(ImageFilter.MedianFilter(size=3))
    return np.array(pil, dtype=np.uint8)


def resize_and_pad(
    gray: np.ndarray, target_h: int = 64, target_w: int = 256
) -> np.ndarray:
    """Aspect-preserving resize to target_h, right-padded with paper background to target_w."""
    h, w = gray.shape[:2]
    if h == 0 or w == 0:
        return np.full((target_h, target_w), 255, dtype=np.uint8)

    scale = target_h / float(h)
    new_w = max(1, int(round(w * scale)))
    if new_w > target_w:
        new_w = target_w

    if HAS_CV2:
        interp = cv2.INTER_AREA if scale < 1.0 else cv2.INTER_CUBIC
        resized = cv2.resize(gray, (new_w, target_h), interpolation=interp)
    else:
        pil = Image.fromarray(gray, mode="L").resize(
            (new_w, target_h), Image.Resampling.BICUBIC
        )
        resized = np.array(pil, dtype=np.uint8)

    # Pad right edge with the image's border median (approximates paper tone)
    border_pixels = np.concatenate([resized[:, 0], resized[:, -1], resized[0, :], resized[-1, :]])
    pad_val = int(np.median(border_pixels))
    canvas = np.full((target_h, target_w), pad_val, dtype=np.uint8)
    canvas[:, :new_w] = resized
    return canvas


def augment_handwriting(gray: np.ndarray) -> np.ndarray:
    """On-the-fly realistic smartphone & handwriting augmentation for training."""
    img = gray.copy()
    h, w = img.shape[:2]
    border_val = int(np.median(img))

    # 1. Small affine rotation (+/- 7 degrees) and slight shear
    if random.random() < 0.7:
        angle = random.uniform(-7.0, 7.0)
        if HAS_CV2:
            M = cv2.getRotationMatrix2D((w / 2.0, h / 2.0), angle, random.uniform(0.94, 1.05))
            img = cv2.warpAffine(
                img, M, (w, h), borderMode=cv2.BORDER_CONSTANT, borderValue=border_val
            )
        else:
            pil = Image.fromarray(img, mode="L").rotate(
                angle, resample=Image.Resampling.BILINEAR, fillcolor=border_val
            )
            img = np.array(pil, dtype=np.uint8)

    # 2. Brightness & contrast jitter (+/- 20%) + uneven lighting gradient
    if random.random() < 0.7:
        alpha = random.uniform(0.80, 1.20)
        beta = random.uniform(-22.0, 22.0)
        img = np.clip(img.astype(np.float32) * alpha + beta, 0, 255).astype(np.uint8)

    # 3. Simulated camera shadow gradient across horizontal axis
    if random.random() < 0.35:
        grad = np.linspace(random.uniform(0.75, 1.0), random.uniform(0.85, 1.1), w, dtype=np.float32)
        if random.random() < 0.5:
            grad = grad[::-1]
        img = np.clip(img.astype(np.float32) * grad[None, :], 0, 255).astype(np.uint8)

    # 4. Mild Gaussian blur (handheld budget camera defocus)
    if random.random() < 0.35:
        if HAS_CV2:
            sigma = random.uniform(0.3, 1.0)
            img = cv2.GaussianBlur(img, (3, 3), sigmaX=sigma)
        else:
            pil = Image.fromarray(img, mode="L").filter(ImageFilter.GaussianBlur(radius=0.6))
            img = np.array(pil, dtype=np.uint8)

    # 5. Subtle ink erosion / dilation (pen thickness variation)
    if HAS_CV2 and random.random() < 0.30:
        kernel = np.ones((2, 2), np.uint8)
        if random.random() < 0.5:
            img = cv2.erode(img, kernel, iterations=1)
        else:
            img = cv2.dilate(img, kernel, iterations=1)

    return img


def preprocess_image(
    image_or_path: Union[str, Path, Image.Image, np.ndarray],
    target_h: int = 64,
    target_w: int = 256,
    augment: bool = False,
) -> np.ndarray:
    """Return float32 array of shape (1, target_h, target_w) normalized to [-1, 1]."""
    gray = load_grayscale(image_or_path)
    gray = apply_clahe_and_denoise(gray)
    if augment:
        gray = augment_handwriting(gray)
    padded = resize_and_pad(gray, target_h=target_h, target_w=target_w)
    tensor = (padded.astype(np.float32) / 127.5) - 1.0
    return tensor[None, :, :]  # (1, H, W)
