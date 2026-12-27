package com.dawainnovation.lens.core.search

import com.dawainnovation.lens.core.data.model.ClinicalDetails
import com.dawainnovation.lens.core.data.model.ParsedInteraction
import java.util.Locale

/**
 * Offline Kotlin parity mirror of the 12 DDInter 2.0 Uganda EMLU high-priority rules
 * defined in `rust/src/interaction.rs` and `server/src/services/ddinterService.js`.
 *
 * Ensures Android delivers complete offline HIV/TB/malaria/NCD clinical interaction
 * coverage even before the prebuilt `libdawa_search.so` JNI binaries are rebuilt.
 */
object OfflineDdinterRules {

    private data class RuleDef(
        val primaryClass: String,
        val secondaryClass: String,
        val severity: String,
        val title: String,
        val description: String,
        val mechanism: String,
        val spacingHours: Int?,
        val actionAdvice: String,
        val organRisk: String,
    )

    private val CLASS_SYNONYMS: Map<String, List<String>> = mapOf(
        "insti_arv" to listOf(
            "dolutegravir", "dtg", "tld", "tivicay", "triumeq", "dovato", "bictegravir",
        ),
        "biguanide" to listOf(
            "metformin", "glucophage", "diabex", "fortamet", "glumetza",
        ),
        "rifamycin_inducer" to listOf(
            "rifampicin", "rifampin", "rifadin", "rhze", "rhz", "rifater", "rifinah", "rifabutin",
        ),
        "nrti_nephrotoxic" to listOf(
            "tenofovir", "tdf", "tld", "truvada", "atripla", "viread", "tenofovir disoproxil",
        ),
        "nsaid" to listOf(
            "ibuprofen", "brufen", "advil", "motrin", "nurofen", "ibu",
            "diclofenac", "voltaren", "cataflam", "diclo", "naproxen", "aleve",
            "meloxicam", "mobic", "celecoxib", "aspirin", "asa", "disprin",
            "indomethacin", "piroxicam", "ketorolac", "mefenamic",
        ),
        "anticoagulant" to listOf(
            "warfarin", "coumadin", "marevan", "apixaban", "eliquis",
            "rivaroxaban", "xarelto", "dabigatran",
        ),
        "hormonal_contraceptive" to listOf(
            "ethinylestradiol", "levonorgestrel", "norethisterone", "microgynon",
            "lofemenal", "combined oral contraceptive", "oral contraceptive",
            "yasmin", "jadelle", "implanon", "desogestrel", "drospirenone",
        ),
        "cation_antacid" to listOf(
            "magnesium trisilicate", "aluminium hydroxide", "aluminum hydroxide",
            "calcium carbonate", "maalox", "gaviscon", "mylanta", "tums",
            "zinc sulfate", "zinc sulphate", "multivitamin", "antacid", "sucralfate",
        ),
        "iron_supplement" to listOf(
            "ferrous sulfate", "ferrous sulphate", "ferrous fumarate",
            "ferrous gluconate", "iron supplement", "hemafer", "fefol", "ranferon",
        ),
        "cardiac_glycoside" to listOf("digoxin", "lanoxin"),
        "macrolide" to listOf("clarithromycin", "klacid", "biaxin", "erythromycin", "erythrocin"),
        "lithium_salt" to listOf("lithium", "lithium carbonate", "priadel", "camcolit"),
        "raas_inhibitor" to listOf(
            "lisinopril", "enalapril", "ramipril", "captopril", "perindopril",
            "losartan", "valsartan", "telmisartan", "irbesartan", "candesartan", "olmesartan",
        ),
        "cyp_inducer_aed" to listOf(
            "carbamazepine", "tegretol", "phenytoin", "epanutin", "dilantin",
            "phenobarbital", "phenobarbitone",
        ),
        "nnrti_inducer" to listOf(
            "efavirenz", "efv", "stocrin", "sustiva", "atripla", "nevirapine", "nvp",
        ),
        "antimalarial_act" to listOf(
            "artemether", "lumefantrine", "coartem", "lonart", "combiart",
            "artesunate", "amodiaquine", "dihydroartemisinin", "piperaquine", "duocotecxin",
        ),
    )

    private val RULES: List<RuleDef> = listOf(
        RuleDef(
            primaryClass = "insti_arv",
            secondaryClass = "biguanide",
            severity = "moderate",
            title = "Elevated Metformin Exposure (OCT2 Inhibition)",
            description = "Dolutegravir inhibits renal OCT2 and MATE1 transporters, significantly increasing Metformin plasma levels and lactic acidosis risk.",
            mechanism = "Decreased tubular secretion of Metformin via OCT2/MATE1 blockade.",
            spacingHours = null,
            actionAdvice = "Limit total Metformin dose to a maximum of 1,000 mg/day when starting or co-administering Dolutegravir, and monitor renal function and blood glucose.",
            organRisk = "Kidneys & Metabolic (Lactic Acidosis)",
        ),
        RuleDef(
            primaryClass = "insti_arv",
            secondaryClass = "rifamycin_inducer",
            severity = "high",
            title = "Reduced Dolutegravir Efficacy (HIV Virologic Failure Risk)",
            description = "Rifampicin potently induces UGT1A1 and CYP3A4, cutting Dolutegravir blood levels roughly in half and risking HIV treatment failure.",
            mechanism = "Accelerated hepatic glucuronidation and oxidation of Dolutegravir.",
            spacingHours = null,
            actionAdvice = "Increase Dolutegravir from 50 mg once daily to 50 mg TWICE daily during Rifampicin TB therapy and for 2 weeks after stopping Rifampicin.",
            organRisk = "Virologic Failure & HIV Resistance",
        ),
        RuleDef(
            primaryClass = "nrti_nephrotoxic",
            secondaryClass = "nsaid",
            severity = "high",
            title = "Acute Kidney Injury & Tubular Toxicity Risk",
            description = "Combining Tenofovir (TDF) with NSAIDs (Ibuprofen, Diclofenac, Meloxicam) raises the risk of acute kidney injury and Fanconi-like tubular damage.",
            mechanism = "NSAIDs reduce renal blood flow (prostaglandin inhibition), impairing Tenofovir elimination and amplifying proximal tubule accumulation.",
            spacingHours = null,
            actionAdvice = "Prefer Paracetamol for routine pain relief while on TDF; if an NSAID is unavoidable, use the lowest dose briefly and check serum creatinine.",
            organRisk = "Kidneys (Acute Nephrotoxicity)",
        ),
        RuleDef(
            primaryClass = "rifamycin_inducer",
            secondaryClass = "anticoagulant",
            severity = "high",
            title = "Severe Loss of Anticoagulation (Clot Risk)",
            description = "Rifampicin dramatically accelerates Warfarin clearance, causing INR to drop sharply and exposing patients to stroke or thromboembolism.",
            mechanism = "Potent induction of CYP2C9, CYP3A4, and CYP1A2 hepatic enzymes.",
            spacingHours = null,
            actionAdvice = "Monitor INR frequently when starting or stopping Rifampicin; Warfarin dose increases of 2–5x may be needed and must be tapered promptly after TB treatment.",
            organRisk = "Thrombosis, Stroke & Bleeding on Withdrawal",
        ),
        RuleDef(
            primaryClass = "rifamycin_inducer",
            secondaryClass = "hormonal_contraceptive",
            severity = "high",
            title = "Contraceptive Failure Risk",
            description = "Rifampicin sharply reduces estrogen and progestin blood levels, leading to breakthrough bleeding and unintended pregnancy.",
            mechanism = "Strong CYP3A4 enzyme induction accelerating steroid hormone metabolism.",
            spacingHours = null,
            actionAdvice = "Use a reliable non-hormonal or backup barrier method (or DMPA injection/IUD) throughout TB treatment and for 28 days afterward.",
            organRisk = "Reproductive / Unintended Pregnancy",
        ),
        RuleDef(
            primaryClass = "insti_arv",
            secondaryClass = "cation_antacid",
            severity = "high",
            title = "Chelation Failure — Dolutegravir Absorption Blocked",
            description = "Antacids, calcium, magnesium, or zinc supplements bind Dolutegravir in the gut and drastically cut its absorption.",
            mechanism = "Polyvalent cation chelation with the integrase inhibitor active site.",
            spacingHours = 6,
            actionAdvice = "Take Dolutegravir at least 2 hours before or 6 hours after cation-containing antacids or supplements.",
            organRisk = "HIV Virologic Failure",
        ),
        RuleDef(
            primaryClass = "insti_arv",
            secondaryClass = "iron_supplement",
            severity = "moderate",
            title = "Reduced Dolutegravir Absorption with Iron",
            description = "Iron supplements chelate Dolutegravir on an empty stomach, reducing antiviral drug levels.",
            mechanism = "Gastrointestinal iron-chelate complex formation.",
            spacingHours = 6,
            actionAdvice = "Take Dolutegravir and iron supplements together WITH a meal, or separate them by 2 hours before / 6 hours after.",
            organRisk = "HIV Virologic Failure",
        ),
        RuleDef(
            primaryClass = "cardiac_glycoside",
            secondaryClass = "macrolide",
            severity = "high",
            title = "Digitalis Toxicity & Life-Threatening Arrhythmia",
            description = "Clarithromycin or Erythromycin markedly raises Digoxin levels, risking severe bradycardia, nausea, visual halos, and heart block.",
            mechanism = "P-glycoprotein inhibition and disruption of gut flora (Eubacterium lentum) that inactivate Digoxin.",
            spacingHours = null,
            actionAdvice = "Avoid Clarithromycin/Erythromycin with Digoxin; consider Azithromycin with caution and monitor pulse and serum Digoxin closely.",
            organRisk = "Heart Rhythm (AV Block / Arrhythmia)",
        ),
        RuleDef(
            primaryClass = "lithium_salt",
            secondaryClass = "nsaid",
            severity = "high",
            title = "Lithium Toxicity Risk",
            description = "NSAIDs reduce renal Lithium clearance by 15%–60%, risking tremor, confusion, ataxia, seizures, and kidney failure.",
            mechanism = "Inhibition of renal prostaglandins increases proximal tubular Lithium reabsorption.",
            spacingHours = null,
            actionAdvice = "Avoid NSAIDs in patients taking Lithium; use Paracetamol if appropriate and monitor serum Lithium levels closely.",
            organRisk = "Central Nervous System & Kidneys",
        ),
        RuleDef(
            primaryClass = "lithium_salt",
            secondaryClass = "raas_inhibitor",
            severity = "high",
            title = "Elevated Lithium & Toxicity Risk",
            description = "ACE inhibitors and ARBs decrease Lithium excretion, raising serum Lithium toward toxic levels.",
            mechanism = "Reduced glomerular filtration and sodium retention enhancing proximal Lithium reabsorption.",
            spacingHours = null,
            actionAdvice = "Check serum Lithium within 5–7 days after starting or adjusting an ACE inhibitor or ARB.",
            organRisk = "Central Nervous System & Kidneys",
        ),
        RuleDef(
            primaryClass = "cyp_inducer_aed",
            secondaryClass = "hormonal_contraceptive",
            severity = "high",
            title = "Reduced Contraceptive Protection",
            description = "Carbamazepine and Phenytoin speed up hormone breakdown, increasing risk of breakthrough bleeding and unintended pregnancy.",
            mechanism = "CYP3A4 induction and increased sex-hormone-binding globulin (SHBG).",
            spacingHours = null,
            actionAdvice = "Use an enzyme-inducer-safe contraceptive method (e.g., DMPA injection, copper/hormonal IUD, or backup barrier protection).",
            organRisk = "Reproductive / Unintended Pregnancy",
        ),
        RuleDef(
            primaryClass = "nnrti_inducer",
            secondaryClass = "antimalarial_act",
            severity = "high",
            title = "Sub-Therapeutic Antimalarial Levels",
            description = "Efavirenz induces CYP3A4, sharply lowering Artemether and Lumefantrine exposure and raising the risk of malaria treatment failure.",
            mechanism = "CYP3A4/CYP2B6 auto-induction reducing ACT systemic AUC by >50%.",
            spacingHours = null,
            actionAdvice = "Ensure the patient takes Coartem with a fat-containing meal, watch closely for persistent fever/parasitemia, and discuss alternative regimens with a clinician.",
            organRisk = "Malaria Treatment Failure",
        ),
    )

    private val DOSAGE_NOISE_REGEX = Regex(
        "\\b\\d+(?:\\.\\d+)?\\s*(?:mg|g|mcg|ml|tabs?|tablets?|caps?|capsules?)\\b",
        RegexOption.IGNORE_CASE,
    )

    // Preserve hyphens so "5-ASA" stays a single token and never false-matches Aspirin's "asa".
    private val TOKEN_SPLIT_REGEX = Regex("[^a-z0-9-]+")

    private fun normalize(name: String): String =
        name.trim().lowercase(Locale.ROOT)
            .replace(DOSAGE_NOISE_REGEX, " ")
            .replace(Regex("[^a-z0-9]"), "")

    private fun matchesSynonym(rawLower: String, normalized: String, tokens: Set<String>, synonym: String): Boolean {
        val synNorm = normalize(synonym)
        if (synNorm.isEmpty()) return false
        val isShort = synonym.length <= 3 || synNorm.length <= 3
        return if (isShort) {
            synonym in tokens || synNorm in tokens
        } else {
            rawLower.contains(synonym) || normalized.contains(synNorm)
        }
    }

    internal fun resolveClasses(name: String): Set<String> {
        val rawLower = name.trim().lowercase(Locale.ROOT)
        if (rawLower.isEmpty()) return emptySet()
        val normalized = normalize(rawLower)
        if (normalized.isEmpty()) return emptySet()
        val tokens = rawLower.split(TOKEN_SPLIT_REGEX).filter { it.isNotEmpty() }.toSet()

        val matched = linkedSetOf<String>()
        for ((drugClass, synonyms) in CLASS_SYNONYMS) {
            if (synonyms.any { matchesSynonym(rawLower, normalized, tokens, it) }) {
                matched += drugClass
            }
        }
        return matched
    }

    fun evaluate(drugs: List<String>): List<ParsedInteraction> {
        if (drugs.size < 2) return emptyList()
        val cleaned = drugs.map { it.trim() }.filter { it.isNotEmpty() }
        val normalizedNames = cleaned.map(::normalize)
        val classesByIndex = cleaned.map(::resolveClasses)

        val hits = mutableListOf<ParsedInteraction>()
        val seenKeys = mutableSetOf<String>()

        for (i in cleaned.indices) {
            val classesA = classesByIndex[i]
            if (classesA.isEmpty()) continue
            for (j in i + 1 until cleaned.size) {
                if (normalizedNames[i].isNotEmpty() && normalizedNames[i] == normalizedNames[j]) continue
                val classesB = classesByIndex[j]
                if (classesB.isEmpty()) continue

                for (rule in RULES) {
                    val forward = rule.primaryClass in classesA && rule.secondaryClass in classesB
                    val reverse = rule.primaryClass in classesB && rule.secondaryClass in classesA
                    if (!forward && !reverse) continue

                    val pairKey = listOf(normalizedNames[i], normalizedNames[j]).sorted().joinToString("|") +
                        "::${rule.title}"
                    if (!seenKeys.add(pairKey)) continue

                    hits += ParsedInteraction(
                        drug1 = cleaned[i],
                        drug2 = cleaned[j],
                        severity = rule.severity,
                        description = "${rule.description} Mechanism: ${rule.mechanism} Guidance: ${rule.actionAdvice}",
                        clinicalDetails = ClinicalDetails(
                            title = rule.title,
                            mechanism = rule.mechanism,
                            actionAdvice = rule.actionAdvice,
                            spacingHours = rule.spacingHours,
                            organRisk = rule.organRisk,
                        ),
                    )
                }
            }
        }
        return hits
    }
}
