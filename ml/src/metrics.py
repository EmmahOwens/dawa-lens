"""Evaluation metrics for HTR ablation studies (CER, WER, Exact Match, Macro F1)."""
from __future__ import annotations

from collections import Counter
from typing import Dict, Sequence


def levenshtein_distance(seq_a: Sequence, seq_b: Sequence) -> int:
    """Standard Levenshtein edit distance (S + D + I)."""
    m, n = len(seq_a), len(seq_b)
    if m == 0:
        return n
    if n == 0:
        return m
    prev = list(range(n + 1))
    curr = [0] * (n + 1)
    for i in range(1, m + 1):
        curr[0] = i
        a_i = seq_a[i - 1]
        for j in range(1, n + 1):
            cost = 0 if a_i == seq_b[j - 1] else 1
            curr[j] = min(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost)
        prev, curr = curr, prev
    return prev[n]


def compute_htr_metrics(
    predictions: Sequence[str],
    references: Sequence[str],
    case_sensitive: bool = False,
) -> Dict[str, float]:
    """Compute CER, WER, Exact Match Accuracy, and Macro F1 across drug entities."""
    assert len(predictions) == len(references), "Length mismatch between predictions and references"
    total_chars = 0
    char_edits = 0
    total_words = 0
    word_edits = 0
    exact_matches = 0

    norm_preds = []
    norm_refs = []

    for pred, ref in zip(predictions, references):
        p = " ".join(pred.strip().split())
        r = " ".join(ref.strip().split())
        if not case_sensitive:
            p = p.lower()
            r = r.lower()
        norm_preds.append(p)
        norm_refs.append(r)

        char_edits += levenshtein_distance(p, r)
        total_chars += max(1, len(r))

        p_words = p.split()
        r_words = r.split()
        word_edits += levenshtein_distance(p_words, r_words)
        total_words += max(1, len(r_words))

        if p == r:
            exact_matches += 1

    # Macro F1 across unique reference labels
    classes = sorted(set(norm_refs))
    f1_scores = []
    tp_counts = Counter()
    pred_counts = Counter(norm_preds)
    ref_counts = Counter(norm_refs)
    for p, r in zip(norm_preds, norm_refs):
        if p == r:
            tp_counts[r] += 1

    for cls in classes:
        tp = tp_counts[cls]
        fp = pred_counts[cls] - tp
        fn = ref_counts[cls] - tp
        denom = 2 * tp + fp + fn
        f1_scores.append((2.0 * tp / denom) if denom > 0 else 0.0)

    n = max(1, len(references))
    return {
        "cer": char_edits / max(1, total_chars),
        "wer": word_edits / max(1, total_words),
        "exact_match": exact_matches / n,
        "macro_f1": sum(f1_scores) / max(1, len(f1_scores)),
        "samples": float(len(references)),
    }
