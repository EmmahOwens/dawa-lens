# Unified AI-Tells Pattern Catalog

Merged from Wikipedia's *Signs of AI Writing* (`blader/humanizer`), `SlopMonster`, `hardikpandya/stop-slop`, `stephenturner/skill-deslop`, `petergyang/no-ai-slop`, and `SalZaki/antislop`.

---

## 1. High-Frequency AI Vocabulary (Replace with Plain Words)

| AI Tell | Plain / Engineering Replacement |
| :--- | :--- |
| delve / delve into | examine, analyze, study, inspect |
| leverage / harness / utilize | use, apply, run on |
| robust / resilient (overused) | reliable, stable, fault-tolerant (be specific) |
| seamless / seamlessly | smooth, direct, without manual steps (or cut) |
| comprehensive / exhaustive | full, detailed, covering X and Y |
| holistic / systemic | full-stack, end-to-end, structural (or cut) |
| pivotal / crucial / paramount | important, primary, required, key |
| underscore / highlight / showcase | show, confirm, demonstrate, indicate |
| foster / empower / elevate | support, enable, improve |
| streamline / supercharge / optimize (vague) | speed up, simplify, reduce steps |
| transformative / game-changing / revolutionary | major, measurable, practical (quantify it) |
| cutting-edge / state-of-the-art (unverified) | recent, modern, current (cite benchmark) |
| myriad / plethora | many, several, dozens of |
| realm / landscape / tapestry / ecosystem (filler) | field, domain, setting, environment |
| meticulous / rigorous (self-praising) | structured, systematic (show the method instead) |
| bespoke / curated / crafted | custom, selected, compiled |
| testament to / beacon of | evidence of, example of |
| embark on / navigate | begin, address, handle |

---

## 2. Academic & Engineering Proposal AI Slop

LLMs writing university theses and proposals fall into distinct scholarly clichés:

| Academic AI Cliché | Better Human Academic Phrasing |
| :--- | :--- |
| "constitutes a severe public health challenge" | "remains a major public health problem" |
| "This chapter introduces / articulates / delineates / synthesizes..." | "This chapter covers / defines / compares..." (or skip the meta-intro!) |
| "Understanding the intersection of X and Y is essential for..." | Cut the throat-clearing; start with the concrete technical constraint. |
| "is compounded by / exacerbated by" (used repeatedly) | "worsens because of", "is complicated by" |
| "in the absence of an interoperable infrastructure" | "without shared electronic records" |
| "serves as a / acts as a" | "is a" |
| "it is important to note that / it is worth noting that" | Delete entirely; state the fact. |
| "plays a direct/pivotal/crucial role in addressing" | "directly addresses" or "helps reduce" |
| "Together, these components establish a disciplined roadmap..." | Cut closing fluff; end on the actual deliverable or next chapter link. |
| "The study seeks to address..." | "This study answers..." or "Four research questions guide this work:" |
| Overuse of `Furthermore,`, `Moreover,`, `Additionally,` at paragraph starts | Vary connectors or let logical progression link sentences without signpost adverbs. |

---

## 3. Formulaic Sentence Constructions

| Pattern | Example | Fix |
| :--- | :--- | :--- |
| Binary contrast (`not just X, but Y`) | "It is not just a reminder app, but a safety companion." | "The system schedules reminders and checks food-drug interactions." |
| Negative listing | "No cloud servers. No subscriptions. No lag." | "It runs locally on the phone with no subscription fees." |
| Self-answering question | "The result? Faster inference." | "Quantization cuts inference time by 60%." |
| Stacked hedging | "may potentially help to reduce" | "can reduce" or "reduces" |
| Throat-clearing opener | "In today's rapidly evolving digital health landscape..." | Delete; open with the specific Ugandan outpatient constraint. |
| Synonym cycling | Referring to the app as *application*, *platform*, *ecosystem*, *companion*, *tool*, *artifact* in one paragraph | Pick 1–2 consistent terms (*system*, *application*, *model*). |
| Rule-of-three padding | "accurate, efficient, and scalable" / "fast, lightweight, and reliable" | Keep only the 1–2 measurable properties you actually test. |

---

## 4. False Agency (Inanimate Subjects Doing Human Verbs)

Avoid making chapters, tables, models, or datasets "articulate", "boast", "seek", "grapple with", or "underscore":

- **Bad:** "Chapter 2 articulates the theoretical framework and underscores the gap."
- **Good:** "Chapter 2 reviews related studies and defines the research gap."
- **Bad:** "Table 3.1 synthesizes the engineering specifications."
- **Good:** "Table 3.1 lists the system specifications."
- **Bad:** "The dataset grapples with handwriting variability."
- **Good:** "Handwriting styles vary widely across clinicians in the dataset."

---

## 5. Punctuation & Rhythm Tells

1. **Em-dashes (`—` and LaTeX `---`):** LLMs use paired em-dashes for parenthetical asides in almost every paragraph. Replace with commas, parentheses, colons, or two separate sentences.
2. **Stacked compound modifiers:** Avoid piling 3+ hyphenated modifiers before a noun (*"offline-first, edge-native, context-resilient, low-resource architecture"* → *"an offline-first edge architecture built for low-resource clinics"*).
3. **Metronomic sentence length:** If every sentence in a paragraph is 22–28 words long, break one into a crisp 10-word claim and tighten the rest.
4. **Bold-lead bullet monotony:** Avoid turning every single paragraph into bold-header bullet lists (`\textbf{Label:} ...`) when concise prose reads more naturally. Use lists only for genuine enumerations, objectives, or parallel specs.
