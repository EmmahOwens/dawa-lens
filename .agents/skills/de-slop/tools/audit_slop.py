#!/usr/bin/env python3
"""De-Slop Unified Prose & LaTeX AI-Tell Auditor.

Deterministic regex and cadence checker supporting .tex (LaTeX), .md, .html,
.txt, directories, and --text. Merges checks from SlopMonster, blader/humanizer,
hardikpandya/stop-slop, stephenturner/skill-deslop, petergyang/no-ai-slop, and
SalZaki/antislop.

Usage:
    python3 audit_slop.py report/chapters/01_introduction.tex --profile academic
    python3 audit_slop.py report/chapters/ --profile academic
    python3 audit_slop.py README.md --profile general
    python3 audit_slop.py --text "This chapter meticulously delves into..."
"""
import argparse
import html as _html
import os
import re
import statistics
import sys
from pathlib import Path

# 1. Core AI hype & filler vocabulary (root-stemmed)
VOCAB_ROOT = [
    "delve", "leverage", "seamless", "elevate", "unlock", "unleash",
    "empower", "streamline", "cutting-edge", "game-changer", "game-changing",
    "revolutionize", "revolutionise", "transformative", "holistic",
    "synergy", "synergies", "paradigm", "bespoke", "meticulous", "tapestry",
    "testament", "beacon", "unparalleled", "supercharge", "turbocharge",
    "effortless", "next-level", "pivotal", "foster", "showcase", "compelling",
    "world-class", "best-in-class", "paramount", "underscore", "myriad",
    "plethora", "exhaustive", "systemic", "salient", "multifaceted",
    "intricate", "indispensable", "unprecedented", "groundbreaking",
]

# General-profile extra words (allowed sparingly in academic only if technical)
VOCAB_GENERAL_ONLY = [
    "robust", "comprehensive", "intuitive", "innovate", "transformation",
]

VOCAB_EXACT = [
    "crafted", "curated", "harnessing", "harness the power", "journey",
    "realm", "landscape", "navigate the", "in the world of", "in today's",
    "ever-evolving", "fast-paced", "look no further", "dive in", "let's dive",
    "deep dive", "embark", "unlock the power", "buckle up", "secret sauce",
    "level up", "state-of-the-art", "spearhead", "bolster",
]

# 2. Academic & thesis AI clichés
ACADEMIC_FLUFF = [
    (r"\bconstitutes?\s+a\s+(?:severe|critical|alarming|major|pressing)\b",
     "inflated academic framing ('constitutes a severe...')"),
    (r"\bplays?\s+a\s+(?:direct|pivotal|crucial|vital|key|central)\s+role\b",
     "wordy 'plays a ... role' cliché"),
    (r"\bit\s+is\s+(?:important|worth|essential|crucial)\s+to\s+note\b",
     "throat-clearing ('it is important/worth to note')"),
    (r"\bin\s+the\s+absence\s+of\b",
     "wordy 'in the absence of' (prefer 'without')"),
    (r"\bserves?\s+as\s+a\b",
     "wordy 'serves as a' (prefer 'is a' or direct verb)"),
    (r"\bunderstanding\s+the\s+intersection\s+of\b",
     "generic academic throat-clearing opener"),
    (r"\btogether,\s+these\s+\w+\s+(?:components|elements|findings|methods)\b",
     "formulaic closing summary ('Together, these ...')"),
    (r"\balarming\s+public\s+health\s+crisis\b",
     "inflated crisis rhetoric"),
    (r"\bdisciplined\s+(?:engineering\s+)?roadmap\b",
     "AI closing cliché ('disciplined roadmap')"),
    (r"\bpocket-sized\s+\w+\s+companion\b",
     "promotional metaphor in academic prose"),
    (r"\btransforms?\s+any\s+standard\b",
     "promotional phrasing ('transforms any standard...')"),
    (r"\bfirmly\s+committed\s+to\b",
     "boilerplate pledge phrasing"),
    (r"\bexacerbated\s+by\b",
     "overused AI academic participle ('exacerbated by')"),
    (r"\bcompounded\s+by\b",
     "overused AI academic participle ('compounded by')"),
    (r"\bprecipitates?\b",
     "over-dramatic academic verb ('precipitates')"),
]

# 3. Formulaic constructions (SlopMonster + stop-slop + no-ai-slop)
_NEG_JUST = r"(?:\bnot|n['’]t)\s+(?:just|only|merely|simply)\b"
_XY_TAIL = r"[^!?]{0,80}?[,.]\s*(?:it|this|that|they|we|you|he|she|i)\b"

CONSTRUCTIONS = [
    (_NEG_JUST + r"[^.!?]{0,80}\bbut\b", "binary contrast ('not just X, but Y')"),
    (_NEG_JUST + _XY_TAIL, "binary contrast ('not just X, it's Y')"),
    (r"\bwhether\s+you(?:'?re| are)\b[^.!?]{0,40}\bor\b", "'whether you're X or Y' opener"),
    (r"\bmore\s+than\s+just\b", "'more than just' framing"),
    (r"\b(that|this)(?:'?s| is)\s+where\b[^.!?]{0,30}\bcomes?\s+in\b", "'that's where X comes in'"),
    (r"\bsay\s+goodbye\s+to\b", "'say goodbye to' cliché"),
    (r"\bimagine\s+(?:a|an|the)\b", "'imagine a...' opener"),
    (r"\bin\s+conclusion\b|\bto\s+sum\s+up\b", "formulaic essay summary"),
    (r"\bwhen\s+it\s+comes\s+to\b", "'when it comes to' filler"),
    (r"\bat\s+the\s+end\s+of\s+the\s+day\b", "'at the end of the day' filler"),
    (r"\bthe\s+(?:key|truth)\s+is\b", "throat-clearing opener"),
    (r"\bhelps?\s+you\s+to\b|\bcan\s+help\s+you\b", "hedged benefit ('helps you to...')"),
    (r"\b(?:may|could|might)\s+(?:potentially|possibly)\b", "stacked hedging"),
    (r"\bvery\s+unique\b|\bquite\s+literally\b", "intensifier padding"),
    (r"\bhere'?s\s+the\s+thing\b|\blet'?s\s+break\s+(?:it|this)\s+down\b|\bthe\s+best\s+part\b",
     "conversational throat-clearing"),
    (r"\bthe\s+(?:result|answer|catch|kicker|upshot)\?\s", "self-answering question"),
]

# 4. False agency (inanimate objects doing human rhetorical verbs)
FALSE_AGENCY = [
    (r"\b(?:this|the)\s+(?:chapter|section|paper|proposal|study|report|thesis|framework|table|figure)\s+"
     r"(?:articulates|delineates|synthesizes|underscores|grapples|boasts|seeks\s+to|endeavors|highlights)\b",
     "false agency on document/table/figure"),
    (r"\b(?:the\s+)?(?:data|model|algorithm|architecture|system|pipeline)\s+"
     r"(?:boasts|tells\s+us|speaks\s+to|underscores|champions|navigates)\b",
     "false agency on technical artifact"),
]

COMPOUND_RE = re.compile(r"\b[a-z]{2,}-[a-z]{2,}(?:-[a-z]{2,})*\b", re.I)
TRANSITION_ADVERBS = re.compile(
    r"(?:^|[.!?]\s+)(?:furthermore|moreover|additionally|consequently|subsequently|nevertheless),",
    re.I,
)
TRICOLON_RE = re.compile(
    r"\b[a-z]{4,},\s+[a-z]{4,},\s+and\s+[a-z]{4,}\b",
    re.I,
)


def _root_pattern(word: str) -> str:
    root = re.sub(r"(ed|ing|ly|e)$", "", word)
    if len(root) < 4:
        return rf"(?<!\w){re.escape(word)}(?!\w)"
    return rf"(?<!\w){re.escape(root)}(?:e|es|ed|ing|ion|ions|ional|ive|al|ally|s|ly|ness)?(?!\w)"


def normalise(text: str) -> str:
    text = text.replace("\u2011", "-").replace("\xa0", " ").replace("\u2019", "'")
    text = text.replace("\u201c", '"').replace("\u201d", '"')
    return re.sub(r"\s+", " ", text).strip()


def extract_latex_prose(tex: str) -> str:
    """Strip LaTeX markup while keeping visible prose and converting --- to em-dash."""
    # Remove comments (unescaped %)
    tex = re.sub(r"(?<!\\)%.*$", "", tex, flags=re.M)
    # Remove preamble if full document
    if r"\begin{document}" in tex:
        tex = tex.split(r"\begin{document}", 1)[1]
    if r"\end{document}" in tex:
        tex = tex.split(r"\end{document}", 1)[0]
    # Remove environments that are pure layout/diagrams/math/bib
    for env in ("tikzpicture", "equation", "align", "gather", "verbatim", "lstlisting", "abbreviations"):
        tex = re.sub(rf"\\begin\{{{env}\*?\}}.*?\\end\{{{env}\*?\}}", " . ", tex, flags=re.S)
    # Keep captions & prose, turn table cells and list items into separate sentences
    tex = re.sub(r"\\(?:cite|ref|eqref|pageref|label|url|bibliography|bibliographystyle|input|includegraphics)(?:\[[^\]]*\])?\{[^}]*\}", " ", tex)
    tex = re.sub(r"\\(?:documentclass|usepackage|setlist|makeatletter|makeatother|vspace|hspace|setlength|centering|footnotesize|scriptsize|small|normalsize|toprule|midrule|bottomrule|hline|newline|noindent|frontmatterstart|mainmatterstart|makecoverpage|maketitlepage|makedeclaration|makeapproval|tableofcontents|listoffigures|listoftables)\b(?:\[[^\]]*\])?(?:\{[^}]*\})*", " ", tex)
    # Remove inline math $...$ and \[...\]
    tex = re.sub(r"\$\$.*?\$\$", " x ", tex, flags=re.S)
    tex = re.sub(r"\\\[.*?\\\]", " x ", tex, flags=re.S)
    tex = re.sub(r"\$[^$\n]+\$", " x ", tex)
    # Convert LaTeX em-dash --- to unicode em-dash BEFORE stripping commands
    tex = tex.replace("---", "—")
    # Convert en-dash -- to hyphen
    tex = tex.replace("--", "-")
    # Convert section/chapter/item/table separators to sentence breaks
    tex = re.sub(r"\\(?:chapter|section|subsection|subsubsection|paragraph)\*?\{([^}]*)\}", r" . \1 . ", tex)
    tex = re.sub(r"\\item(?:\[[^\]]*\])?", " . ", tex)
    tex = re.sub(r"\\\\|&", " . ", tex)
    # Unwrap simple text formatting commands (\textbf{x}, \textit{x}, \texttt{x}, \emph{x})
    for _ in range(3):
        tex = re.sub(r"\\(?:textbf|textit|texttt|emph|text|caption)\{([^{}]*)\}", r" \1 ", tex)
    # Remove remaining begin/end environment tags and column specs
    tex = re.sub(r"\\begin\{[^}]+\}(?:\[[^\]]*\])?(?:\{[^}]*\})*", " . ", tex)
    tex = re.sub(r"\\end\{[^}]+\}", " . ", tex)
    # Strip remaining control sequences
    tex = re.sub(r"\\[a-zA-Z@]+\*?(?:\[[^\]]*\])?", " ", tex)
    tex = tex.replace("{", " ").replace("}", " ").replace("~", " ")
    return normalise(tex)


def extract_markdown_prose(md: str) -> str:
    md = re.sub(r"```.*?```", " ", md, flags=re.S)
    md = re.sub(r"!\[[^\]]*\]\([^)]*\)", " . ", md)
    md = re.sub(r"\[([^\]]*)\]\([^)]*\)", r"\1", md)
    md = re.sub(r"`[^`]*`", " it ", md)
    md = re.sub(r"~~.*?~~", " it ", md, flags=re.S)
    md = re.sub(r"^\s{0,3}#{1,6}\s*(.*)$", r" . \1 . ", md, flags=re.M)
    md = re.sub(r"\|", " . ", md)
    md = re.sub(r"^\s*(?:[-*+]|\d+\.)\s+", " . ", md, flags=re.M)
    md = re.sub(r"^\s*>\s?", " . ", md, flags=re.M)
    md = re.sub(r"[*_>]", " ", md)
    return normalise(md)


def extract_html_prose(raw: str) -> str:
    t = re.sub(r"<(script|style)\b.*?</\1>", " ", raw, flags=re.S | re.I)
    t = re.sub(r"<!--.*?-->", " ", t, flags=re.S)
    t = re.sub(r"<[^>]+>", " ", t)
    return normalise(_html.unescape(t))


def audit_text(text: str, profile: str = "academic") -> dict:
    hits = {
        "vocab": [],
        "academic_fluff": [],
        "constructions": [],
        "false_agency": [],
        "punctuation": [],
        "rhythm": [],
    }
    low = text.lower()

    vocab_list = list(VOCAB_ROOT)
    if profile == "general":
        vocab_list.extend(VOCAB_GENERAL_ONLY)

    for w in vocab_list:
        n = len(re.findall(_root_pattern(w), low))
        if n:
            hits["vocab"].append(f"{w} ({n}x)")

    for w in VOCAB_EXACT:
        n = len(re.findall(rf"(?<!\w){re.escape(w)}(?!\w)", low))
        if n:
            hits["vocab"].append(f"{w} ({n}x)")

    for pat, label in ACADEMIC_FLUFF:
        matches = re.findall(pat, low)
        if matches:
            hits["academic_fluff"].append(f"{label} ({len(matches)}x)")

    for pat, label in CONSTRUCTIONS:
        matches = re.findall(pat, low)
        if matches:
            hits["constructions"].append(f"{label} ({len(matches)}x)")

    for pat, label in FALSE_AGENCY:
        matches = re.findall(pat, low)
        if matches:
            hits["false_agency"].append(f"{label} ({len(matches)}x)")

    # Em-dashes
    em_count = text.count("—")
    if em_count > 0:
        hits["punctuation"].append(f"em-dash count = {em_count} (target: 0)")

    # Stacked hyphenated compounds in one sentence
    sentences = [s.strip() for s in re.split(r"(?<=[.!?])\s+", text) if len(s.split()) >= 4]
    for s in sentences:
        found = COMPOUND_RE.findall(s)
        if len(found) >= 4:
            hits["punctuation"].append(f"{len(found)} stacked hyphenated compounds: {', '.join(found[:4])}")

    # Semicolon density
    words = len(text.split())
    semicolons = text.count(";")
    if words > 0 and semicolons > max(4, words // 250):
        hits["punctuation"].append(f"semicolon-heavy ({semicolons} in {words} words)")

    # Transition adverb spam
    trans_matches = TRANSITION_ADVERBS.findall(text)
    if words >= 200 and len(trans_matches) > max(2, words // 350):
        hits["rhythm"].append(
            f"overused formal transition adverbs ({len(trans_matches)}x in {words} words)"
        )

    # Tricolons
    tricolons = TRICOLON_RE.findall(low)
    if len(tricolons) >= 3:
        hits["rhythm"].append(f"frequent 3-word lists/tricolons ({len(tricolons)}x): {', '.join(tricolons[:3])}")

    # Sentence-length variance check (only on prose chunks with >= 8 sentences)
    long_sentences = [len(s.split()) for s in sentences if len(s.split()) >= 6]
    if len(long_sentences) >= 8:
        stdev = statistics.stdev(long_sentences)
        if stdev < 4.0:
            hits["rhythm"].append(
                f"low sentence-length variance (stdev={stdev:.1f} words across {len(long_sentences)} sentences)"
            )

    return hits


def load_prose(path: Path) -> str:
    raw = path.read_text(encoding="utf-8", errors="replace")
    ext = path.suffix.lower()
    if ext == ".tex":
        return extract_latex_prose(raw)
    if ext in (".md", ".markdown"):
        return extract_markdown_prose(raw)
    if ext in (".html", ".htm"):
        return extract_html_prose(raw)
    return normalise(raw)


def report_file(label: str, text: str, profile: str) -> int:
    hits = audit_text(text, profile=profile)
    failed = [k for k, v in hits.items() if v]
    score = len(hits) - len(failed)
    status = "CLEAN" if not failed else "FLAGGED"
    print(f"\n[{status}] {label} — {score}/{len(hits)} categories clean ({len(text.split())} prose words)")
    for cat, items in hits.items():
        if items:
            print(f"  - {cat}:")
            for item in items:
                print(f"      * {item}")
    return len(failed)


def main() -> int:
    parser = argparse.ArgumentParser(description="Audit prose or LaTeX for AI writing tells.")
    parser.add_argument("target", nargs="?", help="File or directory path to audit")
    parser.add_argument("--text", help="Direct string to audit")
    parser.add_argument("--profile", choices=["academic", "general"], default="academic")
    args = parser.parse_args()

    if args.text:
        failures = report_file("--text", normalise(args.text), args.profile)
        return 1 if failures else 0

    if not args.target:
        parser.error("Provide a file/directory path or --text")

    target = Path(args.target)
    files = []
    if target.is_dir():
        for ext in ("*.tex", "*.md", "*.txt"):
            files.extend(sorted(target.glob(ext)))
    else:
        files = [target]

    total_failures = 0
    for f in files:
        prose = load_prose(f)
        total_failures += report_file(str(f), prose, args.profile)

    return 1 if total_failures else 0


if __name__ == "__main__":
    sys.exit(main())
