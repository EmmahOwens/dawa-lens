/**
 * DDInter 2.0 Curated Clinical Drug-Drug Interaction Engine + openFDA Label Cross-Check.
 * Replaces NLM's retired RxNav Drug Interaction API (/REST/interaction/list.json, discontinued Jan 2, 2024).
 */
import { fetchDrugLabel } from './openFdaService.js';
import { checkDuplicateTherapy } from './therapeuticDuplicationService.js';

const CANONICAL_CLASSES = [
  { id: 'nsaid', name: 'NSAID', terms: ['ibuprofen', 'brufen', 'diclofenac', 'naproxen', 'meloxicam', 'celecoxib', 'mefenamic', 'aspirin'] },
  { id: 'anticoagulant', name: 'Anticoagulant', terms: ['warfarin', 'heparin', 'rivaroxaban', 'apixaban', 'enoxaparin', 'coumadin'] },
  { id: 'antiplatelet', name: 'Antiplatelet', terms: ['clopidogrel', 'plavix'] },
  { id: 'ppi', name: 'PPI (CYP2C19)', terms: ['omeprazole', 'esomeprazole', 'nexium', 'losec'] },
  { id: 'raas_inhibitor', name: 'ACEi/ARB', terms: ['lisinopril', 'enalapril', 'ramipril', 'captopril', 'losartan', 'valsartan', 'telmisartan'] },
  { id: 'potassium_sparing', name: 'Potassium-Sparing Diuretic', terms: ['spironolactone', 'aldactone', 'amiloride', 'eplerenone'] },
  { id: 'insti_arv', name: 'Dolutegravir (INSTI)', terms: ['dolutegravir', 'dtg', 'tivicay', 'tld'] },
  { id: 'nrti_nephrotoxic', name: 'Tenofovir (TDF)', terms: ['tenofovir', 'tdf', 'viread', 'truvada', 'tld'] },
  { id: 'nnrti_inducer', name: 'Efavirenz (NNRTI)', terms: ['efavirenz', 'efv', 'sustiva', 'stocrin', 'atripla'] },
  { id: 'rifamycin_inducer', name: 'Rifampicin', terms: ['rifampicin', 'rifampin', 'rifadin', 'rhze'] },
  { id: 'biguanide', name: 'Metformin', terms: ['metformin', 'glucophage'] },
  { id: 'antimalarial_act', name: 'Artemether-Lumefantrine', terms: ['coartem', 'artemether', 'lumefantrine', 'lonart'] },
  { id: 'fluoroquinolone', name: 'Fluoroquinolone', terms: ['ciprofloxacin', 'levofloxacin', 'ofloxacin', 'moxifloxacin'] },
  { id: 'macrolide', name: 'Macrolide', terms: ['clarithromycin', 'erythromycin'] },
  { id: 'cardiac_glycoside', name: 'Digoxin', terms: ['digoxin', 'lanoxin'] },
  { id: 'cation_antacid', name: 'Calcium/Antacid/Zinc', terms: ['calcium', 'antacid', 'magnesium', 'aluminium', 'zinc'] },
  { id: 'iron_supplement', name: 'Iron Supplement', terms: ['ferrous', 'iron'] },
  { id: 'hormonal_contraceptive', name: 'Hormonal Contraceptive', terms: ['levonorgestrel', 'ethinylestradiol', 'microgynon', 'lofemenal', 'norethisterone'] },
  { id: 'lithium_salt', name: 'Lithium', terms: ['lithium', 'priadel', 'camcolit'] },
  { id: 'cyp_inducer_aed', name: 'Enzyme-Inducing AED', terms: ['carbamazepine', 'tegretol', 'phenytoin', 'dilantin', 'phenobarbital'] },
  { id: 'sedative', name: 'Benzodiazepine', terms: ['diazepam', 'valium', 'lorazepam', 'alprazolam'] },
  { id: 'opioid', name: 'Opioid', terms: ['tramadol', 'morphine', 'codeine'] },
];

const DDINTER_RULES = [
  { a: 'insti_arv', b: 'biguanide', severity: 'moderate', title: 'Elevated Metformin Exposure (OCT2 Inhibition)', desc: 'Dolutegravir inhibits renal OCT2/MATE1 transporters, increasing Metformin exposure and lactic acidosis risk.', advice: 'Limit Metformin to max 1,000 mg/day when co-administered with Dolutegravir and monitor glucose & renal function.', spacingHours: null },
  { a: 'insti_arv', b: 'rifamycin_inducer', severity: 'high', title: 'Reduced Dolutegravir Levels (HIV Failure Risk)', desc: 'Rifampicin induces UGT1A1/CYP3A4, cutting Dolutegravir exposure roughly in half.', advice: 'Double Dolutegravir to 50 mg TWICE daily during Rifampicin therapy and for 2 weeks after.', spacingHours: null },
  { a: 'nrti_nephrotoxic', b: 'nsaid', severity: 'high', title: 'Acute Kidney Injury Risk (TDF + NSAID)', desc: 'NSAIDs reduce renal blood flow and impair Tenofovir clearance, risking acute kidney injury.', advice: 'Prefer Paracetamol for routine pain relief while on TDF; monitor serum creatinine if NSAIDs are required.', spacingHours: null },
  { a: 'rifamycin_inducer', b: 'anticoagulant', severity: 'high', title: 'Severe Loss of Anticoagulation (Clot Risk)', desc: 'Rifampicin rapidly induces Warfarin metabolism, dropping INR and increasing stroke/clot risk.', advice: 'Monitor INR closely when starting or stopping Rifampicin.', spacingHours: null },
  { a: 'rifamycin_inducer', b: 'hormonal_contraceptive', severity: 'high', title: 'Hormonal Contraceptive Failure Risk', desc: 'Rifampicin accelerates hormone clearance, risking unintended pregnancy.', advice: 'Use a non-hormonal or backup barrier method during TB therapy and for 28 days afterward.', spacingHours: null },
  { a: 'insti_arv', b: 'cation_antacid', severity: 'high', title: 'Chelation Blocks Dolutegravir Absorption', desc: 'Polyvalent cations (Ca/Mg/Al/Zn) bind Dolutegravir in the gut and slash absorption.', advice: 'Take Dolutegravir at least 2h before or 6h after antacids or mineral supplements.', spacingHours: 6 },
  { a: 'insti_arv', b: 'iron_supplement', severity: 'moderate', title: 'Reduced Dolutegravir Absorption with Iron', desc: 'Iron chelates Dolutegravir when taken fasted.', advice: 'Take together WITH a meal, or separate by 2h before / 6h after.', spacingHours: 6 },
  { a: 'nnrti_inducer', b: 'antimalarial_act', severity: 'high', title: 'Reduced Coartem Efficacy', desc: 'Efavirenz induces CYP3A4, lowering Artemether-Lumefantrine levels by >50%.', advice: 'Administer Coartem with a fatty meal and monitor closely for recurrent fever.', spacingHours: null },
  { a: 'cardiac_glycoside', b: 'macrolide', severity: 'high', title: 'Digitalis Toxicity & Arrhythmia Risk', desc: 'Clarithromycin/Erythromycin inhibit P-gp and raise Digoxin concentrations sharply.', advice: 'Avoid co-administration or monitor pulse & serum Digoxin levels closely.', spacingHours: null },
  { a: 'antiplatelet', b: 'ppi', severity: 'moderate', title: 'Reduced Clopidogrel Activation', desc: 'Omeprazole/Esomeprazole inhibit CYP2C19 needed to activate Clopidogrel.', advice: 'Switch to Pantoprazole if acid suppression is required with Clopidogrel.', spacingHours: null },
  { a: 'raas_inhibitor', b: 'potassium_sparing', severity: 'high', title: 'Severe Hyperkalemia Risk', desc: 'Combining ACEi/ARB with Spironolactone markedly raises serum potassium.', advice: 'Monitor serum potassium and renal function closely; avoid potassium-rich salt substitutes.', spacingHours: null },
  { a: 'nsaid', b: 'anticoagulant', severity: 'high', title: 'Severe GI Hemorrhage Risk', desc: 'NSAIDs multiply bleeding risk when combined with anticoagulants.', advice: 'Avoid NSAIDs with anticoagulants unless clinically essential with gastroprotection.', spacingHours: null },
  { a: 'antimalarial_act', b: 'fluoroquinolone', severity: 'high', title: 'Additive QT Prolongation Risk', desc: 'Lumefantrine plus fluoroquinolones increase ventricular arrhythmia risk.', advice: 'Avoid combining unless no safer antibiotic exists; seek urgent care for palpitations or fainting.', spacingHours: null },
  { a: 'sedative', b: 'opioid', severity: 'high', title: 'Profound CNS & Respiratory Depression', desc: 'Benzodiazepines combined with opioids risk fatal slowed breathing and coma.', advice: 'Avoid co-prescription unless strictly supervised.', spacingHours: null },
  { a: 'lithium_salt', b: 'nsaid', severity: 'high', title: 'Lithium Toxicity Risk', desc: 'NSAIDs reduce renal Lithium clearance, raising toxic serum levels.', advice: 'Prefer Paracetamol; monitor serum Lithium if NSAIDs are unavoidable.', spacingHours: null },
  { a: 'lithium_salt', b: 'raas_inhibitor', severity: 'high', title: 'Elevated Lithium Levels', desc: 'ACEi/ARBs reduce renal Lithium excretion.', advice: 'Recheck serum Lithium 5–7 days after dose changes.', spacingHours: null },
  { a: 'cyp_inducer_aed', b: 'hormonal_contraceptive', severity: 'high', title: 'Reduced Contraceptive Protection', desc: 'Carbamazepine/Phenytoin induce hormone breakdown.', advice: 'Use an enzyme-inducer-safe contraceptive method or backup barrier.', spacingHours: null },
];

function matchClasses(medName) {
  const lower = String(medName || '').toLowerCase();
  const matched = new Set();
  for (const cls of CANONICAL_CLASSES) {
    if (cls.terms.some((t) => {
      if (t.length <= 3) {
        return new RegExp(`(?:^|[^a-z0-9-])${t}(?:[^a-z0-9-]|$)`, 'i').test(lower);
      }
      return lower.includes(t);
    })) {
      matched.add(cls.id);
    }
  }
  return matched;
}

/**
 * Evaluates a medication list against curated DDInter 2.0 rules, therapeutic duplication,
 * and optional openFDA drug_interactions label cross-referencing.
 */
export async function checkDdiWithDdinter(medications, options = {}) {
  const includeFdaLabels = options.includeFdaLabels !== false;
  const cleaned = (medications || [])
    .map((m) => ({
      name: String(m?.name || m?.genericName || '').trim().slice(0, 100),
      genericName: String(m?.genericName || '').trim().slice(0, 100),
    }))
    .filter((m) => m.name.length > 0)
    .slice(0, 15);

  if (cleaned.length < 2) {
    return {
      interactions: [],
      duplicateTherapies: [],
      totalHigh: 0,
      totalModerate: 0,
      source: 'DDInter 2.0',
    };
  }

  const interactions = [];
  const seenKeys = new Set();
  const addHit = (hit) => {
    const key = [hit.drug1.toLowerCase(), hit.drug2.toLowerCase()].sort().join('::');
    if (seenKeys.has(key)) return;
    seenKeys.add(key);
    interactions.push(hit);
  };

  // 1. Curated DDInter 2.0 rule matrix (instant, deterministic)
  const medClasses = cleaned.map((m) => ({
    name: m.name,
    classes: matchClasses(`${m.name} ${m.genericName}`),
  }));

  for (let i = 0; i < medClasses.length; i++) {
    for (let j = i + 1; j < medClasses.length; j++) {
      const a = medClasses[i];
      const b = medClasses[j];
      if (a.name.toLowerCase() === b.name.toLowerCase()) continue;
      for (const rule of DDINTER_RULES) {
        const hit =
          (a.classes.has(rule.a) && b.classes.has(rule.b)) ||
          (a.classes.has(rule.b) && b.classes.has(rule.a));
        if (hit) {
          addHit({
            drug1: a.name,
            drug2: b.name,
            severity: rule.severity,
            description: `${rule.desc} Guidance: ${rule.advice}`,
            source: 'DDInter 2.0',
            clinicalDetails: {
              title: rule.title,
              actionAdvice: rule.advice,
              spacingHours: rule.spacingHours,
            },
          });
          break;
        }
      }
    }
  }

  // 2. Pairwise openFDA drug_interactions label cross-reference (bounded, best-effort)
  if (includeFdaLabels) {
    const labelMap = new Map();
    const labelSettled = await Promise.allSettled(
      cleaned.slice(0, 8).map(async (m) => {
        const lbl = await fetchDrugLabel(m.genericName || m.name);
        return { name: m.name, label: lbl };
      })
    );
    for (const r of labelSettled) {
      if (r.status === 'fulfilled' && r.value.label) {
        const text = String(r.value.label.drugInteractions || r.value.label.warnings || '').toLowerCase();
        if (text) labelMap.set(r.value.name, text);
      }
    }

    for (let i = 0; i < cleaned.length; i++) {
      for (let j = i + 1; j < cleaned.length; j++) {
        const nameA = cleaned[i].name;
        const nameB = cleaned[j].name;
        const tokenA = (cleaned[i].genericName || nameA).split(/[\s/-]+/)[0].toLowerCase();
        const tokenB = (cleaned[j].genericName || nameB).split(/[\s/-]+/)[0].toLowerCase();
        const textA = labelMap.get(nameA);
        const textB = labelMap.get(nameB);
        if (textA && tokenB.length >= 4 && textA.includes(tokenB)) {
          addHit({
            drug1: nameA,
            drug2: nameB,
            severity: 'moderate',
            description: `Official FDA labeling for ${nameA} mentions an interaction consideration involving ${nameB}. Verify spacing and monitoring with a pharmacist.`,
            source: 'openFDA Label',
            clinicalDetails: {
              title: `FDA Label Interaction Note (${nameA} / ${nameB})`,
              actionAdvice: 'Review package insert or consult your pharmacist before combining.',
              spacingHours: null,
            },
          });
        } else if (textB && tokenA.length >= 4 && textB.includes(tokenA)) {
          addHit({
            drug1: nameA,
            drug2: nameB,
            severity: 'moderate',
            description: `Official FDA labeling for ${nameB} mentions an interaction consideration involving ${nameA}. Verify spacing and monitoring with a pharmacist.`,
            source: 'openFDA Label',
            clinicalDetails: {
              title: `FDA Label Interaction Note (${nameB} / ${nameA})`,
              actionAdvice: 'Review package insert or consult your pharmacist before combining.',
              spacingHours: null,
            },
          });
        }
      }
    }
  }

  // 3. Therapeutic duplication detection
  const duplicateTherapies = await checkDuplicateTherapy(cleaned).catch(() => []);

  const totalHigh = interactions.filter((x) => x.severity === 'high').length;
  const totalModerate = interactions.filter((x) => x.severity === 'moderate' || x.severity === 'warning').length;

  return {
    interactions,
    duplicateTherapies,
    totalHigh,
    totalModerate,
    source: includeFdaLabels ? 'DDInter 2.0 + openFDA Label' : 'DDInter 2.0',
  };
}
