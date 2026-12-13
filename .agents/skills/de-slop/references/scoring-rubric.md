# De-Slop Scoring Rubric & Delivery Gate

Combines `hardikpandya/stop-slop` (50-point quantitative stop condition), `stephenturner/skill-deslop` (Academic Precision Rubric), and `SalZaki/antislop` (Mandatory Delivery Gate).

---

## Part A: Automated Audit Gate (`audit_slop.py`)

Run `python3 .agents/skills/de-slop/tools/audit_slop.py <path> --profile academic|general`.

| Category | Pass Criterion |
| :--- | :--- |
| 1. AI Vocabulary | 0 flagged hype/filler words (except quoted or justified domain terms) |
| 2. Academic AI Fluff | 0 flagged boilerplate scholarly clichés |
| 3. Formulaic Constructions | 0 binary contrasts, throat-clearers, or stacked hedges |
| 4. False Agency | 0 inanimate-object human-verb tells |
| 5. Punctuation & Em-Dashes | 0 em-dash crutches (`—` / `---`), 0 stacked 4+ hyphen compounds |
| 6. Rhythm & Transitions | Transition-spam ratio below threshold; varied sentence lengths; no robotic triads |
| 7. Evidence Hygiene (Advisory) | Every numeric claim is either cited, derived from system design, or marked as a target metric |

---

## Part B: 5-Dimension Editorial Rubric (Total /50)

Score each dimension from **1 (robotic/bloated)** to **10 (natural, crisp, domain-authentic)**:

1. **Directness (1–10):** Do paragraphs state facts and technical decisions immediately without throat-clearing, meta-commentary, or staged reveals?
2. **Rhythm & Economy (1–10):** Does sentence length vary naturally? Can any filler words, redundant adverbs, or duplicate summaries still be cut without losing meaning?
3. **Authenticity & Voice (1–10):** Does it read like a real engineer/researcher explaining their own work, free of LLM polish and synonym cycling?
4. **Precision & Meaning Fidelity (1–10):** Are all technical specifications, equations, citations, metrics, and domain terms-of-art accurate and untouched?
5. **Structural Restraint (1–10):** Are forced tricolons, em-dash crutches, false agency, and repetitive *Furthermore / Moreover / Additionally* transitions eliminated?

### Stop Condition (Mandatory Delivery Gate)
- **PASS:** Automated script clean (or all remaining flags explicitly justified) **AND** Rubric Total **≥ 40/50** with **no dimension < 7/10**.
- **REWRITE REQUIRED:** Any score **< 40/50** or any dimension **< 7/10** requires another targeted editing pass before finishing.
