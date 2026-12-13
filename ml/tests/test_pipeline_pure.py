"""Pure-Python/NumPy/PIL unit tests for Dawa Lens ML preprocessing, CTC, dataset loader,
metrics, and Uganda EMLU lexicon decoder. Runs locally even without PyTorch or GPU."""
from __future__ import annotations

import csv
import sys
import tempfile
import unittest
from pathlib import Path

import numpy as np
from PIL import Image

ML_ROOT = Path(__file__).resolve().parent.parent
if str(ML_ROOT) not in sys.path:
    sys.path.insert(0, str(ML_ROOT))

from src.alphabet import CTCLabelConverter
from src.dataset import build_combined_splits, discover_csv_records
from src.metrics import compute_htr_metrics
from src.preprocess import preprocess_image
from src.synthetic_dosage import generate_synthetic_dosage_dataset
from src.uganda_emlu import match_lexicon, parse_dosage_shorthand


class TestAlphabetAndCTC(unittest.TestCase):
    def setUp(self) -> None:
        self.conv = CTCLabelConverter()

    def test_encode_decode_roundtrip(self) -> None:
        ids = self.conv.encode("Ciprofloxacin 500mg")
        self.assertGreater(len(ids), 0)
        # Simulate CTC output with blanks (0) and repeated characters
        seq = []
        for idx in ids:
            seq.extend([0, idx, idx, 0])
        self.assertEqual(self.conv.decode_greedy(seq), "Ciprofloxacin 500mg")

    def test_beam_search_matches_dominant_logits(self) -> None:
        target = "Napa"
        ids = self.conv.encode(target)
        T, C = 12, self.conv.num_classes
        logits = np.full((1, T, C), -10.0, dtype=np.float32)
        logits[0, :, 0] = 5.0  # default blank
        for pos, tok in zip([1, 3, 6, 9], ids):
            logits[0, pos, 0] = -10.0
            logits[0, pos, tok] = 8.0
        decoded_text, conf = self.conv.decode_logits_beam(logits, beam_width=5)[0]
        self.assertEqual(decoded_text, target)
        self.assertGreater(conf, 0.9)


class TestPreprocessing(unittest.TestCase):
    def test_shape_and_range_clean_and_augmented(self) -> None:
        dummy = Image.fromarray(np.full((40, 120), 210, dtype=np.uint8), mode="L")
        arr = preprocess_image(dummy, target_h=64, target_w=256, augment=False)
        self.assertEqual(arr.shape, (1, 64, 256))
        self.assertEqual(arr.dtype, np.float32)
        self.assertGreaterEqual(float(arr.min()), -1.0001)
        self.assertLessEqual(float(arr.max()), 1.0001)

        aug = preprocess_image(dummy, target_h=64, target_w=256, augment=True)
        self.assertEqual(aug.shape, (1, 64, 256))


class TestDatasetDiscovery(unittest.TestCase):
    def test_combined_rxhandbd_and_bd_discovery_respects_medicine_name(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            # Mock Doctor's Handwritten Prescription BD layout (nested folder + MEDICINE_NAME & GENERIC_NAME)
            bd_train = root / "bd" / "Doctor's Prescription" / "Training"
            bd_train_imgs = bd_train / "training_words"
            bd_train_imgs.mkdir(parents=True)
            bd_val = root / "bd" / "Doctor's Prescription" / "Validation"
            bd_val.mkdir(parents=True)
            bd_test = root / "bd" / "Doctor's Prescription" / "Testing"
            bd_test.mkdir(parents=True)

            def write_img(p: Path) -> None:
                Image.new("L", (80, 30), color=220).save(p)

            write_img(bd_train_imgs / "0.png")
            with (bd_train / "training_labels.csv").open("w", newline="") as f:
                w = csv.writer(f)
                w.writerow(["IMAGE", "MEDICINE_NAME", "GENERIC_NAME"])
                w.writerow(["0.png", "Napa", "Paracetamol"])

            write_img(bd_val / "v0.png")
            with (bd_val / "validation_labels.csv").open("w", newline="") as f:
                w = csv.writer(f)
                w.writerow(["IMAGE", "MEDICINE_NAME", "GENERIC_NAME"])
                w.writerow(["v0.png", "Sergel", "Esomeprazole"])

            write_img(bd_test / "t0.png")
            with (bd_test / "testing_labels.csv").open("w", newline="") as f:
                w = csv.writer(f)
                w.writerow(["IMAGE", "MEDICINE_NAME", "GENERIC_NAME"])
                w.writerow(["t0.png", "Seclo", "Omeprazole"])

            # Mock RxHandBD layout (train + test CSVs with filename/label columns)
            rx_root = root / "rxhandbd"
            (rx_root / "images").mkdir(parents=True)
            for i in range(10):
                write_img(rx_root / "images" / f"rx_{i}.jpg")
            with (rx_root / "train_labels.csv").open("w", newline="") as f:
                w = csv.writer(f)
                w.writerow(["filename", "label"])
                for i in range(8):
                    w.writerow([f"rx_{i}.jpg", "Amoxicillin"])
            with (rx_root / "test_labels.csv").open("w", newline="") as f:
                w = csv.writer(f)
                w.writerow(["filename", "label"])
                for i in range(8, 10):
                    w.writerow([f"rx_{i}.jpg", "Ciprofloxacin"])

            train_r, val_r, test_r = build_combined_splits(
                rxhandbd_dir=rx_root, bd_dir=root / "bd", val_ratio_from_train=0.25, seed=42
            )
            # BD must read MEDICINE_NAME ("Napa"), NOT GENERIC_NAME ("Paracetamol")
            bd_train_labels = [r.label for r in train_r if r.source == "prescription_bd"]
            self.assertEqual(bd_train_labels, ["Napa"])
            # Official test samples must stay strictly in test split (1 BD + 2 RxHandBD = 3)
            self.assertEqual(len(test_r), 3)
            self.assertGreaterEqual(len(val_r), 2)
            self.assertEqual(len(train_r) + len(val_r) + len(test_r), 13)


class TestUgandaEmluAndMetrics(unittest.TestCase):
    def test_lexicon_snaps_noisy_uganda_drugs(self) -> None:
        word, score = match_lexicon("Ciproflaxcn")
        self.assertEqual(word, "Ciprofloxacin")
        self.assertGreater(score, 0.85)

        word2, score2 = match_lexicon("Enalaprl")
        self.assertEqual(word2, "Enalapril")
        self.assertGreater(score2, 0.85)

    def test_dosage_parser(self) -> None:
        p1 = parse_dosage_shorthand("Ciprofloxacin 500mg BD x5/7")
        self.assertEqual(p1["strength"], "500mg")
        self.assertEqual(p1["times_per_day"], 2)
        self.assertEqual(p1["interval_hours"], 12)
        self.assertEqual(p1["duration_days"], 5)
        self.assertIn("BD", p1["frequency"] or "")

        p2 = parse_dosage_shorthand("Paracetamol 2x3 7/7")
        self.assertEqual(p2["dose_qty"], 2.0)
        self.assertEqual(p2["times_per_day"], 3)
        self.assertEqual(p2["interval_hours"], 8)
        self.assertEqual(p2["duration_days"], 7)
        self.assertIn("2 tablets, 3 times daily", p2["confirmation_prompt"] or "")

        p3 = parse_dosage_shorthand("Amoxicillin 3x1")
        self.assertEqual(p3["dose_qty"], 3.0)
        self.assertEqual(p3["times_per_day"], 1)
        self.assertEqual(p3["interval_hours"], 24)

        p4 = parse_dosage_shorthand("1/2x2 2/52")
        self.assertEqual(p4["dose_qty"], 0.5)
        self.assertEqual(p4["times_per_day"], 2)
        self.assertEqual(p4["duration_days"], 14)

        p5 = parse_dosage_shorthand("Metformin 500mg 1+0+1")
        self.assertEqual(p5["times_per_day"], 2)
        self.assertEqual(p5["slots"], ["morning", "evening"])

    def test_synthetic_dosage_generator_and_split_isolation(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            syn_dir, n_tr, n_val = generate_synthetic_dosage_dataset(
                Path(tmp) / "syn", total_count=20, val_ratio=0.2, seed=7
            )
            self.assertEqual(n_tr, 16)
            self.assertEqual(n_val, 4)
            tr_r, val_r, test_r = build_combined_splits(synthetic_dosage_dir=syn_dir, seed=7)
            self.assertEqual(len(val_r), 4)
            # Every generated image must preprocess cleanly to (1, 64, 256)
            sample_arr = preprocess_image(tr_r[0].image_path, target_h=64, target_w=256)
            self.assertEqual(sample_arr.shape, (1, 64, 256))

    def test_metrics_computation(self) -> None:
        m = compute_htr_metrics(["Ciprofloxacin", "Enalaprl"], ["Ciprofloxacin", "Enalapril"])
        self.assertAlmostEqual(m["exact_match"], 0.5)
        self.assertGreater(m["cer"], 0.0)
        self.assertLess(m["cer"], 0.1)


if __name__ == "__main__":
    unittest.main()
