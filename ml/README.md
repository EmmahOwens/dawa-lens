# Dawa Lens Edge HTR — Training & ONNX Quantization Pipeline

Lightweight character-level Handwritten Text Recognition (**MobileNetV3-Small + 2-Layer BiLSTM + CTC**) designed for offline INT8 ONNX execution on Android CPUs, paired with the compiled Rust Uganda EMLU lexicon decoder (`rust/src/search.rs`).

## Directory Structure

```text
ml/
├── config.py                                # Alphabet (CTC blank=0), image size (64x256), hyperparams
├── requirements.txt                         # Python ML dependencies
├── src/
│   ├── alphabet.py                          # CTC label encoder, greedy & prefix beam search decoders
│   ├── preprocess.py                        # Grayscale, CLAHE, median denoise, 64x256 pad, augmentations
│   ├── dataset.py                           # Auto-discovering RxHandBD + Prescription BD + UG EMLU loader
│   ├── model.py                             # MobileNetV3-Small (asymmetric stride) + 2-Layer BiLSTM + CTC
│   ├── metrics.py                           # CER, WER, Exact Match Accuracy, Macro F1
│   └── uganda_emlu.py                       # Uganda EMLU drug lexicon, Jaro-Winkler matcher, dosage parser
├── train.py                                 # Two-phase PyTorch training (Warmup + Full Fine-Tuning)
├── export_onnx.py                           # FP32 ONNX export + INT8 quantization + CPU latency check
├── evaluate.py                              # 4-way thesis ablation benchmark (Tesseract vs FP32 vs INT8 vs EMLU)
├── notebooks/
│   └── kaggle_train_dawa_htr.ipynb          # Ready-to-run Kaggle GPU notebook (T4 / P100)
├── data/
│   └── uganda_emlu_test_template.csv        # Template for your local Ugandan EMLU handwritten test set
└── tests/
    └── test_pipeline_pure.py                # Local unit tests (runs without PyTorch/GPU)
```

---

## Step 1: Where to Download the Datasets

1. **Doctor's Handwritten Prescription BD Dataset** *(4,680 word images, 78 drug classes — Mia et al., IEEE iCACCESS 2024)*
   - **Kaggle (easiest — zero upload needed):** Search Kaggle Datasets for **`doctors-handwritten-prescription-bd-dataset`** (`mamun1113/doctors-handwritten-prescription-bd-dataset`) and attach it directly inside your Kaggle Notebook.
   - **Mendeley Data mirror:** DOI `10.17632/zjjtptvn6f` (`https://data.mendeley.com/datasets/zjjtptvn6f`)

2. **RxHandBD Dataset** *(5,578 word images, 1,559 unique drugs/dosages/instructions — Islam, 2026)*
   - **Mendeley Data:** DOI `10.17632/dsb5r6vskg.3` (`https://data.mendeley.com/datasets/dsb5r6vskg/3`)
   - Download the `.zip` archive from Mendeley Data, then upload it once as a private Kaggle Dataset named **`rxhandbd`** (`Kaggle -> Datasets -> New Dataset -> Upload zip`).

3. **Local Ugandan EMLU Cross-Regional Test Set** *(150–200 mock handwritten word crops — zero real patient PII)*
   - Have 3–5 volunteer clinicians, pharmacists, or classmates write Uganda EMLU drug names (`Ciprofloxacin`, `Enalapril`, `Amoxicillin`, `Artemether-Lumefantrine`, `Metformin`, `Warfarin`, `Ferrous Sulfate`, `Efavirenz`, `Paracetamol`) and dosage shorthand (`500mg`, `BD`, `TDS`, `2x3`) on plain paper.
   - Photograph with a budget Android phone, crop each word tightly, place images alongside `labels.csv` (see `ml/data/uganda_emlu_test_template.csv`), and upload to Kaggle as **`uganda-emlu-test`** (strictly held out for evaluation!).

---

## Step 2: Train on Kaggle Free GPU (Recommended)

1. Commit and push `ml/` to your GitHub repository (`EmmahOwens/dawa-lens`).
2. Open [kaggle.com/code](https://www.kaggle.com/code) → **New Notebook** → **File → Import Notebook** → upload `ml/notebooks/kaggle_train_dawa_htr.ipynb`.
3. In the Kaggle right sidebar:
   - **Accelerator:** `GPU T4 x2` (or `GPU P100`)
   - **Internet:** `ON`
   - **+ Add Input:** attach **`doctors-handwritten-prescription-bd-dataset`** and your uploaded **`rxhandbd`** dataset (plus **`uganda-emlu-test`** once collected).
4. Click **Run All**. On a Kaggle T4 GPU, training ~10,258 images takes roughly **10–15 minutes**.
5. Download `/kaggle/working/dawa_htr_artifacts.zip` from the Output tab. Inside you get:
   - `exports/dawa_htr_int8.onnx` (quantized INT8 edge model, target $\le 15\,\text{MB}$)
   - `exports/dawa_htr_meta.json` (alphabet, tensor dimensions, size & latency metrics)
   - `exports/ablation_results.json` (ready for Chapter 4 thesis tables)
   - `training_curves.png` (ready for Chapter 4 thesis figures)

---

## Step 3: Local CLI Usage (Optional)

If you ever run on a local machine with PyTorch:

```bash
pip install -r ml/requirements.txt

# 1. Train
python3 ml/train.py \
  --rxhandbd-dir ml/data/rxhandbd \
  --bd-dir ml/data/prescription_bd \
  --output-dir ml/checkpoints

# 2. Export FP32 & INT8 ONNX
python3 ml/export_onnx.py \
  --checkpoint ml/checkpoints/best_dawa_htr.pt \
  --output-dir ml/exports

# 3. Run 4-way ablation benchmark
python3 ml/evaluate.py \
  --manifest ml/checkpoints/splits_manifest.json \
  --exports-dir ml/exports \
  --uganda-test-dir ml/data/uganda_emlu_test
```

Run local pure-Python unit tests anytime (no GPU/PyTorch required):

```bash
python3 -m unittest discover -s ml/tests -v
```
