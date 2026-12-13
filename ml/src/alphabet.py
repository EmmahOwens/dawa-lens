"""CTC alphabet encoding, greedy decoding, and prefix beam search decoding."""
from __future__ import annotations

import math
from collections import defaultdict
from typing import List, Sequence, Tuple

import numpy as np

from config import ALPHABET


class CTCLabelConverter:
    """Maps strings <-> integer token IDs with index 0 reserved for CTC blank."""

    def __init__(self, alphabet: str = ALPHABET) -> None:
        self.alphabet = alphabet
        self.blank_idx = 0
        self.char_to_idx = {ch: i + 1 for i, ch in enumerate(alphabet)}
        self.idx_to_char = {i + 1: ch for i, ch in enumerate(alphabet)}
        self.num_classes = len(alphabet) + 1  # includes blank at 0

    def normalize_label(self, text: str) -> str:
        cleaned = " ".join(str(text).strip().split())
        return "".join(ch for ch in cleaned if ch in self.char_to_idx)

    def encode(self, text: str) -> List[int]:
        norm = self.normalize_label(text)
        return [self.char_to_idx[ch] for ch in norm]

    def encode_batch(self, texts: Sequence[str]) -> Tuple[List[int], List[int]]:
        targets: List[int] = []
        lengths: List[int] = []
        for t in texts:
            ids = self.encode(t)
            targets.extend(ids)
            lengths.append(len(ids))
        return targets, lengths

    def decode_greedy(self, indices: Sequence[int]) -> str:
        chars: List[str] = []
        prev = self.blank_idx
        for idx in indices:
            idx_int = int(idx)
            if idx_int != self.blank_idx and idx_int != prev:
                ch = self.idx_to_char.get(idx_int)
                if ch is not None:
                    chars.append(ch)
            prev = idx_int
        return "".join(chars).strip()

    def decode_logits_greedy(self, logits: np.ndarray) -> List[str]:
        """Decode (B, T, C) logits or log-probs with greedy argmax."""
        pred_ids = np.argmax(logits, axis=-1)
        return [self.decode_greedy(seq) for seq in pred_ids]

    def decode_log_probs_beam(
        self, log_probs_2d: np.ndarray, beam_width: int = 5
    ) -> Tuple[str, float]:
        """CTC prefix beam search on a single sample's (T, C) log-probabilities."""
        T, C = log_probs_2d.shape
        # Map prefix tuple -> (prob_blank, prob_non_blank) in log space
        neg_inf = -math.inf
        beams = {(): (0.0, neg_inf)}

        def log_add(a: float, b: float) -> float:
            if a == neg_inf:
                return b
            if b == neg_inf:
                return a
            if a > b:
                return a + math.log1p(math.exp(b - a))
            return b + math.log1p(math.exp(a - b))

        for t in range(T):
            next_beams = defaultdict(lambda: (neg_inf, neg_inf))
            # Prune candidate characters per timestep to top-k for speed
            top_k = min(C, max(beam_width * 2, 10))
            top_indices = np.argpartition(log_probs_2d[t], -top_k)[-top_k:]

            for prefix, (p_b, p_nb) in beams.items():
                p_total = log_add(p_b, p_nb)
                for c in top_indices:
                    c_int = int(c)
                    p = float(log_probs_2d[t, c_int])
                    if c_int == self.blank_idx:
                        nb_b, nb_nb = next_beams[prefix]
                        next_beams[prefix] = (log_add(nb_b, p_total + p), nb_nb)
                    else:
                        end_t = prefix[-1] if prefix else None
                        new_prefix = prefix + (c_int,)
                        if c_int == end_t:
                            # Repeated char: stay on same prefix from non-blank
                            nb_b, nb_nb = next_beams[prefix]
                            next_beams[prefix] = (nb_b, log_add(nb_nb, p_nb + p))
                            # Extend only from blank path
                            eb_b, eb_nb = next_beams[new_prefix]
                            next_beams[new_prefix] = (eb_b, log_add(eb_nb, p_b + p))
                        else:
                            eb_b, eb_nb = next_beams[new_prefix]
                            next_beams[new_prefix] = (eb_b, log_add(eb_nb, p_total + p))

            # Keep top beam_width prefixes
            sorted_beams = sorted(
                next_beams.items(),
                key=lambda kv: log_add(kv[1][0], kv[1][1]),
                reverse=True,
            )
            beams = dict(sorted_beams[:beam_width])

        best_prefix, (p_b, p_nb) = max(
            beams.items(), key=lambda kv: log_add(kv[1][0], kv[1][1])
        )
        best_log_prob = log_add(p_b, p_nb)
        text = "".join(self.idx_to_char[i] for i in best_prefix if i in self.idx_to_char).strip()
        confidence = math.exp(best_log_prob / max(1, len(best_prefix)))
        return text, float(min(max(confidence, 0.0), 1.0))

    def decode_logits_beam(
        self, logits: np.ndarray, beam_width: int = 5
    ) -> List[Tuple[str, float]]:
        """Decode (B, T, C) raw logits using log-softmax + CTC prefix beam search."""
        shifted = logits - np.max(logits, axis=-1, keepdims=True)
        log_probs = shifted - np.log(np.sum(np.exp(shifted), axis=-1, keepdims=True))
        return [
            self.decode_log_probs_beam(log_probs[i], beam_width=beam_width)
            for i in range(log_probs.shape[0])
        ]
