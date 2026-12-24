/**
 * Contextual Suggestion Engine for DawaGPT (Shared Backend & Frontend)
 *
 * Ensures all suggested prompts dynamically and accurately match the immediate
 * conversation topic, medications, symptoms, and user actions, replacing generic
 * boilerplate with natural, high-relevance follow-ups.
 */

const GENERIC_BOILERPLATE_PATTERNS = [
  /^check medications$/i,
  /^view reminders$/i,
  /^drug safety$/i,
  /^try (again|asking again)$/i,
  /^how is my pill stock\??$/i,
  /^open (my )?med vault$/i,
  /^contact (support|nda)( for uganda)?$/i,
  /^open settings$/i,
  /^check drug interactions$/i,
  /^check my medications$/i,
];

const STOP_WORDS = new Set([
  'the', 'and', 'for', 'with', 'how', 'can', 'are', 'does', 'what', 'when',
  'you', 'your', 'about', 'that', 'this', 'from', 'into', 'have', 'has',
  'any', 'take', 'taking', 'will', 'should', 'could', 'would', 'there', 'they',
  'them', 'their', 'too', 'also', 'more', 'safe', 'best', 'tell', 'give',
]);

function normalizePrompt(value) {
  return String(value || '')
    .toLowerCase()
    .replace(/[^\p{L}\p{N}\s]/gu, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

function tokenizePrompt(value) {
  const norm = normalizePrompt(value);
  if (!norm) return new Set();
  const tokens = norm
    .split(' ')
    .filter((t) => t.length >= 3 && !STOP_WORDS.has(t));
  return new Set(tokens.length > 0 ? tokens : norm.split(' ').filter((t) => t.length >= 2));
}

function isSimilarPrompt(a, b, threshold = 0.72) {
  const normA = normalizePrompt(a);
  const normB = normalizePrompt(b);
  if (!normA || !normB) return false;
  if (normA === normB) return true;
  if (normA.length >= 12 && normB.length >= 12 && (normA.includes(normB) || normB.includes(normA))) {
    return true;
  }
  const setA = tokenizePrompt(normA);
  const setB = tokenizePrompt(normB);
  if (setA.size === 0 || setB.size === 0) return false;
  let intersection = 0;
  for (const token of setA) {
    if (setB.has(token)) intersection++;
  }
  const union = setA.size + setB.size - intersection;
  return union > 0 && intersection / union >= threshold;
}

function isSingleGeneric(suggestion) {
  if (typeof suggestion !== 'string') return true;
  const trimmed = suggestion.trim();
  if (!trimmed) return true;
  return GENERIC_BOILERPLATE_PATTERNS.some((pat) => pat.test(trimmed));
}

export function isGenericBoilerplate(suggestions) {
  if (!Array.isArray(suggestions) || suggestions.length === 0) return true;
  const genericCount = suggestions.filter((s) => isSingleGeneric(s)).length;
  return genericCount >= 2;
}

const SYMPTOM_PATTERNS = [
  {
    regex: /\b(headache|migraine|omutwe)\b/i,
    suggestions: [
      'Safe home remedies for headache',
      'Which painkiller is safest for me?',
      'When should I see a doctor?',
      'Could dehydration trigger this headache?',
      'Can my medicines cause headaches?',
      'Safe sleep & rest tips for migraines',
    ],
  },
  {
    regex: /\b(fever|temperature|musujja|chills)\b/i,
    suggestions: [
      'Safe ways to reduce fever',
      'Could this be malaria or infection?',
      'Warning signs that need urgent care',
      'How often can I safely take Paracetamol?',
      'Best hydration tips during a fever',
      'Should I get a malaria test today?',
    ],
  },
  {
    regex: /\b(malaria|coartem|artemether|lumefantrine)\b/i,
    suggestions: [
      'What food to take with Coartem?',
      'What if I vomit my malaria dose?',
      'How long until I feel better?',
      'Common side effects of Coartem',
      'Does G-nut sauce help absorb Coartem?',
      'Warning signs of severe malaria',
    ],
  },
  {
    regex: /\b(stomach\s*ache|stomachache|nausea|nauseous|vomit(ing)?|gastritis|ulcer|olubuto)\b/i,
    suggestions: [
      'Gentle foods that soothe nausea',
      'Which medicines irritate the stomach?',
      'What if I vomit shortly after a dose?',
      'Safe hydration when feeling nauseous',
      'When to consult a doctor for stomach pain',
      'Should I take my pills after eating?',
    ],
  },
  {
    regex: /\b(dizzy|dizziness|lightheaded|vertigo)\b/i,
    suggestions: [
      'Could my medicine cause dizziness?',
      'What should I do right now?',
      'Check my blood pressure trends',
      'Could low fluids or skipped meals cause this?',
      'When is dizziness an urgent warning sign?',
      'Safe foods to steady energy levels',
    ],
  },
  {
    regex: /\b(cough|flu|cold|sore throat|congestion|catarrh)\b/i,
    suggestions: [
      'Soothing drinks for cough and throat',
      'Do cold meds interact with my pills?',
      'How long does this usually last?',
      'Signs I should see a clinician',
      'Rest & steam tips for congestion',
      'Which pain reliever helps a sore throat?',
    ],
  },
  {
    regex: /\b(diarrhea|loose stool|dehydration|ors)\b/i,
    suggestions: [
      'How to prepare ORS at home',
      'Safe foods to eat with diarrhea',
      'When is dehydration an emergency?',
      'Does diarrhea affect pill absorption?',
      'How much fluid should I sip hourly?',
      'Foods and drinks to avoid while recovering',
    ],
  },
  {
    regex: /\b(hypertension|high blood pressure|bp|amlodipine|lisinopril|losartan)\b/i,
    suggestions: [
      'Foods that help manage blood pressure',
      'What if I forget my BP dose?',
      'Common side effects of BP meds',
      'How to track BP readings consistently',
      'Should I avoid high-salt local meals?',
      'Painkillers to be careful with on BP meds',
    ],
  },
  {
    regex: /\b(diabetes|blood sugar|metformin|glibenclamide|insulin)\b/i,
    suggestions: [
      'Signs of low blood sugar (hypo)',
      'Best meal timing for Metformin',
      'Foods to moderate with diabetes',
      'What to do if I miss a diabetes dose?',
      'Safe exercise timing with blood sugar meds',
      'When to check ketones or see a doctor',
    ],
  },
  {
    regex: /\b(pregnant|pregnancy|expecting|breastfeeding|nursing)\b/i,
    suggestions: [
      'Which medicines are safe in pregnancy?',
      'Safe remedies for morning sickness',
      'Consulting NDA pregnancy guidelines',
      'Nutrients to prioritize while expecting',
      'Medications to avoid during breastfeeding',
      'When to call a midwife or obstetrician',
    ],
  },
  {
    regex: /\b(allergy|allergic|rash|itching|hives)\b/i,
    suggestions: [
      'Is this an allergic drug reaction?',
      'Signs of severe anaphylaxis',
      'Safe antihistamine options',
      'Should I pause the suspected medicine?',
      'How to document a drug allergy',
      'Soothing steps for mild skin itching',
    ],
  },
];

const DIET_PATTERNS = [
  {
    regex: /\b(alcohol|waragi|beer|wine|spirits|kasese|malwa)\b/i,
    suggestions: [
      'How long after alcohol can I take meds?',
      'Why is alcohol dangerous with Flagyl?',
      'Check liver safety with Panadol',
      'What if I already had a drink before my dose?',
      'Best hydrating drinks after alcohol',
      'Which antibiotics strictly ban alcohol?',
    ],
  },
  {
    regex: /\b(milk|dairy|yogurt|mukene|calcium)\b/i,
    suggestions: [
      'How many hours to space dairy?',
      'Does milk weaken antibiotics?',
      'Best non-dairy drinks with medicine',
      'Which pills absorb better with milk?',
      'Spacing calcium supplements from doses',
      'Can I take morning pills with tea?',
    ],
  },
  {
    regex: /\b(grapefruit|grapefruit juice)\b/i,
    suggestions: [
      'Why does grapefruit block drug breakdown?',
      'Which medications does it affect?',
      'Safe alternative fruit juices',
      'How long does grapefruit interact?',
      'Are oranges or passion juice safer?',
    ],
  },
  {
    regex: /\b(matooke|posho|kalo|g-nut|bushera|food|meal|eat|swallow)\b/i,
    suggestions: [
      'Should I take my pills before or after meals?',
      'Does G-nut sauce boost absorption?',
      'Best soft foods for swallowing pills',
      'What if I take medicine on an empty stomach?',
      'Tips if pills feel stuck in my throat',
      'Local meals to space from antibiotics',
    ],
  },
];

const COMMON_DRUGS = [
  'Panadol', 'Paracetamol', 'Ibuprofen', 'Amoxicillin', 'Coartem', 'Metronidazole',
  'Flagyl', 'Metformin', 'Ciprofloxacin', 'Amlodipine', 'Omeprazole', 'Diclofenac',
  'Cetirizine', 'Azithromycin', 'Artemether', 'Lumefantrine', 'Warfarin', 'Aspirin',
];

function extractContextEntities(text, medicines = []) {
  const norm = (text || '').toLowerCase();
  const matchedMeds = [];

  if (Array.isArray(medicines)) {
    for (const m of medicines) {
      if (m?.name && norm.includes(m.name.toLowerCase())) {
        if (!matchedMeds.some((x) => x.toLowerCase() === m.name.toLowerCase())) {
          matchedMeds.push(m.name);
        }
      } else if (m?.genericName && norm.includes(m.genericName.toLowerCase())) {
        if (!matchedMeds.some((x) => x.toLowerCase() === m.genericName.toLowerCase())) {
          matchedMeds.push(m.genericName);
        }
      }
    }
  }

  for (const d of COMMON_DRUGS) {
    if (norm.includes(d.toLowerCase()) && !matchedMeds.some((m) => m.toLowerCase() === d.toLowerCase())) {
      matchedMeds.push(d);
    }
  }

  return { matchedMeds, norm };
}

function getActionSuggestions(action, matchedMeds) {
  if (!action?.type) return [];
  const medName = action.payload?.medicineName || action.payload?.name || matchedMeds[0] || 'my medicine';
  switch (action.type) {
    case 'ADD_REMINDER':
      return [
        'Set an evening reminder',
        `What food to take with ${medName}?`,
        `Does ${medName} have side effects?`,
        `What if I miss a dose of ${medName}?`,
        `How should I store ${medName}?`,
      ];
    case 'LOG_DOSE':
      return [
        `When is my next dose of ${medName}?`,
        'How many doses left in vault?',
        `Side effects to watch after ${medName}`,
        `Can I eat right after ${medName}?`,
        'Log another dose',
      ];
    case 'UPDATE_MEDICINE':
      return [
        `How many days supply is ${medName}?`,
        `Set a reminder for ${medName}`,
        'When will I need a refill?',
        'Find nearby NDA pharmacies',
        `Check interactions for ${medName}`,
      ];
    case 'LOG_WELLNESS':
      return [
        'Safe remedies to soothe symptoms',
        'When should I see a doctor?',
        'Can I take medication for this?',
        'Summarize my 7-day vitality',
        'Could my medicine be causing this?',
      ];
    default:
      return [];
  }
}

function getQueryIntentSuggestions(lastUserMsg, norm, matchedMeds) {
  const candidates = [];
  if (/\b(remind|alarm|schedule)\b/i.test(lastUserMsg)) {
    const med = matchedMeds[0] || 'this medicine';
    candidates.push(
      `What food to take with ${med}?`,
      `What if I miss a dose of ${med}?`,
      'How many days of supply do I have?',
      `Should I space ${med} from other pills?`,
      `Set a refill alert for ${med}`
    );
  }
  if (/\b(refill|stock|vault|pill count|supply|doses left|days left)\b/i.test(lastUserMsg)) {
    const med = matchedMeds[0] || 'my meds';
    candidates.push(
      `How many days of ${med} are left?`,
      'Which medicines need restocking?',
      'Set reminder before stock runs out',
      'Find nearby NDA pharmacies',
      `How should I store ${med} at home?`
    );
  }
  if (
    /\b(duplicat|same class|same task|taking both|together|interact|conflict)\b/i.test(norm) &&
    matchedMeds.length >= 2
  ) {
    candidates.push(
      `Which is safer: ${matchedMeds[0]} or ${matchedMeds[1]}?`,
      'Can I alternate them safely?',
      'How many hours between doses?',
      `Side effects of combining ${matchedMeds[0]} and ${matchedMeds[1]}`,
      'When should I check with a pharmacist?'
    );
  }
  return candidates;
}

function getMedicationSuggestions(matchedMeds, norm) {
  if (matchedMeds.length === 0) return [];
  const primaryMed = matchedMeds[0];
  const secondaryMed = matchedMeds[1];

  const foodSet = [
    `Can I take ${primaryMed} with milk?`,
    `What foods should I avoid with ${primaryMed}?`,
    `Should I take ${primaryMed} with meals?`,
    `Is ${primaryMed} safe with alcohol?`,
  ];
  const safetySet = [
    `Common side effects of ${primaryMed}`,
    `What if I feel dizzy after ${primaryMed}?`,
    `When to call a doctor for ${primaryMed}`,
    `Warning signs to stop ${primaryMed}`,
  ];
  const generalMedSet = [
    `What foods go well with ${primaryMed}?`,
    `What if I miss a dose of ${primaryMed}?`,
    `Does ${primaryMed} interact with anything?`,
    `Common side effects of ${primaryMed}`,
    `How should I store ${primaryMed}?`,
    `How long does ${primaryMed} take to work?`,
  ];

  const out = [];
  if (/\b(food|eat|drink|milk|alcohol|matooke|meal)\b/i.test(norm)) {
    out.push(...foodSet, ...generalMedSet);
  } else if (/\b(side effect|reaction|danger|safe|harm|bad|dizzy|nausea|vomit)\b/i.test(norm)) {
    out.push(...safetySet, ...generalMedSet);
  } else {
    out.push(...generalMedSet);
  }

  if (secondaryMed) {
    out.push(
      `Can I take ${primaryMed} and ${secondaryMed} together?`,
      `How to space ${primaryMed} from ${secondaryMed}`
    );
  }
  return out;
}

function resolvePatientAge(userProfile, activePatient) {
  if (activePatient?.age !== undefined && activePatient?.age !== null) return activePatient.age;
  if (activePatient?.dateOfBirth) {
    return new Date().getFullYear() - new Date(activePatient.dateOfBirth).getFullYear();
  }
  if (userProfile?.age !== undefined && userProfile?.age !== null) return userProfile.age;
  if (userProfile?.dateOfBirth) {
    return new Date().getFullYear() - new Date(userProfile.dateOfBirth).getFullYear();
  }
  return undefined;
}

function getDemographicSuggestions(userProfile, activePatient, norm) {
  const patientAge = resolvePatientAge(userProfile, activePatient);
  if (patientAge === undefined || patientAge === null) return [];

  if (patientAge < 12 || /\b(child|baby|infant|toddler|pediatric)\b/i.test(norm)) {
    return [
      'Chewable medication options',
      'Can I crush tablets in porridge?',
      'Safe drinks for children',
      'How to measure liquid doses accurately',
      'Warning signs in young children',
    ];
  }
  if (patientAge >= 65 || /\b(senior|elderly|grandma|grandpa)\b/i.test(norm)) {
    return [
      'Swallowing tips for seniors',
      'Soothing foods to take with pills',
      'Checking drug interactions',
      'Tips to avoid dizziness when standing',
      'How to keep doses easy to remember',
    ];
  }
  return [];
}

const PAGE_SUGGESTIONS_MAP = [
  {
    key: '/interactions',
    suggestions: [
      'Does Panadol interact with Ibuprofen?',
      'Is Matooke safe with my meds?',
      'Can I drink alcohol with antibiotics?',
      'Which foods block antibiotic absorption?',
      'Check my cabinet for duplicate drugs',
    ],
  },
  {
    key: '/medvault',
    suggestions: [
      'How many days of meds do I have left?',
      'Which medications are low on stock?',
      'How is days of supply calculated?',
      'Find nearby NDA pharmacies',
      'How to store medicines safely at home',
    ],
  },
  {
    key: '/reminders',
    suggestions: [
      'Add a medicine reminder for 8:00 AM',
      'What are my scheduled doses today?',
      'How to pause or snooze a reminder',
      'Tips for taking missed doses safely',
      'Best routine for evening medications',
    ],
  },
  {
    key: '/wellness',
    suggestions: [
      'Log how I am feeling today',
      'Safe home remedies for headache',
      'How to improve my vitality score',
      'Could my meds affect my sleep?',
      'Hydration tips for daily energy',
    ],
  },
  {
    key: '/family',
    suggestions: [
      'Check family medication schedules',
      'Add a family member or dependent',
      'Check interactions for family',
      'Safe dosing tips for children',
      'Managing elderly parent reminders',
    ],
  },
  {
    key: '/travel',
    suggestions: [
      'Calculate travel medication supply',
      'Adjusting doses across time zones',
      'Carrying prescriptions through customs',
      'Packing heat-sensitive medicines',
      'Essential travel first-aid kit items',
    ],
  },
];

function getPageSuggestions(currentPage) {
  if (!currentPage) return [];
  const matched = PAGE_SUGGESTIONS_MAP.find((entry) => currentPage.includes(entry.key));
  return matched ? matched.suggestions : [];
}

function getMessageText(msg) {
  return msg?.content || msg?.text || '';
}

function getLastRoleMessageText(messages, role) {
  if (!Array.isArray(messages)) return '';
  for (let i = messages.length - 1; i >= 0; i--) {
    if (messages[i]?.role === role) return getMessageText(messages[i]);
  }
  return '';
}

export function generateContextualSuggestions({
  messages = [],
  userQuery = '',
  assistantText = '',
  medicines = [],
  userProfile = null,
  activePatient = null,
  currentPage = null,
  action = null,
  existingSuggestions = [],
} = {}) {
  const recentMessages = Array.isArray(messages) ? messages.slice(-8) : [];
  const lastUserMsg = userQuery || getLastRoleMessageText(recentMessages, 'user');
  const lastAssistantMsg = assistantText || getLastRoleMessageText(recentMessages, 'assistant');

  // Track everything the user already asked so we never suggest it again
  const askedPrompts = [];
  if (userQuery && userQuery.trim()) askedPrompts.push(userQuery.trim());
  for (const m of recentMessages) {
    if (m?.role === 'user') {
      const t = getMessageText(m).trim();
      if (t) askedPrompts.push(t);
    }
  }

  // Track prompts previously offered in EARLIER assistant turns (excluding the very last assistant message)
  let lastAssistantIdx = -1;
  for (let i = recentMessages.length - 1; i >= 0; i--) {
    if (recentMessages[i]?.role === 'assistant') {
      lastAssistantIdx = i;
      break;
    }
  }
  const previouslyOffered = [];
  for (let i = 0; i < recentMessages.length; i++) {
    if (i === lastAssistantIdx) continue;
    const m = recentMessages[i];
    if (m?.role === 'assistant' && Array.isArray(m.suggestions)) {
      for (const s of m.suggestions) {
        if (typeof s === 'string' && s.trim()) previouslyOffered.push(s.trim());
      }
    }
  }

  // Separate latest turn context from earlier conversation turns for entity carry-over
  const latestTurnText = `${lastUserMsg} ${lastAssistantMsg}`.trim();
  const earlierParts = [];
  for (let i = 0; i < recentMessages.length; i++) {
    if (i === lastAssistantIdx && !assistantText) continue;
    const t = getMessageText(recentMessages[i]).trim();
    if (t) earlierParts.push(t);
  }
  const earlierTurnText = earlierParts.join(' ');

  const latestEntities = extractContextEntities(latestTurnText, medicines);
  const earlierEntities = extractContextEntities(earlierTurnText, medicines);
  const mergedMeds = [...latestEntities.matchedMeds];
  for (const med of earlierEntities.matchedMeds) {
    if (!mergedMeds.some((m) => m.toLowerCase() === med.toLowerCase())) {
      mergedMeds.push(med);
    }
  }
  const combinedNorm = `${latestEntities.norm} ${earlierEntities.norm}`.trim();

  // Build ordered candidate pool across all matching layers
  const pool = [];

  if (Array.isArray(existingSuggestions)) {
    for (const s of existingSuggestions) {
      if (typeof s === 'string' && s.trim() && !isSingleGeneric(s)) {
        pool.push(s.trim());
      }
    }
  }

  pool.push(...getActionSuggestions(action, mergedMeds));
  pool.push(...getQueryIntentSuggestions(lastUserMsg, combinedNorm, mergedMeds));

  // Latest-turn entities & symptoms first, then carried-over earlier-turn medications,
  // then diet patterns (avoid letting "eat light food" drown out real meds/symptoms).
  if (latestEntities.matchedMeds.length > 0) {
    pool.push(...getMedicationSuggestions(mergedMeds, latestEntities.norm));
  }
  for (const item of SYMPTOM_PATTERNS) {
    if (item.regex.test(latestEntities.norm)) {
      pool.push(...item.suggestions);
    }
  }
  if (earlierEntities.matchedMeds.length > 0) {
    pool.push(...getMedicationSuggestions(earlierEntities.matchedMeds, combinedNorm));
  }
  for (const item of SYMPTOM_PATTERNS) {
    if (item.regex.test(earlierEntities.norm)) {
      pool.push(...item.suggestions);
    }
  }
  for (const item of DIET_PATTERNS) {
    if (item.regex.test(latestEntities.norm)) {
      pool.push(...item.suggestions);
    }
  }
  for (const item of DIET_PATTERNS) {
    if (item.regex.test(earlierEntities.norm)) {
      pool.push(...item.suggestions);
    }
  }

  pool.push(...getDemographicSuggestions(userProfile, activePatient, combinedNorm));
  pool.push(...getPageSuggestions(currentPage));

  if (Array.isArray(medicines) && medicines.length > 0) {
    for (const medObj of medicines.slice(0, 2)) {
      if (medObj?.name) {
        pool.push(
          `When should I take ${medObj.name}?`,
          `Does ${medObj.name} have side effects?`,
          `Is ${medObj.name} safe with local foods?`
        );
      }
    }
  }

  pool.push(
    'Check drug & food safety',
    'What foods pair well with medicines?',
    'How to manage side effects',
    'What if I miss a scheduled dose?',
    'How to store medicines in warm weather'
  );

  // Deduplicate against already-asked prompts & already-selected chips,
  // preferring fresh candidates not offered in earlier assistant turns.
  const fresh = [];
  const recycled = [];

  for (const raw of pool) {
    const candidate = typeof raw === 'string' ? raw.trim() : '';
    if (!candidate || isSingleGeneric(candidate)) continue;
    if (askedPrompts.some((asked) => isSimilarPrompt(candidate, asked))) continue;
    if (fresh.some((x) => isSimilarPrompt(candidate, x))) continue;
    if (recycled.some((x) => isSimilarPrompt(candidate, x))) continue;

    if (previouslyOffered.some((prev) => isSimilarPrompt(candidate, prev))) {
      recycled.push(candidate);
    } else {
      fresh.push(candidate);
    }
    if (fresh.length >= 3) break;
  }

  const final = [...fresh];
  for (const candidate of recycled) {
    if (final.length >= 3) break;
    if (!final.some((x) => isSimilarPrompt(candidate, x))) {
      final.push(candidate);
    }
  }

  return final.slice(0, 3);
}
