"""Uganda Essential Medicines List (EMLU) lexicon, Jaro-Winkler matcher, and East African
prescription schedule parser.

Mirrors the Rust `libdawa_search.so` (`rust/src/search.rs` & `rust/src/interaction.rs`)
behavior in Python and parses Ugandan/East African dosing shorthand (`2x3`, `3x1`, `1x2`,
`1/2x2`, `BD`, `TDS`, `OD`, `1+0+1`, `5/7`, `x7/7`, `2/52`, `500mg`) into structured
offline reminder schedules with human-readable confirmation prompts.
"""
from __future__ import annotations

import re
from typing import Any, Dict, List, Optional, Sequence, Tuple

# Representative Uganda Essential Medicines List (EMLU) + common local brand/generic names
UGANDA_EMLU_DRUGS: Tuple[str, ...] = (
    # Antimalarials
    "Artemether-Lumefantrine", "Coartem", "Artesunate", "Quinine", "Sulfadoxine-Pyrimethamine",
    "Fansidar", "Dihydroartemisinin-Piperaquine", "Duo-Cotecxin",
    # Antibiotics
    "Amoxicillin", "Amoxicillin-Clavulanate", "Augmentin", "Ampicillin", "Ampiclox",
    "Azithromycin", "Cefixime", "Ceftriaxone", "Cefuroxime", "Cephalexin",
    "Ciprofloxacin", "Cloxacillin", "Cotrimoxazole", "Doxycycline", "Erythromycin",
    "Flucloxacillin", "Gentamicin", "Levofloxacin", "Metronidazole", "Flagyl",
    "Nitrofurantoin", "Penicillin", "Tetracycline", "Tinidazole",
    # Antihypertensives & Cardiovascular
    "Amlodipine", "Atenolol", "Atorvastatin", "Bisoprolol", "Captopril",
    "Carvedilol", "Enalapril", "Furosemide", "Hydrochlorothiazide", "Lisinopril",
    "Losartan", "Methyldopa", "Nifedipine", "Propranolol", "Spironolactone",
    "Telmisartan", "Valsartan", "Warfarin", "Clopidogrel", "Aspirin",
    # Antidiabetics
    "Metformin", "Glibenclamide", "Gliclazide", "Glimepiride", "Insulin",
    # HIV / TB (Uganda MoH first-line regimens)
    "Dolutegravir", "Efavirenz", "Lamivudine", "Tenofovir", "Zidovudine",
    "Nevirapine", "Isoniazid", "Rifampicin", "Pyrazinamide", "Ethambutol",
    # Analgesics & NSAIDs
    "Paracetamol", "Panadol", "Acetaminophen", "Ibuprofen", "Brufen",
    "Diclofenac", "Meloxicam", "Naproxen", "Indomethacin", "Tramadol", "Celecoxib",
    # GI / Respiratory / Allergy / Antifungals / Supplements
    "Omeprazole", "Esomeprazole", "Pantoprazole", "Ranitidine", "Magnesium Trisilicate",
    "Salbutamol", "Prednisolone", "Dexamethasone", "Hydrocortisone", "Montelukast",
    "Cetirizine", "Chlorpheniramine", "Loratadine", "Fexofenadine", "Promethazine",
    "Fluconazole", "Ketoconazole", "Clotrimazole", "Nystatin", "Griseofulvin",
    "Albendazole", "Mebendazole", "Ferrous Sulfate", "Folic Acid", "Zinc Sulfate",
    "Oral Rehydration Salts", "Vitamin B Complex", "Multivitamin", "Calcium Carbonate",
    "Baclofen", "Clonazepam", "Carbamazepine", "Phenytoin", "Amitriptyline",
)

# Latin & clinical shorthand -> (times_per_day, interval_hours, default_slots, label)
DOSAGE_SHORTHAND_SPECS: Dict[str, Tuple[Optional[int], Optional[int], List[str], str]] = {
    "OD": (1, 24, ["morning"], "once daily"),
    "BD": (2, 12, ["morning", "evening"], "twice daily"),
    "BID": (2, 12, ["morning", "evening"], "twice daily"),
    "TDS": (3, 8, ["morning", "afternoon", "night"], "3 times daily"),
    "TID": (3, 8, ["morning", "afternoon", "night"], "3 times daily"),
    "QID": (4, 6, ["morning", "noon", "evening", "night"], "4 times daily"),
    "QDS": (4, 6, ["morning", "noon", "evening", "night"], "4 times daily"),
    "STAT": (1, None, ["now"], "immediately (single dose)"),
    "PRN": (None, None, [], "as needed"),
    "NOCTE": (1, 24, ["night"], "once daily at night"),
    "MANE": (1, 24, ["morning"], "once daily in the morning"),
}

DOSAGE_SHORTHAND_MAP: Dict[str, str] = {k: v[3] for k, v in DOSAGE_SHORTHAND_SPECS.items()}


def jaro_winkler_similarity(s1: str, s2: str, prefix_weight: float = 0.1) -> float:
    """Compute Jaro-Winkler similarity in [0.0, 1.0] (matches Rust `strsim::jaro_winkler`)."""
    a = s1.lower().strip()
    b = s2.lower().strip()
    if a == b:
        return 1.0
    len_a, len_b = len(a), len(b)
    if len_a == 0 or len_b == 0:
        return 0.0

    match_dist = max(0, max(len_a, len_b) // 2 - 1)
    a_matches = [False] * len_a
    b_matches = [False] * len_b

    matches = 0
    for i in range(len_a):
        start = max(0, i - match_dist)
        end = min(i + match_dist + 1, len_b)
        for j in range(start, end):
            if b_matches[j] or a[i] != b[j]:
                continue
            a_matches[i] = True
            b_matches[j] = True
            matches += 1
            break

    if matches == 0:
        return 0.0

    transpositions = 0
    k = 0
    for i in range(len_a):
        if not a_matches[i]:
            continue
        while not b_matches[k]:
            k += 1
        if a[i] != b[k]:
            transpositions += 1
        k += 1

    jaro = (
        matches / len_a + matches / len_b + (matches - transpositions / 2.0) / matches
    ) / 3.0

    prefix = 0
    for ch_a, ch_b in zip(a, b):
        if ch_a == ch_b and prefix < 4:
            prefix += 1
        else:
            break

    return float(jaro + prefix * prefix_weight * (1.0 - jaro))


def match_lexicon(
    raw_text: str,
    lexicon: Sequence[str] = UGANDA_EMLU_DRUGS,
    threshold: float = 0.78,
) -> Tuple[str, float]:
    """Snap noisy CTC text to the closest canonical drug if similarity >= threshold."""
    cleaned = raw_text.strip()
    if not cleaned:
        return "", 0.0

    best_word = cleaned
    best_score = 0.0
    for entry in lexicon:
        score = jaro_winkler_similarity(cleaned, entry)
        if score > best_score:
            best_score = score
            best_word = entry

    if best_score >= threshold:
        return best_word, best_score
    return cleaned, best_score


def _default_slots_for_freq(times_per_day: Optional[int]) -> List[str]:
    if times_per_day == 1:
        return ["morning"]
    if times_per_day == 2:
        return ["morning", "evening"]
    if times_per_day == 3:
        return ["morning", "afternoon", "night"]
    if times_per_day == 4:
        return ["morning", "noon", "evening", "night"]
    return []


def _format_qty(qty: float) -> str:
    if qty == 0.5:
        return "half a tablet"
    if qty == 1.0:
        return "1 tablet"
    if qty.is_integer():
        return f"{int(qty)} tablets"
    return f"{qty:g} tablets"


def parse_dosage_shorthand(text: str) -> Dict[str, Any]:
    """Parse East African prescription shorthand into structured offline schedule fields.

    Supports:
      - Strength: `500mg`, `250 mg`, `1g`, `5ml`, `100mcg`
      - East African AxB notation: `2x3` (2 tablets, 3 times daily), `3x1`, `1x2`, `1/2x2`
      - Morning+Afternoon+Evening notation: `1+0+1`, `1+1+1`, `2+0+2`
      - Clinical abbreviations: `OD`, `BD`, `BID`, `TDS`, `TID`, `QID`, `QDS`, `STAT`, `PRN`, `NOCTE`, `MANE`
      - Commonwealth duration fractions: `5/7` or `x5/7` (5 days), `2/52` (14 days), `1/12` (30 days)
    """
    strength_match = re.search(r"\b(\d+(?:\.\d+)?)\s*(mg|mcg|g|ml|iu)\b", text, re.I)
    strength = f"{strength_match.group(1)}{strength_match.group(2).lower()}" if strength_match else None

    # Duration: e.g., x5/7, 5/7 (days), 2/52 (weeks), 1/12 (months), or "5 days"
    duration_days: Optional[int] = None
    dur_frac = re.search(r"(?:^|[\s,xX\*])(\d{1,2})\s*/\s*(7|52|12)\b", text)
    dur_word = re.search(r"\b(\d{1,2})\s*(days?|weeks?|wks?)\b", text, re.I)
    if dur_frac:
        num, unit = int(dur_frac.group(1)), int(dur_frac.group(2))
        if unit == 7:
            duration_days = num
        elif unit == 52:
            duration_days = num * 7
        elif unit == 12:
            duration_days = num * 30
    elif dur_word:
        num = int(dur_word.group(1))
        duration_days = num * 7 if dur_word.group(2).lower().startswith("w") else num

    dose_qty: Optional[float] = None
    times_per_day: Optional[int] = None
    interval_hours: Optional[int] = None
    slots: List[str] = []
    frequency_label: Optional[str] = None
    shorthand_code: Optional[str] = None

    # 1. Check Morning+Afternoon+Evening notation (`1+0+1`, `1+1+1`, `2+0+2`)
    plus_match = re.search(r"\b(\d+)\s*\+\s*(\d+)\s*\+\s*(\d+)\b", text)
    # 2. Check East African AxB notation (`2x3`, `3x1`, `1/2x2`, `2 x 3`)
    axb_match = re.search(r"\b(1/2|\d+(?:\.\d+)?)\s*[xX\*]\s*([1-6])(?!\s*/)\b", text)
    # 3. Check Latin/clinical frequency codes (`OD`, `BD`, `TDS`, etc.)
    abbr_match = re.search(
        r"\b(OD|BD|BID|TDS|TID|QID|QDS|STAT|PRN|NOCTE|MANE)\b", text, re.I
    )

    if plus_match:
        m_val, a_val, e_val = int(plus_match.group(1)), int(plus_match.group(2)), int(plus_match.group(3))
        active = [(name, val) for name, val in (("morning", m_val), ("afternoon", a_val), ("evening", e_val)) if val > 0]
        slots = [name for name, _ in active]
        times_per_day = len(active)
        dose_qty = float(active[0][1]) if active else None
        interval_hours = (24 // times_per_day) if times_per_day and times_per_day > 0 else None
        shorthand_code = f"{m_val}+{a_val}+{e_val}"
        if times_per_day > 0 and dose_qty is not None:
            frequency_label = f"{_format_qty(dose_qty)}, {times_per_day}x daily ({', '.join(slots)})"
    elif axb_match:
        raw_qty = axb_match.group(1)
        dose_qty = 0.5 if raw_qty == "1/2" else float(raw_qty)
        times_per_day = int(axb_match.group(2))
        interval_hours = max(1, 24 // times_per_day)
        slots = _default_slots_for_freq(times_per_day)
        shorthand_code = f"{raw_qty}x{times_per_day}"
        freq_words = {1: "once daily", 2: "twice daily"}.get(times_per_day, f"{times_per_day} times daily")
        frequency_label = f"{_format_qty(dose_qty)}, {freq_words} (every {interval_hours}h)"
    elif abbr_match:
        code = abbr_match.group(1).upper()
        times_per_day, interval_hours, slots, desc = DOSAGE_SHORTHAND_SPECS[code]
        shorthand_code = code
        frequency_label = f"{code} ({desc})"

    parts = []
    if strength:
        parts.append(strength)
    if frequency_label:
        parts.append(frequency_label)
    if duration_days is not None:
        parts.append(f"for {duration_days} days")
    confirmation_prompt = " — ".join(parts) if parts else None

    return {
        "strength": strength,
        "frequency": frequency_label,  # backward-compatible key
        "shorthand_code": shorthand_code,
        "dose_qty": dose_qty,
        "times_per_day": times_per_day,
        "interval_hours": interval_hours,
        "duration_days": duration_days,
        "slots": slots,
        "confirmation_prompt": confirmation_prompt,
    }
