---
name: de-slop
description: Detect and eliminate AI writing tells, inflated academic prose, structural cliches, and robotic cadence from Markdown, LaTeX, HTML, and plain text. Merges SlopMonster, blader/humanizer, hardikpandya/stop-slop, stephenturner/skill-deslop, petergyang/no-ai-slop, and SalZaki/antislop with an automated Python checker and dual scoring rubric. Trigger on /de-slop, "remove AI slop", "humanize this", "clean up AI writing", "audit prose for AI tells", or when polishing academic reports, theses, proposals, and technical docs.
---

# De-Slop: Unified Anti-AI Writing & Humanization Skill

Removes predictable LLM writing habits ("AI slop") while preserving exact technical meaning, citations, mathematical notation, and the author's voice.

Synthesizes six proven frameworks:
1. **SlopMonster** — deterministic script auditing, factual hygiene, evidence preservation.
2. **blader/humanizer** — Wikipedia *Signs of AI Writing* catalog, staging vs. stating, voice matching.
3. **hardikpandya/stop-slop** — 8 radical directness rules, false agency removal, 50-point stop condition.
4. **stephenturner/skill-deslop** — Precision Profile for scientific/academic/LaTeX prose, preserving legitimate terms-of-art.
5. **petergyang/no-ai-slop** — quote-first diagnosis, binary contrast removal, synonym-cycling elimination.
6. **SalZaki/antislop** — Hard Gates vs. Purpose-Gates + final Delivery Gate checklist.

---

## Step 1: Select the Operating Profile

Choose the profile matching the document before touching a single sentence:

| Profile | Use For | Key Behavior |
| :--- | :--- | :--- |
| **Precision (Academic / Engineering)** | Theses, research proposals, LaTeX papers, grants, technical specs, RFCs | Preserves legitimate domain terms-of-art (e.g., *edge inference*, *quantization*, *hyperkalemia*, *CTC loss*), formal register, and standard Methods passive voice where natural. Strips AI academic fluff (*underscores*, *delve*, *pivotal*, *comprehensive*, *furthermore, this chapter articulates...*), empty staging, false agency, and inflated significance. |
| **General (Web / Docs / Prose)** | READMEs, essays, blog posts, emails, landing pages | Enforces strict active voice, plain everyday words, tighter paragraphs, and direct address where appropriate. |

If the user supplies 1–3 paragraphs of their own writing, extract their sentence length distribution, preferred connectors, and punctuation habits and match them.

---

## Step 2: Run the Deterministic Audit Script

Always run the checker before editing to capture baseline tells. It handles `.tex`, `.md`, `.html`, `.txt`, and raw `--text`:

```bash
python3 .agents/skills/de-slop/tools/audit_slop.py path/to/file.tex --profile academic
python3 .agents/skills/de-slop/tools/audit_slop.py path/to/file.md --profile general
python3 .agents/skills/de-slop/tools/audit_slop.py report/chapters/ --profile academic
```

The checker audits seven deterministic categories:
1. **AI Vocabulary & Marketing Hype** (root-stemmed + exact matches)
2. **Academic AI Fluff** (inflated scholarly clichés like *plays a pivotal role*, *underscores the necessity*, *constitutes a severe*, *in the absence of*, *it is worth noting*)
3. **Formulaic Constructions** (*not just X, but Y*, *more than just*, throat-clearing openers, self-answering questions, stacked hedging)
4. **False Agency** (inanimate artifacts performing human verbs like *the data reveals*, *this chapter articulates*, *the framework underscores*, *the algorithm boasts*)
5. **Punctuation & Em-Dash Density** (em-dashes `—` / LaTeX `---`, stacked hyphenated modifiers, excessive semicolons)
6. **Rhythm & Structure** (forced tricolons, metronomic uniform sentence lengths, repeated consecutive paragraph/sentence openers, overused transitional adverbs *Furthermore / Moreover / Additionally*)
7. **Unverified Proof / Inflated Claims** (advisory check on unsourced numbers/impact claims)

---

## Step 3: Apply the Hard Gates & Editing Pass

Read [references/ai-tells-catalog.md](references/ai-tells-catalog.md) for the full replacement guide and [references/scoring-rubric.md](references/scoring-rubric.md) for the scoring gate.

### Hard Gates (Zero Tolerance Unless Quoted or Technically Required)
1. **Zero AI filler vocabulary:** Replace *delve, tapestry, pivotal, underscore, seamless, robust, comprehensive, holistic, leverage, foster, paradigm, streamline, transformative, cutting-edge, myriad, plethora, testament, realm, embark, revolutionize, empower, meticulous, paramount, systemic, salient*.
2. **Zero binary contrasts / staged reveals:** Kill *"not just X, but Y"*, *"more than just"*, *"it isn't X — it's Y"*, *"the result? ..."*, *"crucially, ..."*. State the actual claim directly.
3. **Zero em-dash (`—` / `---`) abuse:** In General profile, ban em-dashes completely. In Academic/LaTeX profile, eliminate `---` / `—` parenthetical crutches and rewrite using commas, parentheses, or two clean sentences (max 0–1 per long chapter, only if structurally unavoidable).
4. **Zero false agency:** Do not write *"This chapter articulates..."*, *"The study seeks to address..."*, *"The table synthesizes..."*, *"The data highlights..."*. Write plainly: *"Chapter 2 reviews..."*, *"This study addresses..."*, *"Table 2 compares..."*, *"Results show..."*.
5. **Kill throat-clearing & meta-signposting:** Delete empty chapter intros/summaries that announce what the reader is about to read or just read without adding facts (*"This section delves into..."*, *"Understanding the intersection of X and Y is essential for..."*, *"Together, these components establish a disciplined roadmap..."*).
6. **Break forced triads and synonym cycling:** Do not force every sentence into 3-adjective lists (`fast, reliable, and scalable`) or rotate 4 synonyms for the same noun (*application → platform → ecosystem → tool → artifact*). Call a thing by one clear name.
7. **Vary sentence length organically:** Mix concise direct statements (8–14 words) with substantive technical sentences (18–28 words). Never let 4+ consecutive sentences share the same length or syntactic template.
8. **Protect facts, citations, and LaTeX syntax:** Never alter `\cite{}`, `\ref{}`, `\label{}`, mathematical formulas, dataset metrics, or verified clinical facts. Never invent statistics, citations, or sample sizes.

### Three-Stage Editorial Order
1. **Purpose & Structure:** Cut redundant meta-intros, duplicate summaries, and throat-clearing paragraphs. Lead each section with concrete technical substance.
2. **Meaning, Agency & Evidence:** Replace false agency with plain subjects, cut unsupported superlatives (*alarming, severe, exhaustive, revolutionary*), and keep every claim proportionate to its evidence.
3. **Wording, Cadence & Polish:** Clear every flagged word/shape from the audit script, smooth sentence transitions without spamming *Furthermore / Moreover / Additionally*, and read paragraphs aloud mentally to verify natural human cadence.

---

## Step 4: Score Against the Dual Rubric (Delivery Gate)

Evaluate the edited text using [references/scoring-rubric.md](references/scoring-rubric.md):
- **Re-run `audit_slop.py`** — target **0 Hard Gate violations** (score 7/7 or report any justified technical exception).
- **Rate the 5 dimensions (1–10 each, total /50):**
  - *Directness* (statements vs. announcements/staging)
  - *Rhythm & Economy* (varied sentence length, zero padding)
  - *Authenticity & Voice* (reads like a real domain engineer/researcher)
  - *Precision & Meaning Fidelity* (facts, citations, terms-of-art intact)
  - *Structural Restraint* (no forced triads, no em-dash crutches, no transition spam)
- **Stop Condition:** Total score must be **≥ 40/50** (and no single dimension below **7/10**). If below threshold, run a second targeted rewrite pass before delivering.

---

## Output Expectations

- Save or return the cleaned text cleanly without conversational wrappers.
- Provide a brief **De-Slop Audit Summary** showing: before/after script violations, key patterns removed, rubric score (/50), and any intentional technical exceptions kept.
- Never claim the edit guarantees passing a probabilistic AI detector; verify human readability and factual accuracy directly.
