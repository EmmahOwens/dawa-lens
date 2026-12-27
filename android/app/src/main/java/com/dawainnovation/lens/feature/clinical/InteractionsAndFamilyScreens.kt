package com.dawainnovation.lens.feature.clinical

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dawainnovation.lens.core.data.cache.ScreenDataCache
import com.dawainnovation.lens.core.data.model.ClinicalDetails
import com.dawainnovation.lens.core.data.model.Medicine
import com.dawainnovation.lens.core.data.model.ParsedInteraction
import com.dawainnovation.lens.core.data.model.Patient
import com.dawainnovation.lens.core.data.repository.DawaRepository
import com.dawainnovation.lens.core.network.DawaApiService
import com.dawainnovation.lens.core.ota.OtaAssetStore
import com.dawainnovation.lens.core.search.NativeSearchEngine
import com.dawainnovation.lens.core.util.HapticImpactStyle
import com.dawainnovation.lens.core.util.NativeHapticsManager
import com.dawainnovation.lens.ui.components.BouncingPillsLoader
import com.dawainnovation.lens.ui.components.DawaMarkdownText
import com.dawainnovation.lens.ui.components.DropdownOption
import com.dawainnovation.lens.ui.components.EditorialCard
import com.dawainnovation.lens.ui.components.EditorialEyebrow
import com.dawainnovation.lens.ui.components.EditorialFilterDropdown
import com.dawainnovation.lens.ui.components.EditorialIconActionButton
import com.dawainnovation.lens.ui.components.EditorialMetricItem
import com.dawainnovation.lens.ui.components.EditorialMetricStrip
import com.dawainnovation.lens.ui.components.EditorialPillButton
import com.dawainnovation.lens.ui.components.EditorialSegmentRail
import com.dawainnovation.lens.ui.components.MetricTone
import com.dawainnovation.lens.ui.components.PageLoader
import com.dawainnovation.lens.ui.components.PillLoaderSize
import com.dawainnovation.lens.ui.components.PremiumLoader
import com.dawainnovation.lens.ui.components.ScreenHeroImage
import com.dawainnovation.lens.ui.components.ScreenHeroMetric
import com.dawainnovation.lens.ui.components.specularGlassSheen
import com.dawainnovation.lens.ui.icons.DawaIcons
import com.dawainnovation.lens.ui.theme.DawaJewelBrushes
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ─── Local Ugandan Food-Drug CSV + Lifestyle Pharmacology Engine ──────────────

data class UgandanFoodDrugRule(
    val id: String,
    val localFood: String,
    val localNames: String,
    val drugGeneric: String,
    val drugClass: String,
    val brandSynonyms: String,
    val severity: String,
    val mechanism: String,
    val risk: String,
    val spacingHours: Int,
    val guidance: String,
)

data class HolisticInteractionItem(
    val factor: String,
    val risk: String, // "High" | "Medium" | "Low" | "Safe"
    val affectedMedicines: List<String>,
    val mechanism: String?,
    val explanation: String,
    val advice: String,
)

object FoodDrugCsvEngine {
    private const val ASSET_PATH = "data/localFoodDrugInteractions.csv"
    @Volatile private var cachedRules: List<UgandanFoodDrugRule>? = null

    fun invalidateCache() {
        cachedRules = null
    }

    private fun parseRulesFromStream(stream: java.io.InputStream): List<UgandanFoodDrugRule> {
        val rules = mutableListOf<UgandanFoodDrugRule>()
        stream.bufferedReader().useLines { seq ->
            seq.drop(1).forEach { line ->
                if (line.isBlank()) return@forEach
                val cols = parseCsvLine(line)
                if (cols.size >= 11) {
                    rules += UgandanFoodDrugRule(
                        id = cols[0],
                        localFood = cols[1],
                        localNames = cols[2],
                        drugGeneric = cols[3],
                        drugClass = cols[4],
                        brandSynonyms = cols[5],
                        severity = cols[6],
                        mechanism = cols[7],
                        risk = cols[8],
                        spacingHours = cols[9].toIntOrNull() ?: 0,
                        guidance = cols[10],
                    )
                }
            }
        }
        return rules
    }

    suspend fun getRules(context: Context): List<UgandanFoodDrugRule> = withContext(Dispatchers.IO) {
        cachedRules?.let { return@withContext it }
        val hadOtaOverride = OtaAssetStore.hasOtaOverride(context, ASSET_PATH)
        var rules = runCatching {
            parseRulesFromStream(OtaAssetStore.openAsset(context, ASSET_PATH))
        }.getOrDefault(emptyList())

        if (rules.isEmpty() && hadOtaOverride) {
            OtaAssetStore.clearCorruptOverride(context, ASSET_PATH)
            rules = runCatching {
                parseRulesFromStream(context.assets.open(ASSET_PATH))
            }.getOrDefault(emptyList())
        }

        cachedRules = rules
        rules
    }

    suspend fun matchForMedicines(
        context: Context,
        medNames: List<String>,
        mealOrFactorsQuery: String = "",
    ): List<UgandanFoodDrugRule> {
        if (medNames.isEmpty()) return emptyList()
        val rules = getRules(context)
        val lowerMeds = medNames.map { it.lowercase() }
        val q = mealOrFactorsQuery.trim().lowercase()

        return rules.filter { rule ->
            val drugTerms = (listOf(rule.drugGeneric) + rule.brandSynonyms.split(","))
                .map { it.trim().lowercase() }
                .filter { it.length >= 3 }
            val medMatches = lowerMeds.any { userMed ->
                drugTerms.any { term -> userMed.contains(term) || term.contains(userMed) }
            }
            if (!medMatches) return@filter false

            if (q.isEmpty()) true
            else {
                val foodTerms = (listOf(rule.localFood) + rule.localNames.split(","))
                    .flatMap { it.split("/", "(", ")") }
                    .map { it.trim().lowercase() }
                    .filter { it.length >= 3 }
                foodTerms.any { ft -> q.contains(ft) || ft.contains(q) }
            }
        }
    }

    suspend fun getAutomaticHolisticForMeds(
        context: Context,
        meds: List<Medicine>,
    ): List<HolisticInteractionItem> {
        if (meds.isEmpty()) return emptyList()
        val rules = matchForMedicines(
            context,
            meds.map { "${it.name} ${it.genericName.orEmpty()}".trim() },
            "",
        )
        return rules.map { r ->
            val riskLabel = when (r.severity.lowercase()) {
                "critical", "high" -> "High"
                "moderate", "medium", "warning" -> "Medium"
                else -> "Low"
            }
            val affected = meds.filter { m ->
                val combined = "${m.name} ${m.genericName.orEmpty()}".lowercase()
                val terms = (listOf(r.drugGeneric) + r.brandSynonyms.split(","))
                    .map { it.trim().lowercase() }
                    .filter { it.length >= 3 }
                terms.any { combined.contains(it) || it.contains(m.name.lowercase()) }
            }.map { it.name }.ifEmpty { listOf(r.drugGeneric) }

            HolisticInteractionItem(
                factor = r.localFood,
                risk = riskLabel,
                affectedMedicines = affected,
                mechanism = r.mechanism.takeIf { it.isNotBlank() },
                explanation = r.risk,
                advice = if (r.spacingHours > 0) {
                    "${r.guidance} (**Space by at least ${r.spacingHours} hours**)."
                } else r.guidance,
            )
        }.distinctBy { "${it.factor}-${it.affectedMedicines.joinToString()}" }
    }

    suspend fun evaluateOfflineHolistic(
        context: Context,
        meds: List<Medicine>,
        factors: List<String>,
    ): List<HolisticInteractionItem> {
        if (meds.isEmpty() || factors.isEmpty()) return emptyList()
        val medLabels = meds.map { "${it.name} ${it.genericName.orEmpty()}".trim() }
        return factors.map { factor ->
            val csvHits = matchForMedicines(context, medLabels, factor)
            if (csvHits.isNotEmpty()) {
                val top = csvHits.first()
                val risk = when (top.severity.lowercase()) {
                    "critical", "high" -> "High"
                    "moderate", "medium", "warning" -> "Medium"
                    else -> "Low"
                }
                val affected = meds.filter { m ->
                    val c = "${m.name} ${m.genericName.orEmpty()}".lowercase()
                    val terms = (listOf(top.drugGeneric) + top.brandSynonyms.split(","))
                        .map { it.trim().lowercase() }
                        .filter { it.length >= 3 }
                    terms.any { c.contains(it) }
                }.map { it.name }.ifEmpty { listOf(top.drugGeneric) }
                return@map HolisticInteractionItem(
                    factor = factor,
                    risk = risk,
                    affectedMedicines = affected,
                    mechanism = top.mechanism.takeIf { it.isNotBlank() },
                    explanation = top.risk,
                    advice = if (top.spacingHours > 0) "${top.guidance} (Space by **${top.spacingHours}+ hours**)." else top.guidance,
                )
            }

            // Built-in clinical lifestyle checks (Alcohol, Caffeine, Dairy, Grapefruit, High-fat)
            val fLower = factor.lowercase()
            val lowerMeds = meds.map { it.name to "${it.name} ${it.genericName.orEmpty()}".lowercase() }
            when {
                fLower.contains("alcohol") || fLower.contains("waragi") || fLower.contains("beer") -> {
                    val disulfiram = lowerMeds.filter { (_, c) ->
                        listOf("metronidazole", "flagyl", "tinidazole", "paracetamol", "panadol", "cetamol", "warfarin", "ibuprofen", "diclofenac", "amitriptyline", "diazepam", "cetirizine", "piriton").any { c.contains(it) }
                    }.map { it.first }
                    if (disulfiram.isNotEmpty()) {
                        HolisticInteractionItem(
                            factor = factor,
                            risk = "High",
                            affectedMedicines = disulfiram,
                            mechanism = "Hepatic metabolic competition, GI mucosal irritation, or CNS/disulfiram-like toxicity",
                            explanation = "Combining **$factor** with **${disulfiram.joinToString(", ")}** increases the risk of severe nausea/flushing, liver strain, stomach bleeding, or excessive sedation.",
                            advice = "**Avoid alcohol completely** while taking ${disulfiram.joinToString(", ")} and for at least 48 hours after finishing antimicrobial courses.",
                        )
                    } else {
                        HolisticInteractionItem(
                            factor = factor,
                            risk = "Low",
                            affectedMedicines = emptyList(),
                            mechanism = "General hydration & hepatic metabolism",
                            explanation = "No severe direct interaction flagged with your active list, though alcohol can impair hydration and recovery.",
                            advice = "Limit intake and take all medications with clean water.",
                        )
                    }
                }
                fLower.contains("dairy") || fLower.contains("milk") || fLower.contains("yogurt") || fLower.contains("mukene") || fLower.contains("iron") -> {
                    val chelated = lowerMeds.filter { (_, c) ->
                        listOf("ciprofloxacin", "norfloxacin", "levofloxacin", "doxycycline", "tetracycline", "levothyroxine").any { c.contains(it) }
                    }.map { it.first }
                    if (chelated.isNotEmpty()) {
                        HolisticInteractionItem(
                            factor = factor,
                            risk = "High",
                            affectedMedicines = chelated,
                            mechanism = "Divalent cation chelation (Calcium / Iron binding in GI tract)",
                            explanation = "Calcium or iron in **$factor** binds directly to **${chelated.joinToString(", ")}** in the stomach, blocking drug absorption by up to 50–70%.",
                            advice = "**Space doses by at least 2 to 4 hours** before or after consuming $factor.",
                        )
                    } else {
                        HolisticInteractionItem(
                            factor = factor,
                            risk = "Safe",
                            affectedMedicines = emptyList(),
                            mechanism = null,
                            explanation = "Compatible with your active medication regimen.",
                            advice = "Safe to consume as part of a balanced diet.",
                        )
                    }
                }
                fLower.contains("grapefruit") || fLower.contains("citrus") -> {
                    val cyp3a4 = lowerMeds.filter { (_, c) ->
                        listOf("atorvastatin", "simvastatin", "amlodipine", "nifedipine", "carbamazepine", "artemether", "lumefantrine", "coartem").any { c.contains(it) }
                    }.map { it.first }
                    if (cyp3a4.isNotEmpty()) {
                        HolisticInteractionItem(
                            factor = factor,
                            risk = "Medium",
                            affectedMedicines = cyp3a4,
                            mechanism = "Intestinal CYP3A4 enzyme inhibition",
                            explanation = "**$factor** inhibits intestinal CYP3A4 enzymes, elevating blood levels of **${cyp3a4.joinToString(", ")}** and increasing side-effect risk.",
                            advice = "Avoid grapefruit juice while on ${cyp3a4.joinToString(", ")}; plain water is safest for dosing.",
                        )
                    } else {
                        HolisticInteractionItem(
                            factor = factor,
                            risk = "Safe",
                            affectedMedicines = emptyList(),
                            mechanism = null,
                            explanation = "No CYP3A4 conflict detected for your current medications.",
                            advice = "Safe to enjoy in normal dietary amounts.",
                        )
                    }
                }
                fLower.contains("high-fat") -> {
                    val lumefantrine = lowerMeds.filter { (_, c) ->
                        listOf("coartem", "artemether", "lumefantrine", "lonart").any { c.contains(it) }
                    }.map { it.first }
                    if (lumefantrine.isNotEmpty()) {
                        HolisticInteractionItem(
                            factor = factor,
                            risk = "Low",
                            affectedMedicines = lumefantrine,
                            mechanism = "Lipophilic bioavailability enhancement",
                            explanation = "Lumefantrine in **${lumefantrine.joinToString(", ")}** requires dietary fat for optimal absorption; taking it on an empty stomach reduces malaria clearance.",
                            advice = "Take **with food or milk/porridge** containing healthy fats, while avoiding excessive greasy meals if nauseated.",
                        )
                    } else {
                        HolisticInteractionItem(
                            factor = factor,
                            risk = "Safe",
                            affectedMedicines = emptyList(),
                            mechanism = null,
                            explanation = "No adverse high-fat meal absorption block detected.",
                            advice = "Follow label guidance on whether to take your medicines with or without food.",
                        )
                    }
                }
                fLower.contains("sukuma") || fLower.contains("greens") -> {
                    val vitK = lowerMeds.filter { (_, c) -> c.contains("warfarin") }.map { it.first }
                    if (vitK.isNotEmpty()) {
                        HolisticInteractionItem(
                            factor = factor,
                            risk = "High",
                            affectedMedicines = vitK,
                            mechanism = "Vitamin K clotting-factor antagonism",
                            explanation = "Leafy greens (**$factor**) are rich in Vitamin K, which directly counteracts **Warfarin** anticoagulation and lowers INR.",
                            advice = "Keep your daily intake of leafy greens **consistent** rather than making sudden large changes, and inform your INR clinic.",
                        )
                    } else {
                        HolisticInteractionItem(
                            factor = factor,
                            risk = "Safe",
                            affectedMedicines = emptyList(),
                            mechanism = null,
                            explanation = "Nutritious and compatible with your current medications.",
                            advice = "Safe to include in daily meals.",
                        )
                    }
                }
                fLower.contains("banana") || fLower.contains("matooke") -> {
                    val hyperK = lowerMeds.filter { (_, c) ->
                        listOf("lisinopril", "enalapril", "captopril", "losartan", "valsartan", "spironolactone").any { c.contains(it) }
                    }.map { it.first }
                    if (hyperK.isNotEmpty()) {
                        HolisticInteractionItem(
                            factor = factor,
                            risk = "Medium",
                            affectedMedicines = hyperK,
                            mechanism = "Additive serum potassium retention",
                            explanation = "**${hyperK.joinToString(", ")}** reduces potassium excretion; very high intake of potassium-rich **$factor** can elevate blood potassium.",
                            advice = "Enjoy normal portions in moderation, avoid potassium salt substitutes, and keep up with routine electrolyte checks.",
                        )
                    } else {
                        HolisticInteractionItem(
                            factor = factor,
                            risk = "Safe",
                            affectedMedicines = emptyList(),
                            mechanism = null,
                            explanation = "No potassium-retention conflict detected with your active regimen.",
                            advice = "Safe to consume normally.",
                        )
                    }
                }
                else -> HolisticInteractionItem(
                    factor = factor,
                    risk = "Safe",
                    affectedMedicines = emptyList(),
                    mechanism = null,
                    explanation = "No clinically significant pharmacological conflict identified between **$factor** and your active medications.",
                    advice = "Take medications with clean water unless instructed otherwise by your pharmacist.",
                )
            }
        }
    }

    private fun parseCsvLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == ',' && !inQuotes -> {
                    out += sb.toString().trim()
                    sb.clear()
                }
                else -> sb.append(c)
            }
            i++
        }
        out += sb.toString().trim()
        return out
    }
}

// ─── FDA Multi-Safety Data Structures (`openFdaClient.ts` 1:1) ────────────────

private data class FdaDuplicateAlert(
    val drug1: String,
    val drug2: String,
    val sharedClass: String,
    val warning: String,
)

private data class FdaBoxedAlert(
    val drugName: String,
    val warning: String,
)

private data class FdaConditionConflict(
    val drugName: String,
    val condition: String,
    val severity: String,
    val detail: String,
)

private data class FdaAllergenConflict(
    val drugName: String,
    val allergy: String,
    val severity: String,
    val detail: String,
)

private data class FdaMultiSafetySnapshot(
    val hasCriticalAlert: Boolean = false,
    val duplicateTherapies: List<FdaDuplicateAlert> = emptyList(),
    val boxedWarnings: List<FdaBoxedAlert> = emptyList(),
    val contraindicationAlerts: List<FdaConditionConflict> = emptyList(),
    val allergenAlerts: List<FdaAllergenConflict> = emptyList(),
) {
    val totalCount: Int
        get() = duplicateTherapies.size + boxedWarnings.size + contraindicationAlerts.size + allergenAlerts.size
    val hasAnyAlerts: Boolean
        get() = totalCount > 0
}

private object LocalClinicalSafetyFallback {
    private data class ClassBucket(
        val sharedClass: String,
        val warning: String,
        val keywords: List<String>,
    )

    private val BUCKETS = listOf(
        ClassBucket(
            sharedClass = "Nonsteroidal Anti-inflammatory Drug [EPC]",
            warning = "Taking multiple NSAIDs simultaneously provides no extra pain relief while markedly increasing the risk of stomach ulcers, GI bleeding, and acute kidney injury.",
            keywords = listOf("ibuprofen", "nurofen", "diclofenac", "naproxen", "meloxicam", "piroxicam", "celecoxib", "aspirin", "indomethacin"),
        ),
        ClassBucket(
            sharedClass = "Acetaminophen / Paracetamol Analgesics",
            warning = "Combining multiple paracetamol-containing products risks exceeding the 4,000 mg daily adult limit and causing acute liver injury.",
            keywords = listOf("paracetamol", "acetaminophen", "panadol", "kamadol", "cetamol", "tylenol", "calpol"),
        ),
        ClassBucket(
            sharedClass = "Artemisinin Combination Antimalarials",
            warning = "Concurrent artemisinin regimens risk additive QT-interval prolongation and hepatotoxicity.",
            keywords = listOf("coartem", "artemether", "lumefantrine", "lonart", "duocotecxin", "artesunate", "dihydroartemisinin"),
        ),
        ClassBucket(
            sharedClass = "Histamine-1 Receptor Antagonists",
            warning = "Duplicate antihistamines amplify drowsiness, anticholinergic dry mouth/blurred vision, and psychomotor impairment.",
            keywords = listOf("chlorpheniramine", "piriton", "cetirizine", "loratadine", "promethazine", "diphenhydramine"),
        ),
    )

    fun evaluate(
        meds: List<Medicine>,
        conditions: List<String>,
        allergies: List<String>,
    ): FdaMultiSafetySnapshot {
        val dups = mutableListOf<FdaDuplicateAlert>()
        for (b in BUCKETS) {
            val matched = meds.filter { m ->
                val c = "${m.name} ${m.genericName.orEmpty()}".lowercase()
                b.keywords.any { c.contains(it) }
            }.map { it.name }.distinct()
            if (matched.size >= 2) {
                dups += FdaDuplicateAlert(matched[0], matched[1], b.sharedClass, b.warning)
            }
        }

        val contras = mutableListOf<FdaConditionConflict>()
        val lowerConds = conditions.map { it.trim() }.filter { it.isNotBlank() }
        for (cond in lowerConds) {
            val cl = cond.lowercase()
            for (m in meds) {
                val dl = "${m.name} ${m.genericName.orEmpty()}".lowercase()
                when {
                    (cl.contains("ulcer") || cl.contains("gastritis")) && listOf("ibuprofen", "diclofenac", "aspirin", "naproxen", "prednisolone").any { dl.contains(it) } ->
                        contras += FdaConditionConflict(m.name, cond, "high", "Erodes protective gastric mucosa and heightens gastrointestinal bleeding risk.")
                    (cl.contains("kidney") || cl.contains("renal") || cl.contains("ckd")) && listOf("ibuprofen", "diclofenac", "naproxen", "meloxicam", "metformin", "gentamicin").any { dl.contains(it) } ->
                        contras += FdaConditionConflict(m.name, cond, "high", "May precipitate acute renal function decline or drug accumulation.")
                    cl.contains("asthma") && listOf("propranolol", "atenolol", "ibuprofen", "aspirin", "diclofenac").any { dl.contains(it) } ->
                        contras += FdaConditionConflict(m.name, cond, "moderate", "Can provoke bronchospasm in aspirin- or beta-blocker-sensitive asthma.")
                    cl.contains("pregnan") && listOf("ciprofloxacin", "doxycycline", "tetracycline", "ibuprofen", "diclofenac", "warfarin", "misoprostol").any { dl.contains(it) } ->
                        contras += FdaConditionConflict(m.name, cond, "high", "Contraindicated or restricted during pregnancy due to fetal safety risks.")
                    cl.contains("g6pd") && listOf("primaquine", "dapsone", "nitrofurantoin", "ciprofloxacin").any { dl.contains(it) } ->
                        contras += FdaConditionConflict(m.name, cond, "high", "Risk of acute hemolytic anemia in G6PD deficiency.")
                }
            }
        }

        val allergenHits = mutableListOf<FdaAllergenConflict>()
        for (alg in allergies.map { it.trim() }.filter { it.isNotBlank() }) {
            val al = alg.lowercase()
            for (m in meds) {
                val dl = "${m.name} ${m.genericName.orEmpty()}".lowercase()
                val directMatch = dl.contains(al) ||
                    (al.contains("penicillin") && listOf("amoxicillin", "ampicillin", "augmentin", "flucloxacillin", "cloxacillin").any { dl.contains(it) }) ||
                    (al.contains("sulfa") && listOf("cotrimoxazole", "septrin", "sulfadoxine", "fansidar", "sulfasalazine").any { dl.contains(it) }) ||
                    (al.contains("nsaid") && listOf("ibuprofen", "diclofenac", "aspirin", "naproxen").any { dl.contains(it) })
                if (directMatch) {
                    allergenHits += FdaAllergenConflict(
                        drugName = m.name,
                        allergy = alg,
                        severity = "high",
                        detail = "Potential cross-reactivity or direct allergen exposure with recorded allergy '$alg'. Confirm with your prescriber before taking.",
                    )
                }
            }
        }

        return FdaMultiSafetySnapshot(
            hasCriticalAlert = contras.isNotEmpty() || allergenHits.isNotEmpty() || dups.isNotEmpty(),
            duplicateTherapies = dups,
            contraindicationAlerts = contras,
            allergenAlerts = allergenHits,
        )
    }
}

private fun parseFdaMultiSafetyJson(
    obj: JsonObject,
    fallback: FdaMultiSafetySnapshot,
): FdaMultiSafetySnapshot {
    val dups = (obj["duplicateTherapies"] as? JsonArray)?.mapNotNull { el ->
        runCatching {
            val o = el.jsonObject
            FdaDuplicateAlert(
                drug1 = o["drug1"]?.jsonPrimitive?.content.orEmpty(),
                drug2 = o["drug2"]?.jsonPrimitive?.content.orEmpty(),
                sharedClass = o["sharedClass"]?.jsonPrimitive?.content.orEmpty(),
                warning = o["warning"]?.jsonPrimitive?.content.orEmpty(),
            )
        }.getOrNull()?.takeIf { it.drug1.isNotBlank() && it.drug2.isNotBlank() }
    } ?: emptyList()

    val boxed = (obj["boxedWarnings"] as? JsonArray)?.mapNotNull { el ->
        runCatching {
            val o = el.jsonObject
            FdaBoxedAlert(
                drugName = o["drugName"]?.jsonPrimitive?.content.orEmpty(),
                warning = o["warning"]?.jsonPrimitive?.content.orEmpty(),
            )
        }.getOrNull()?.takeIf { it.warning.isNotBlank() }
    } ?: emptyList()

    val contras = (obj["contraindicationAlerts"] as? JsonArray)?.flatMap { el ->
        runCatching {
            val o = el.jsonObject
            val drugName = o["drugName"]?.jsonPrimitive?.content.orEmpty()
            (o["conflicts"] as? JsonArray)?.mapNotNull { cEl ->
                val co = cEl.jsonObject
                FdaConditionConflict(
                    drugName = drugName,
                    condition = co["condition"]?.jsonPrimitive?.content.orEmpty(),
                    severity = co["severity"]?.jsonPrimitive?.content ?: "high",
                    detail = co["detail"]?.jsonPrimitive?.content.orEmpty(),
                )
            } ?: emptyList()
        }.getOrDefault(emptyList())
    } ?: emptyList()

    val allergens = (obj["allergenAlerts"] as? JsonArray)?.flatMap { el ->
        runCatching {
            val o = el.jsonObject
            val drugName = o["drugName"]?.jsonPrimitive?.content.orEmpty()
            (o["conflicts"] as? JsonArray)?.mapNotNull { aEl ->
                val ao = aEl.jsonObject
                FdaAllergenConflict(
                    drugName = drugName,
                    allergy = ao["allergy"]?.jsonPrimitive?.content.orEmpty(),
                    severity = ao["severity"]?.jsonPrimitive?.content ?: "high",
                    detail = ao["detail"]?.jsonPrimitive?.content.orEmpty(),
                )
            } ?: emptyList()
        }.getOrDefault(emptyList())
    } ?: emptyList()

    val mergedDups = (dups + fallback.duplicateTherapies).distinctBy {
        listOf(it.drug1.lowercase(), it.drug2.lowercase()).sorted().joinToString("+")
    }
    val mergedContras = (contras + fallback.contraindicationAlerts).distinctBy {
        "${it.drugName.lowercase()}-${it.condition.lowercase()}"
    }
    val mergedAllergens = (allergens + fallback.allergenAlerts).distinctBy {
        "${it.drugName.lowercase()}-${it.allergy.lowercase()}"
    }
    val critical = obj["hasCriticalAlert"]?.jsonPrimitive?.booleanOrNull == true ||
        boxed.isNotEmpty() || mergedContras.isNotEmpty() || mergedAllergens.isNotEmpty()

    return FdaMultiSafetySnapshot(
        hasCriticalAlert = critical,
        duplicateTherapies = mergedDups,
        boxedWarnings = boxed,
        contraindicationAlerts = mergedContras,
        allergenAlerts = mergedAllergens,
    )
}

/**
 * Queries both the local Rust Clinical Engine (plus offline DDInter 2.0 fallback rules)
 * and the backend DDInter 2.0 / openFDA endpoint (`/api/v1/fda/ddi-check`) when online.
 */
private suspend fun checkCombinedDrugInteractions(
    meds: List<Medicine>,
    isOnline: Boolean,
    searchEngine: NativeSearchEngine,
    apiService: DawaApiService,
): List<ParsedInteraction> = coroutineScope {
    if (meds.size < 2) return@coroutineScope emptyList()
    val names = meds.map { it.name }
    val localDeferred = async { searchEngine.checkInteractions(names) }
    val onlineDeferred = async {
        if (!isOnline) return@async emptyList()
        runCatching {
            val payload = kotlinx.serialization.json.buildJsonObject {
                put(
                    "medications",
                    kotlinx.serialization.json.buildJsonArray {
                        meds.take(15).forEach { med ->
                            add(
                                kotlinx.serialization.json.buildJsonObject {
                                    put("name", kotlinx.serialization.json.JsonPrimitive(med.name))
                                    med.genericName?.takeIf { it.isNotBlank() }?.let {
                                        put("genericName", kotlinx.serialization.json.JsonPrimitive(it))
                                    }
                                }
                            )
                        }
                    },
                )
            }
            val resp = apiService.checkDdi(payload)
            val arr = resp["interactions"] as? JsonArray ?: return@runCatching emptyList()
            arr.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val d1 = obj["drug1"]?.jsonPrimitive?.content.orEmpty()
                val d2 = obj["drug2"]?.jsonPrimitive?.content.orEmpty()
                val desc = obj["description"]?.jsonPrimitive?.content.orEmpty()
                val sevRaw = obj["severity"]?.jsonPrimitive?.content?.lowercase().orEmpty()
                if (d1.isBlank() || d2.isBlank() || desc.isBlank()) return@mapNotNull null
                val detailsObj = obj["clinicalDetails"] as? JsonObject
                val details = if (detailsObj != null) {
                    ClinicalDetails(
                        title = detailsObj["title"]?.jsonPrimitive?.content.orEmpty(),
                        mechanism = detailsObj["mechanism"]?.jsonPrimitive?.content.orEmpty(),
                        actionAdvice = detailsObj["actionAdvice"]?.jsonPrimitive?.content.orEmpty(),
                        spacingHours = detailsObj["spacingHours"]?.jsonPrimitive?.intOrNull,
                        organRisk = detailsObj["organRisk"]?.jsonPrimitive?.content.orEmpty(),
                    )
                } else {
                    ClinicalDetails()
                }
                val mappedSeverity = when (sevRaw) {
                    "high" -> "high"
                    "moderate" -> "moderate"
                    "minor" -> "minor"
                    else -> "warning"
                }
                ParsedInteraction(
                    drug1 = d1,
                    drug2 = d2,
                    severity = mappedSeverity,
                    description = desc,
                    clinicalDetails = details,
                )
            }
        }.getOrDefault(emptyList())
    }

    val localHits = localDeferred.await()
    val onlineHits = onlineDeferred.await()
    val combined = mutableListOf<ParsedInteraction>()
    combined.addAll(localHits)
    for (oh in onlineHits) {
        val exists = combined.any { existing ->
            (searchEngine.isSameDrugSubstance(existing.drug1, oh.drug1) && searchEngine.isSameDrugSubstance(existing.drug2, oh.drug2)) ||
                (searchEngine.isSameDrugSubstance(existing.drug1, oh.drug2) && searchEngine.isSameDrugSubstance(existing.drug2, oh.drug1))
        }
        if (!exists) combined += oh
    }
    combined
}

private suspend fun deduplicateMedications(
    meds: List<Medicine>,
    searchEngine: NativeSearchEngine,
): Pair<List<Medicine>, Int> {
    val distinct = mutableListOf<Medicine>()
    var neglected = 0
    for (m in meds) {
        val probe = "${m.name} ${m.genericName.orEmpty()}".trim()
        val isDup = distinct.any { d ->
            val existingProbe = "${d.name} ${d.genericName.orEmpty()}".trim()
            d.name.equals(m.name, ignoreCase = true) ||
                searchEngine.isSameDrugSubstance(d.name, m.name) ||
                searchEngine.isSameDrugSubstance(existingProbe, probe)
        }
        if (isDup) neglected++ else distinct += m
    }
    return distinct to neglected
}

private data class PlainExplanationState(
    val loading: Boolean,
    val text: String,
)

private data class LifestyleFactorOption(
    val id: String,
    val icon: ImageVector,
)

private val AVAILABLE_LIFESTYLE_FACTORS = listOf(
    LifestyleFactorOption("Alcohol", DawaIcons.Wine),
    LifestyleFactorOption("Caffeine", DawaIcons.Coffee),
    LifestyleFactorOption("Dairy", DawaIcons.GlassWater),
    LifestyleFactorOption("Grapefruit", DawaIcons.Salad),
    LifestyleFactorOption("High-fat meals", DawaIcons.Beef),
)

private val POPULAR_UGANDAN_SUGGESTIONS = listOf(
    "Sukuma Wiki (Greens)",
    "Bananas (Potassium)",
    "Green Tea",
    "Mukene (Silverfish)",
    "Matooke",
    "Garlic",
    "Iron Supplements",
    "St. John's Wort",
    "Citrus / Orange Juice",
    "Ginger",
)

// ─── Interactions & Safety Screen (`InteractionsPage.tsx` 1:1) ────────────────

@OptIn(ExperimentalLayoutApi::class)
private data class CachedCabinetSafetySnapshot(
    val distinctMedications: List<Medicine>,
    val neglectedCount: Int,
    val interactions: List<ParsedInteraction>,
    val fdaSafety: FdaMultiSafetySnapshot?,
    val autoHolistic: List<HolisticInteractionItem>,
)

@Composable
fun InteractionsScreen(
    repository: DawaRepository,
    searchEngine: NativeSearchEngine,
    apiService: DawaApiService,
    haptics: NativeHapticsManager,
    onConsultDawaGpt: (String) -> Unit,
    screenCache: ScreenDataCache? = null,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val scope = rememberCoroutineScope()

    val medicines by repository.scopedMedicines.collectAsStateWithLifecycle()
    val patients by repository.patients.collectAsStateWithLifecycle()
    val prefs by repository.prefsFlow.collectAsStateWithLifecycle()
    val profile by repository.userProfile.collectAsStateWithLifecycle()
    val isOnline by repository.isOnline.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf("cabinet") } // "cabinet" | "sandbox"

    val currentPatient = remember(prefs.selectedPatientId, patients) {
        patients.find { it.id == prefs.selectedPatientId }
    }
    val activeConditions = remember(currentPatient, profile) {
        currentPatient?.conditions ?: profile?.conditions ?: emptyList()
    }
    val activeAllergies = remember(currentPatient, profile) {
        currentPatient?.allergies ?: profile?.allergies ?: emptyList()
    }

    val cabinetCacheKey = remember(prefs.selectedPatientId, medicines, activeConditions, activeAllergies, isOnline) {
        "ix_cabinet|${prefs.selectedPatientId.orEmpty()}|${medicines.joinToString(",") { "${it.id}:${it.name}" }}|${activeConditions.joinToString(",")}|${activeAllergies.joinToString(",")}|$isOnline"
    }
    val initialCabinetSnapshot = remember(cabinetCacheKey, screenCache) {
        screenCache?.get<CachedCabinetSafetySnapshot>(cabinetCacheKey)
    }

    var animationComplete by remember {
        mutableStateOf(screenCache?.getFlag("ix_loader_shown") == true || initialCabinetSnapshot != null)
    }

    // Cabinet safety state
    var distinctMedications by remember { mutableStateOf(initialCabinetSnapshot?.distinctMedications.orEmpty()) }
    var neglectedCount by remember { mutableStateOf(initialCabinetSnapshot?.neglectedCount ?: 0) }
    var cabinetLoading by remember { mutableStateOf(false) }
    var cabinetInteractions by remember { mutableStateOf(initialCabinetSnapshot?.interactions.orEmpty()) }
    var fdaSafety by remember { mutableStateOf(initialCabinetSnapshot?.fdaSafety) }

    // Sandbox state (starts empty, matching InteractionsPage.tsx line 97)
    var sandboxDrugs by remember { mutableStateOf<List<Medicine>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var searchingDrug by remember { mutableStateOf(false) }
    var sandboxLoading by remember { mutableStateOf(false) }
    var sandboxInteractions by remember { mutableStateOf<List<ParsedInteraction>>(emptyList()) }
    var sandboxFdaSafety by remember { mutableStateOf<FdaMultiSafetySnapshot?>(null) }

    // AI Plain-English Translation per card
    var explanations by remember { mutableStateOf<Map<String, PlainExplanationState>>(emptyMap()) }
    var expandedExplanationKey by remember { mutableStateOf<String?>(null) }

    // Holistic & Food Safety state
    var lifestyleFactors by remember { mutableStateOf<List<String>>(emptyList()) }
    var customFactorInput by remember { mutableStateOf("") }
    var customFactors by remember { mutableStateOf<List<String>>(emptyList()) }
    var holisticLoading by remember { mutableStateOf(false) }
    var holisticReport by remember { mutableStateOf<List<HolisticInteractionItem>>(emptyList()) }
    var autoHolisticReport by remember { mutableStateOf(initialCabinetSnapshot?.autoHolistic.orEmpty()) }

    suspend fun evaluateFdaSafety(targetMeds: List<Medicine>): FdaMultiSafetySnapshot {
        val localFallback = LocalClinicalSafetyFallback.evaluate(targetMeds, activeConditions, activeAllergies)
        if (!isOnline || targetMeds.isEmpty()) return localFallback
        return runCatching {
            val payload = buildJsonObject {
                put(
                    "medications",
                    JsonArray(
                        targetMeds.map { m ->
                            buildJsonObject {
                                put("name", m.name)
                                m.genericName?.let { put("genericName", it) }
                            }
                        }
                    ),
                )
                put(
                    "patientContext",
                    buildJsonObject {
                        currentPatient?.age?.let { put("age", it) }
                        (currentPatient?.gender ?: profile?.gender)?.let { put("gender", it) }
                        put("conditions", JsonArray(activeConditions.map { JsonPrimitive(it) }))
                        put("allergies", JsonArray(activeAllergies.map { JsonPrimitive(it) }))
                    },
                )
            }
            val resp = apiService.checkFdaMultiSafety(payload)
            parseFdaMultiSafetyJson(resp, localFallback)
        }.getOrDefault(localFallback)
    }

    // Cabinet evaluation effect (serves ScreenDataCache synchronously on revisits)
    LaunchedEffect(cabinetCacheKey, activeTab) {
        if (activeTab != "cabinet") return@LaunchedEffect

        val cached = screenCache?.get<CachedCabinetSafetySnapshot>(cabinetCacheKey)
        if (cached != null) {
            distinctMedications = cached.distinctMedications
            neglectedCount = cached.neglectedCount
            fdaSafety = cached.fdaSafety
            cabinetInteractions = cached.interactions
            autoHolisticReport = cached.autoHolistic
            cabinetLoading = false
            animationComplete = true
            return@LaunchedEffect
        }

        val (distinct, neg) = deduplicateMedications(medicines, searchEngine)
        distinctMedications = distinct
        neglectedCount = neg

        if (medicines.isEmpty()) {
            cabinetInteractions = emptyList()
            fdaSafety = null
            autoHolisticReport = emptyList()
            cabinetLoading = false
            return@LaunchedEffect
        }

        cabinetLoading = distinct.size >= 2
        val freshFda: FdaMultiSafetySnapshot?
        val freshIx: List<ParsedInteraction>
        val freshHolistic: List<HolisticInteractionItem>
        coroutineScope {
            val fdaJob = async { evaluateFdaSafety(distinct) }
            val ixJob = async {
                if (distinct.size >= 2) checkCombinedDrugInteractions(distinct, isOnline, searchEngine, apiService)
                else emptyList()
            }
            val holisticJob = async { FoodDrugCsvEngine.getAutomaticHolisticForMeds(context, medicines) }
            freshFda = fdaJob.await()
            freshIx = ixJob.await()
            freshHolistic = holisticJob.await()
        }
        fdaSafety = freshFda
        cabinetInteractions = freshIx
        autoHolisticReport = freshHolistic
        screenCache?.put(
            cabinetCacheKey,
            CachedCabinetSafetySnapshot(
                distinctMedications = distinct,
                neglectedCount = neg,
                interactions = freshIx,
                fdaSafety = freshFda,
                autoHolistic = freshHolistic,
            ),
        )
        screenCache?.setFlag("ix_loader_shown", true)
        cabinetLoading = false
    }

    // Sandbox evaluation effect
    LaunchedEffect(sandboxDrugs, activeTab, isOnline) {
        if (activeTab != "sandbox") return@LaunchedEffect
        val (distinctSandbox, _) = deduplicateMedications(sandboxDrugs, searchEngine)
        if (distinctSandbox.isEmpty()) {
            sandboxFdaSafety = null
            sandboxInteractions = emptyList()
            return@LaunchedEffect
        }
        sandboxLoading = distinctSandbox.size >= 2
        coroutineScope {
            val fdaJob = async { evaluateFdaSafety(distinctSandbox) }
            val ixJob = async {
                if (distinctSandbox.size >= 2) checkCombinedDrugInteractions(distinctSandbox, isOnline, searchEngine, apiService)
                else emptyList()
            }
            sandboxFdaSafety = fdaJob.await()
            sandboxInteractions = ixJob.await()
        }
        sandboxLoading = false
    }

    // Sandbox spelling / fuzzy autocomplete
    LaunchedEffect(searchQuery, isOnline) {
        val q = searchQuery.trim()
        if (q.length < 2) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(240L)
        searchingDrug = true
        val localHits = searchEngine.fuzzySearch(q, limit = 6).map { it.name }
        val onlineHits = if (isOnline) {
            runCatching {
                val url = "https://rxnav.nlm.nih.gov/REST/spellingsuggestions.json?name=${Uri.encode(q)}"
                val res = apiService.fetchExternalJson(url)
                (res["suggestionGroup"]?.jsonObject
                    ?.get("suggestionList")?.jsonObject
                    ?.get("suggestion") as? JsonArray)
                    ?.mapNotNull { it.jsonPrimitive.content }
                    ?: emptyList()
            }.getOrDefault(emptyList())
        } else emptyList()
        suggestions = (localHits + onlineHits).distinctBy { it.lowercase() }.take(8)
        searchingDrug = false
    }

    // Automatic food-drug scan for sandbox tab (cabinet tab is cached above)
    val activeHolisticMeds = if (activeTab == "cabinet") medicines else sandboxDrugs
    LaunchedEffect(activeTab, sandboxDrugs) {
        if (activeTab == "sandbox") {
            autoHolisticReport = FoodDrugCsvEngine.getAutomaticHolisticForMeds(context, sandboxDrugs)
        }
    }

    val displayedHolisticReport = when {
        holisticReport.isNotEmpty() -> holisticReport
        lifestyleFactors.isEmpty() -> autoHolisticReport
        else -> emptyList()
    }

    fun buildOfflinePlainEnglish(ix: ParsedInteraction): String {
        val riskText = ix.clinicalDetails.mechanism.ifBlank { ix.description }
        val actionText = ix.clinicalDetails.actionAdvice.ifBlank {
            ix.clinicalDetails.spacingHours?.let { hrs ->
                "Space doses of **${ix.drug1}** and **${ix.drug2}** by at least **$hrs hours**."
            } ?: "Avoid combining **${ix.drug1}** and **${ix.drug2}** without consulting your doctor or pharmacist."
        }
        val monitorText = "Contact a healthcare provider immediately if you experience unusual dizziness, bleeding, stomach pain, or unexpected symptoms."
        return "- **What happens:** $riskText\n- **What to do:** $actionText\n- **When to seek help:** $monitorText"
    }

    fun togglePlainEnglish(key: String, ix: ParsedInteraction) {
        if (expandedExplanationKey == key) {
            expandedExplanationKey = null
            return
        }
        expandedExplanationKey = key
        if (!explanations[key]?.text.isNullOrBlank()) return

        haptics.impact(HapticImpactStyle.LIGHT, view)
        if (!isOnline) {
            explanations = explanations + (key to PlainExplanationState(false, buildOfflinePlainEnglish(ix)))
            return
        }
        explanations = explanations + (key to PlainExplanationState(true, ""))
        scope.launch {
            val text = runCatching {
                val payload = buildJsonObject {
                    put(
                        "messages",
                        JsonArray(
                            listOf(
                                buildJsonObject {
                                    put("role", "user")
                                    put(
                                        "text",
                                        """Explain this clinical drug-drug interaction in simple, plain English for a patient.
Keep it extremely concise (maximum 3 bullet points, under 80 words total).
Detail:
- The specific risk in simple terms
- Clear instructions on what the patient should do (spacing, avoidance)
- Clear advice on when to call a doctor

Technical Description: "${ix.description}" between "${ix.drug1}" and "${ix.drug2}".""",
                                    )
                                }
                            )
                        ),
                    )
                    put("medicines", JsonArray(emptyList()))
                    put("doseLogs", JsonArray(emptyList()))
                }
                apiService.chat(payload).text.takeIf { it.isNotBlank() }
            }.getOrNull() ?: buildOfflinePlainEnglish(ix)

            explanations = explanations + (key to PlainExplanationState(false, text))
        }
    }

    fun addSandboxDrug(rawName: String) {
        val clean = rawName.trim()
        if (clean.isEmpty()) return
        scope.launch {
            val alreadyExists = sandboxDrugs.any { searchEngine.isSameDrugSubstance(it.name, clean) }
            if (alreadyExists) return@launch
            searchingDrug = true
            val rxcui = if (isOnline) {
                runCatching {
                    val url = "https://rxnav.nlm.nih.gov/REST/rxcui.json?name=${Uri.encode(clean)}&search=1"
                    val res = apiService.fetchExternalJson(url)
                    (res["idGroup"]?.jsonObject?.get("rxnormId") as? JsonArray)
                        ?.firstOrNull()?.jsonPrimitive?.content
                }.getOrNull()
            } else null
            haptics.impact(HapticImpactStyle.MEDIUM, view)
            sandboxDrugs = sandboxDrugs + Medicine(id = clean, name = clean, rxcui = rxcui)
            searchQuery = ""
            suggestions = emptyList()
            searchingDrug = false
        }
    }

    fun runHolisticAnalysis() {
        if (activeHolisticMeds.isEmpty() || lifestyleFactors.isEmpty()) return
        haptics.impact(HapticImpactStyle.MEDIUM, view)
        holisticLoading = true
        scope.launch {
            val results = if (isOnline) {
                runCatching {
                    val payload = buildJsonObject {
                        put(
                            "medicines",
                            JsonArray(
                                activeHolisticMeds.map { m ->
                                    buildJsonObject {
                                        put("id", m.id)
                                        put("name", m.name)
                                        put("dosage", m.dosage)
                                        m.genericName?.let { put("genericName", it) }
                                    }
                                }
                            ),
                        )
                        put("lifestyleFactors", JsonArray(lifestyleFactors.map { JsonPrimitive(it) }))
                    }
                    val res = apiService.checkHolisticSafety(payload)
                    val arr = res["interactions"] as? JsonArray ?: JsonArray(emptyList())
                    arr.mapNotNull { el ->
                        runCatching {
                            val o = el.jsonObject
                            val factor = o["factor"]?.jsonPrimitive?.content.orEmpty()
                            val matchesSelected = lifestyleFactors.any { lf ->
                                factor.equals(lf, ignoreCase = true) ||
                                    factor.contains(lf, ignoreCase = true) ||
                                    lf.contains(factor, ignoreCase = true)
                            }
                            if (!matchesSelected) return@runCatching null
                            HolisticInteractionItem(
                                factor = factor,
                                risk = o["risk"]?.jsonPrimitive?.content ?: "Low",
                                affectedMedicines = (o["affectedMedicines"] as? JsonArray)
                                    ?.mapNotNull { it.jsonPrimitive.content } ?: emptyList(),
                                mechanism = o["mechanism"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() },
                                explanation = o["explanation"]?.jsonPrimitive?.content.orEmpty(),
                                advice = o["advice"]?.jsonPrimitive?.content.orEmpty(),
                            )
                        }.getOrNull()
                    }.takeIf { it.isNotEmpty() }
                }.getOrNull() ?: FoodDrugCsvEngine.evaluateOfflineHolistic(context, activeHolisticMeds, lifestyleFactors)
            } else {
                FoodDrugCsvEngine.evaluateOfflineHolistic(context, activeHolisticMeds, lifestyleFactors)
            }
            holisticReport = results
            holisticLoading = false
        }
    }

    fun shareSafetyReport() {
        haptics.impact(HapticImpactStyle.MEDIUM, view)
        val dateStr = SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date())
        val activeList = if (activeTab == "cabinet") medicines else sandboxDrugs
        val activeIx = if (activeTab == "cabinet") cabinetInteractions else sandboxInteractions
        val report = buildString {
            appendLine("🛡️ Dawa Lens Safety & Interactions Report")
            appendLine("Generated on: $dateStr")
            appendLine()
            appendLine(if (activeTab == "cabinet") "=== CABINET MEDICATIONS ===" else "=== SANDBOX MEDICATIONS ===")
            if (activeList.isEmpty()) {
                appendLine("No medications currently listed.")
            } else {
                activeList.forEach { m ->
                    appendLine("- ${m.name}${m.genericName?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()}")
                }
            }
            appendLine()
            if (activeIx.isNotEmpty()) {
                appendLine("Detected Interactions (${activeIx.size}):")
                activeIx.forEach { inter ->
                    val sev = if (inter.severity == "high") "SEVERE" else "WARNING"
                    appendLine("[$sev] ${inter.drug1} & ${inter.drug2}")
                    appendLine(inter.description)
                    appendLine()
                }
            }
            if (displayedHolisticReport.isNotEmpty()) {
                appendLine("=== HOLISTIC & LIFESTYLE SAFETY ===")
                displayedHolisticReport.forEach { h ->
                    appendLine("[${h.risk.uppercase()} RISK] ${h.factor}")
                    if (h.affectedMedicines.isNotEmpty()) {
                        appendLine("Affects: ${h.affectedMedicines.joinToString(", ")}")
                    }
                    h.mechanism?.let { appendLine("Mechanism: $it") }
                    appendLine("Explanation: ${h.explanation.replace(Regex("[*#]"), "")}")
                    appendLine("Advice: ${h.advice.replace(Regex("[*#]"), "")}")
                    appendLine()
                }
            }
            append("Disclaimer: Generated by Dawa Lens for clinical education. Always consult a licensed pharmacist or physician before changing your medication regimen.")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Dawa Lens Medication Safety Report")
            putExtra(Intent.EXTRA_TEXT, report)
        }
        context.startActivity(Intent.createChooser(intent, "Share Safety Report").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    if (activeTab == "cabinet" && distinctMedications.size >= 2 && cabinetLoading && !animationComplete) {
        PremiumLoader(
            onComplete = { animationComplete = true },
            durationPerStepMs = 950L,
        )
    }

    val activeFda = if (activeTab == "cabinet") fdaSafety else sandboxFdaSafety
    val activeConflictsCount = if (activeTab == "cabinet") cabinetInteractions.size else sandboxInteractions.size

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Unified Editorial Split Hero (`ScreenHeroImage` 1:1 with InteractionsPage.tsx)
        item(key = "ix_hero", contentType = "hero") {
        ScreenHeroImage(
            indexLabel = "01",
            assetPath = "images/screens/interactions-safety.webp",
            alt = "Pharmacist consulting with a patient about medication safety",
            eyebrow = "Clinical Safety · Interaction Guard",
            title = if (activeTab == "cabinet") "Drug Interactions" else "Safety Sandbox",
            accentWord = if (activeTab == "cabinet") "Interactions" else "Sandbox",
            subtitle = if (activeTab == "cabinet") {
                "Screen your active prescriptions for drug-drug conflicts, FDA boxed warnings, and Ugandan dietary interactions."
            } else {
                "Test pharmacological interactions between arbitrary medicines and local Ugandan diets."
            },
            metrics = listOf(
                ScreenHeroMetric("Active Meds", "${distinctMedications.size}"),
                ScreenHeroMetric("Conflicts", "$activeConflictsCount"),
            ),
            actions = {
                EditorialIconActionButton(
                    icon = DawaIcons.Share2,
                    contentDescription = "Share Safety Report",
                    onClick = { shareSafetyReport() },
                    size = 42.dp,
                    iconSize = 18.dp,
                )
            },
        )

        }

        // Editorial Segmented Pill Switcher
        item(key = "ix_tabs", contentType = "tabs") {
        EditorialSegmentRail(
            options = listOf("cabinet" to "Cabinet Safety", "sandbox" to "Safety Sandbox"),
            selected = activeTab,
            onSelect = { next ->
                haptics.selection(view)
                activeTab = next
                holisticReport = emptyList()
            },
        )

        }

        // Clinical Disclaimer
        item(key = "ix_disclaimer", contentType = "banner") {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = palette.secondary.copy(alpha = 0.50f),
            border = BorderStroke(1.dp, palette.border.copy(alpha = 0.75f)),
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = DawaIcons.Info,
                    contentDescription = null,
                    tint = palette.warning,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(16.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "CLINICAL DECISION SUPPORT NOTICE",
                        style = typo.monoEyebrow.copy(color = palette.foreground, fontSize = 9.5.sp),
                    )
                    Text(
                        text = "Interaction checks cross-reference NLM RxNav, openFDA labeling, and Ugandan dietary pharmacology. Never stop a prescribed medication without consulting your clinician or pharmacist.",
                        style = typo.caption.copy(color = palette.mutedForeground, lineHeight = 18.sp),
                    )
                }
            }
        }

        }

        // FDA Clinical Safety Intelligence Block (shown whenever FDA / duplication / comorbidity / allergen alerts exist)
        val isTabLoading = if (activeTab == "cabinet") cabinetLoading else sandboxLoading
        if (!isTabLoading && activeFda != null && activeFda.hasAnyAlerts) {
            item(key = "ix_fda_alerts", contentType = "fda_alerts") {
            FdaClinicalSafetySection(
                fda = activeFda,
                interactionCount = activeConflictsCount,
                onResolveWithAi = {
                    val medNames = (if (activeTab == "cabinet") distinctMedications else sandboxDrugs).map { it.name }
                    val prompt = buildString {
                        append("Please review my medication safety alerts for **${medNames.joinToString(", ")}** and advise how to resolve them safely:\n")
                        activeFda.duplicateTherapies.forEach {
                            append("- Duplicate Therapy (${it.sharedClass}): ${it.drug1} + ${it.drug2} — ${it.warning}\n")
                        }
                        activeFda.boxedWarnings.forEach {
                            append("- FDA Boxed Warning (${it.drugName}): ${it.warning.take(180)}\n")
                        }
                        activeFda.contraindicationAlerts.forEach {
                            append("- Condition Conflict (${it.condition} with ${it.drugName}): ${it.detail}\n")
                        }
                        activeFda.allergenAlerts.forEach {
                            append("- Allergen Alert (${it.allergy} with ${it.drugName}): ${it.detail}\n")
                        }
                        val ixList = if (activeTab == "cabinet") cabinetInteractions else sandboxInteractions
                        ixList.forEach {
                            append("- Drug Interaction (${it.severity.uppercase()}): ${it.drug1} + ${it.drug2} — ${it.description}\n")
                        }
                    }
                    onConsultDawaGpt(prompt)
                },
            )
            }
        }

        // TAB 1: CABINET SAFETY / TAB 2: SANDBOX
        item(key = "ix_tab_body_$activeTab", contentType = "tab_body") {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (activeTab == "cabinet") {
            if (neglectedCount > 0) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = palette.primary.copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.22f)),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(DawaIcons.Info, contentDescription = null, tint = palette.primary, modifier = Modifier.size(16.dp))
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = palette.primary)) {
                                    append("Smart Deduplication: ")
                                }
                                append("Neglected $neglectedCount duplicate medication ${if (neglectedCount == 1) "entry" else "entries"} (same active drug substance). Evaluating interactions across your distinct medications.")
                            },
                            style = typo.caption.copy(color = palette.foreground, lineHeight = 18.sp),
                        )
                    }
                }
            }

            when {
                medicines.size < 2 -> {
                    EditorialCard(contentPadding = PaddingValues(32.dp)) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(palette.muted.copy(alpha = 0.6f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(DawaIcons.ShieldAlert, contentDescription = null, tint = palette.mutedForeground, modifier = Modifier.size(24.dp))
                            }
                            Text(
                                text = "Add at least two active medications to your cabinet to run automatic drug-drug interaction screening.",
                                style = typo.bodySmall.copy(color = palette.mutedForeground, fontWeight = FontWeight.Medium),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                distinctMedications.size < 2 -> {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = palette.warning.copy(alpha = 0.06f),
                        border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.30f)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(DawaIcons.Info, contentDescription = null, tint = palette.warning, modifier = Modifier.size(24.dp))
                            Text("Single Unique Medication Detected", style = typo.titleSmall.copy(fontWeight = FontWeight.Bold))
                            Text(
                                text = "Your cabinet contains duplicate records of ${distinctMedications.firstOrNull()?.name ?: "the same medicine"}. Add another distinct medication to evaluate drug-drug interactions.",
                                style = typo.caption.copy(color = palette.mutedForeground),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                cabinetLoading -> {
                    PageLoader(inline = true, label = "Cross-referencing clinical interaction registries...")
                }
                cabinetInteractions.isEmpty() && (activeFda == null || !activeFda.hasAnyAlerts) -> {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = palette.success.copy(alpha = 0.07f),
                        border = BorderStroke(1.dp, palette.success.copy(alpha = 0.25f)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(DawaIcons.CheckCircle, contentDescription = null, tint = palette.success, modifier = Modifier.size(38.dp))
                            Text(
                                text = "No drug-drug interactions detected between your saved medicines.",
                                style = typo.titleSmall.copy(color = palette.success, fontWeight = FontWeight.SemiBold),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                cabinetInteractions.isNotEmpty() -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(DawaIcons.AlertTriangle, contentDescription = null, tint = palette.warning, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Interactions Detected (${cabinetInteractions.size})",
                            style = typo.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                    cabinetInteractions.forEachIndexed { idx, ix ->
                        val key = "cabinet-$idx"
                        InteractionCard(
                            ix = ix,
                            isExpanded = expandedExplanationKey == key,
                            explanationState = explanations[key],
                            onTogglePlainEnglish = { togglePlainEnglish(key, ix) },
                            onConsultDawaGpt = {
                                onConsultDawaGpt(
                                    """I noticed a potential clinical medication interaction between **${ix.drug1}** and **${ix.drug2}** (Severity: ${ix.severity.uppercase()}).
Description: "${ix.description}"

Please provide concise, patient-friendly guidance:
1. What is the real pharmacological risk in simple terms?
2. Can I take these safely with proper spacing (e.g. 2-4 hours apart), or should one be avoided or substituted?
3. What warning symptoms should I watch for, and when should I contact my doctor?"""
                                )
                            },
                        )
                    }
                }
            }
        } else {
            // TAB 2: SAFETY SANDBOX
            EditorialCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "SANDBOX DRUG INVENTORY",
                        style = typo.monoEyebrow.copy(color = palette.mutedForeground, fontSize = 10.5.sp),
                    )
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search and add a drug (e.g. Aspirin, Ibuprofen)") },
                        leadingIcon = { Icon(DawaIcons.Search, contentDescription = null, modifier = Modifier.size(17.dp)) },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(DawaIcons.ClosePlain, contentDescription = "Clear", modifier = Modifier.size(15.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (suggestions.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = palette.secondary.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, palette.border),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "SUGGESTIONS:",
                                    style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground),
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    suggestions.forEach { s ->
                                        Surface(
                                            modifier = Modifier.clickable { addSandboxDrug(s) },
                                            shape = RoundedCornerShape(10.dp),
                                            color = palette.primary.copy(alpha = 0.08f),
                                            border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.20f)),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Icon(DawaIcons.Plus, contentDescription = null, tint = palette.primary, modifier = Modifier.size(11.dp))
                                                Text(s, style = typo.caption.copy(color = palette.primary, fontWeight = FontWeight.SemiBold))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else if (searchQuery.trim().length >= 2 && !searchingDrug) {
                        Row(
                            modifier = Modifier
                                .clickable { addSandboxDrug(searchQuery) }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(DawaIcons.Plus, contentDescription = null, tint = palette.primary, modifier = Modifier.size(14.dp))
                            Text(
                                text = "Add \"${searchQuery.trim()}\" directly",
                                style = typo.caption.copy(color = palette.primary, fontWeight = FontWeight.Bold),
                            )
                        }
                    }

                    HorizontalDivider(color = palette.border.copy(alpha = 0.55f))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    haptics.impact(HapticImpactStyle.MEDIUM, view)
                                    val toAdd = distinctMedications.filter { m ->
                                        sandboxDrugs.none { d -> d.name.equals(m.name, ignoreCase = true) }
                                    }
                                    sandboxDrugs = sandboxDrugs + toAdd
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = palette.primary.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.24f)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(DawaIcons.Plus, contentDescription = null, tint = palette.primary, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "LOAD CABINET MEDS",
                                    style = typo.monoEyebrow.copy(color = palette.primary, fontSize = 10.sp),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        if (sandboxDrugs.isNotEmpty()) {
                            EditorialIconActionButton(
                                icon = DawaIcons.Trash2,
                                contentDescription = "Clear Sandbox",
                                onClick = {
                                    haptics.impact(HapticImpactStyle.HEAVY, view)
                                    sandboxDrugs = emptyList()
                                    sandboxInteractions = emptyList()
                                },
                                size = 44.dp,
                                iconSize = 18.dp,
                                containerColor = palette.destructive.copy(alpha = 0.10f),
                                contentColor = palette.destructive,
                                borderColor = palette.destructive.copy(alpha = 0.24f),
                            )
                        }
                    }
                }
            }

            if (sandboxDrugs.isNotEmpty()) {
                EditorialCard(contentPadding = PaddingValues(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "SANDBOX DRUGS (${sandboxDrugs.size})",
                            style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground),
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            sandboxDrugs.forEach { d ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = palette.secondary,
                                    border = BorderStroke(1.dp, palette.border),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 12.dp, end = 5.dp, top = 5.dp, bottom = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(d.name, style = typo.caption.copy(fontWeight = FontWeight.SemiBold, color = palette.foreground))
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .clickable {
                                                    haptics.selection(view)
                                                    sandboxDrugs = sandboxDrugs.filterNot { it.name == d.name }
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = DawaIcons.ClosePlain,
                                                contentDescription = "Remove ${d.name}",
                                                tint = palette.mutedForeground,
                                                modifier = Modifier.size(13.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            when {
                sandboxDrugs.size < 2 -> {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = palette.muted.copy(alpha = 0.25f),
                        border = BorderStroke(1.dp, palette.border.copy(alpha = 0.6f)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(DawaIcons.ShieldAlert, contentDescription = null, tint = palette.mutedForeground, modifier = Modifier.size(24.dp))
                            Text(
                                text = "Add at least two medications to sandbox to check for drug-drug interactions.",
                                style = typo.caption.copy(color = palette.mutedForeground, fontWeight = FontWeight.Medium),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                sandboxLoading -> {
                    PageLoader(inline = true, label = "Checking sandbox combinations...")
                }
                sandboxInteractions.isEmpty() -> {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = palette.success.copy(alpha = 0.07f),
                        border = BorderStroke(1.dp, palette.success.copy(alpha = 0.25f)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(DawaIcons.CheckCircle, contentDescription = null, tint = palette.success, modifier = Modifier.size(36.dp))
                            Text(
                                text = "No drug-drug interactions detected between Sandbox medicines.",
                                style = typo.titleSmall.copy(color = palette.success, fontWeight = FontWeight.SemiBold),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                else -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(DawaIcons.AlertTriangle, contentDescription = null, tint = palette.warning, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Sandbox Interactions Detected (${sandboxInteractions.size})",
                            style = typo.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                    sandboxInteractions.forEachIndexed { idx, ix ->
                        val key = "sandbox-$idx"
                        InteractionCard(
                            ix = ix,
                            isExpanded = expandedExplanationKey == key,
                            explanationState = explanations[key],
                            onTogglePlainEnglish = { togglePlainEnglish(key, ix) },
                            onConsultDawaGpt = {
                                onConsultDawaGpt(
                                    "Explain the clinical risk of combining **${ix.drug1}** and **${ix.drug2}** (${ix.severity.uppercase()}): ${ix.description}. Can they be spaced safely?"
                                )
                            },
                        )
                    }
                }
            }
        }
        }
        }

        // 02 / HOLISTIC & FOOD SAFETY SECTION (Available on BOTH Cabinet and Sandbox tabs!)
        item(key = "ix_holistic_selector", contentType = "holistic_selector") {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        HorizontalDivider(modifier = Modifier.padding(top = 12.dp), color = palette.border.copy(alpha = 0.75f))

        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    EditorialEyebrow(index = "02", label = "Local Diet & Lifestyle Matrix", dotColor = palette.primary)
                    Text(
                        text = "Holistic & Food Safety",
                        style = typo.displaySmall.copy(fontSize = 24.sp, color = palette.foreground),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Check specific foods, Ugandan staples, herbs, and drinks against your ${if (activeTab == "cabinet") "cabinet" else "sandbox"} medications.",
                        style = typo.caption.copy(color = palette.mutedForeground),
                    )
                }
            }

            // Analyze + Clear Controls
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (lifestyleFactors.isNotEmpty()) {
                    EditorialIconActionButton(
                        icon = DawaIcons.RefreshCw,
                        contentDescription = "Clear selected factors",
                        onClick = {
                            haptics.selection(view)
                            lifestyleFactors = emptyList()
                            holisticReport = emptyList()
                        },
                        size = 46.dp,
                        iconSize = 18.dp,
                    )
                }
                val holisticInteraction = remember { MutableInteractionSource() }
                val holisticPressed by holisticInteraction.collectIsPressedAsState()
                val holisticEnabled = !holisticLoading && lifestyleFactors.isNotEmpty() && activeHolisticMeds.isNotEmpty()
                Button(
                    onClick = { runHolisticAnalysis() },
                    enabled = holisticEnabled,
                    interactionSource = holisticInteraction,
                    shape = DawaShapes.pill,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .specularGlassSheen(
                            pressed = holisticPressed,
                            enabled = holisticEnabled,
                            shape = DawaShapes.pill,
                            triggerKey = lifestyleFactors.size,
                        ),
                ) {
                    Icon(DawaIcons.Sparkles, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (holisticLoading) "Checking…"
                        else if (lifestyleFactors.isNotEmpty()) "Check Safety (${lifestyleFactors.size})"
                        else "Check Safety",
                        style = typo.labelMedium.copy(color = Color.White),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Custom Food / Herb Form
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = customFactorInput,
                    onValueChange = { customFactorInput = it },
                    placeholder = { Text("Add food, herb, or drink (e.g. Matooke, Mukene)...") },
                    singleLine = true,
                    shape = DawaShapes.pill,
                    modifier = Modifier.weight(1f),
                )
                EditorialIconActionButton(
                    icon = DawaIcons.Plus,
                    contentDescription = "Add food or herb",
                    enabled = customFactorInput.isNotBlank(),
                    onClick = {
                        val clean = customFactorInput.trim()
                        if (clean.isNotEmpty()) {
                            haptics.impact(HapticImpactStyle.LIGHT, view)
                            if (customFactors.none { it.equals(clean, ignoreCase = true) } &&
                                AVAILABLE_LIFESTYLE_FACTORS.none { it.id.equals(clean, ignoreCase = true) }
                            ) {
                                customFactors = customFactors + clean
                            }
                            if (lifestyleFactors.none { it.equals(clean, ignoreCase = true) }) {
                                lifestyleFactors = lifestyleFactors + clean
                            }
                            customFactorInput = ""
                        }
                    },
                    size = 48.dp,
                    iconSize = 20.dp,
                    containerColor = if (customFactorInput.isNotBlank()) palette.primary else palette.secondary,
                    contentColor = if (customFactorInput.isNotBlank()) Color.White else palette.mutedForeground,
                    borderColor = if (customFactorInput.isNotBlank()) palette.primary else palette.border,
                )
            }

            // Custom Factors Chips
            if (customFactors.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "YOUR CUSTOM FOODS & HERBS",
                        style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        customFactors.forEach { factor ->
                            val selected = lifestyleFactors.contains(factor)
                            Surface(
                                modifier = Modifier.clickable {
                                    haptics.selection(view)
                                    lifestyleFactors = if (selected) lifestyleFactors - factor else lifestyleFactors + factor
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) palette.primary else palette.card,
                                border = BorderStroke(1.dp, if (selected) palette.primary else palette.border),
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 11.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = DawaIcons.Utensils,
                                        contentDescription = null,
                                        tint = if (selected) Color.White else palette.mutedForeground,
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Text(
                                        text = factor,
                                        style = typo.caption.copy(
                                            color = if (selected) Color.White else palette.foreground,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                customFactors = customFactors - factor
                                                lifestyleFactors = lifestyleFactors - factor
                                                holisticReport = holisticReport.filterNot { it.factor.equals(factor, ignoreCase = true) }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = DawaIcons.ClosePlain,
                                            contentDescription = "Remove $factor",
                                            tint = if (selected) Color.White.copy(alpha = 0.88f) else palette.mutedForeground,
                                            modifier = Modifier.size(12.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Common Lifestyle Factors Icon Chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "COMMON LIFESTYLE FACTORS",
                    style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AVAILABLE_LIFESTYLE_FACTORS.forEach { opt ->
                        val active = lifestyleFactors.contains(opt.id)
                        Surface(
                            modifier = Modifier.clickable {
                                haptics.selection(view)
                                lifestyleFactors = if (active) lifestyleFactors - opt.id else lifestyleFactors + opt.id
                            },
                            shape = RoundedCornerShape(13.dp),
                            color = if (active) palette.primary else palette.card,
                            border = BorderStroke(1.dp, if (active) palette.primary else palette.border),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Icon(
                                    imageVector = opt.icon,
                                    contentDescription = null,
                                    tint = if (active) Color.White else palette.mutedForeground,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = opt.id.uppercase(),
                                    style = typo.monoEyebrow.copy(
                                        fontSize = 10.sp,
                                        color = if (active) Color.White else palette.foreground,
                                    ),
                                )
                            }
                        }
                    }
                }
            }

            // Popular & Ugandan Foods Dropdown + Selected Pills
            val selectedUgandan = remember(lifestyleFactors) {
                POPULAR_UGANDAN_SUGGESTIONS.filter { lifestyleFactors.contains(it) }
            }
            val ugandanFoodOptions = remember(lifestyleFactors) {
                listOf(
                    DropdownOption(
                        value = "",
                        label = if (selectedUgandan.isEmpty()) "Add Ugandan food or herb..." else "${selectedUgandan.size} selected — tap to toggle",
                    )
                ) + POPULAR_UGANDAN_SUGGESTIONS.map { sug ->
                    val active = lifestyleFactors.contains(sug)
                    DropdownOption(
                        value = sug,
                        label = if (active) "✓ $sug" else sug,
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                EditorialFilterDropdown(
                    options = ugandanFoodOptions,
                    selected = "",
                    onSelect = { sug ->
                        if (sug.isNotBlank()) {
                            haptics.selection(view)
                            lifestyleFactors = if (lifestyleFactors.contains(sug)) lifestyleFactors - sug else lifestyleFactors + sug
                        }
                    },
                    prefixLabel = "Local Foods",
                    leadingIcon = DawaIcons.Utensils,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (selectedUgandan.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        selectedUgandan.forEach { sug ->
                            Surface(
                                shape = DawaShapes.pill,
                                color = palette.primary.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.45f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 11.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = sug,
                                        style = typo.caption.copy(
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = palette.primary,
                                        ),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                haptics.selection(view)
                                                lifestyleFactors = lifestyleFactors - sug
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = DawaIcons.ClosePlain,
                                            contentDescription = "Remove $sug",
                                            tint = palette.primary,
                                            modifier = Modifier.size(11.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }
        }

            if (holisticLoading) {
                item(key = "ix_holistic_loading", contentType = "loading") {
                PageLoader(inline = true, label = "Evaluating dietary pharmacology...")
                }
            } else if (displayedHolisticReport.isNotEmpty()) {
                item(key = "ix_holistic_hdr", contentType = "section_header") {
                Text(
                    text = if (holisticReport.isNotEmpty()) {
                        "SAFETY ANALYSIS (${holisticReport.size})"
                    } else {
                        "DIETARY INTERACTIONS (${displayedHolisticReport.size})"
                    },
                    style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                }

                itemsIndexed(
                    items = displayedHolisticReport,
                    key = { i, h -> "holistic_${i}_${h.factor}" },
                    contentType = { _, _ -> "holistic_card" },
                ) { _, item ->
                    HolisticInteractionCard(item = item)
                }
            } else {
                item(key = "ix_holistic_empty", contentType = "empty") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = palette.muted.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, palette.border.copy(alpha = 0.6f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(DawaIcons.Info, contentDescription = null, tint = palette.mutedForeground, modifier = Modifier.size(24.dp))
                        Text(
                            text = "SELECT OR ADD ANY FOOD TO CHECK SAFETY",
                            style = typo.monoEyebrow.copy(color = palette.foreground, fontSize = 10.sp),
                        )
                        Text(
                            text = "Tap any lifestyle factor or Ugandan staple above, then tap \"Analyze\" for tailored pharmacological guidance.",
                            style = typo.caption.copy(color = palette.mutedForeground),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                }
            }
    }
}

@Composable
private fun FdaClinicalSafetySection(
    fda: FdaMultiSafetySnapshot,
    interactionCount: Int,
    onResolveWithAi: () -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val totalConflicts = fda.totalCount + interactionCount

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(DawaIcons.ShieldAlert, contentDescription = null, tint = palette.destructive, modifier = Modifier.size(17.dp))
            Text(
                text = "FDA CLINICAL SAFETY INTELLIGENCE",
                style = typo.monoEyebrow.copy(color = palette.foreground, fontWeight = FontWeight.Bold, fontSize = 10.5.sp),
            )
        }

        // Watchdog Resolve Action (`MobileWatchdogResolveButton.tsx` 1:1)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onResolveWithAi),
            shape = RoundedCornerShape(18.dp),
            color = if (fda.hasCriticalAlert) palette.destructive.copy(alpha = 0.10f) else palette.primary.copy(alpha = 0.10f),
            border = BorderStroke(
                1.dp,
                if (fda.hasCriticalAlert) palette.destructive.copy(alpha = 0.35f) else palette.primary.copy(alpha = 0.30f),
            ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = DawaIcons.Brain,
                        contentDescription = null,
                        tint = if (fda.hasCriticalAlert) palette.destructive else palette.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Column {
                        Text(
                            text = if (fda.hasCriticalAlert) "Ask DawaGPT to Resolve" else "Consult DawaGPT on Safety",
                            style = typo.labelLarge.copy(
                                color = if (fda.hasCriticalAlert) palette.destructive else palette.primary,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Text(
                            text = "$totalConflicts safety ${if (totalConflicts == 1) "alert" else "alerts"} flagged across regimen",
                            style = typo.caption.copy(color = palette.mutedForeground, fontSize = 11.sp),
                        )
                    }
                }
                Icon(
                    imageVector = DawaIcons.ArrowRight,
                    contentDescription = null,
                    tint = if (fda.hasCriticalAlert) palette.destructive else palette.primary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        fda.duplicateTherapies.forEach { dup ->
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.warning.copy(alpha = 0.10f),
                border = BorderStroke(1.5.dp, palette.warning.copy(alpha = 0.38f)),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(DawaIcons.AlertTriangle, contentDescription = null, tint = palette.warning, modifier = Modifier.size(18.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Surface(
                                shape = DawaShapes.pill,
                                color = palette.warning.copy(alpha = 0.20f),
                            ) {
                                Text(
                                    text = "DUPLICATE THERAPY",
                                    style = typo.monoEyebrow.copy(color = palette.warning, fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                            Text(
                                text = "${dup.drug1} + ${dup.drug2}",
                                style = typo.labelMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(dup.warning, style = typo.caption.copy(color = palette.foreground, lineHeight = 18.sp))
                        if (dup.sharedClass.isNotBlank()) {
                            Text(
                                text = "Shared Pharmacologic Class: ${dup.sharedClass}",
                                style = typo.monoEyebrow.copy(color = palette.mutedForeground, fontSize = 9.sp),
                            )
                        }
                    }
                }
            }
        }

        fda.boxedWarnings.forEach { bw ->
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.destructive.copy(alpha = 0.09f),
                border = BorderStroke(1.5.dp, palette.destructive.copy(alpha = 0.45f)),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(DawaIcons.ShieldAlert, contentDescription = null, tint = palette.destructive, modifier = Modifier.size(17.dp))
                        Text(
                            text = "FDA BOXED WARNING · ${bw.drugName.uppercase()}",
                            style = typo.monoEyebrow.copy(color = palette.destructive, fontWeight = FontWeight.Bold, fontSize = 9.5.sp),
                        )
                    }
                    Text(
                        text = bw.warning.take(420),
                        style = typo.caption.copy(color = palette.foreground, lineHeight = 18.sp),
                    )
                }
            }
        }

        fda.contraindicationAlerts.forEach { ca ->
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.destructive.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, palette.destructive.copy(alpha = 0.32f)),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(DawaIcons.ShieldAlert, contentDescription = null, tint = palette.destructive, modifier = Modifier.size(18.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "COMORBIDITY CONFLICT: ${ca.condition.uppercase()}",
                            style = typo.monoEyebrow.copy(color = palette.destructive, fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                        )
                        Text(ca.drugName, style = typo.labelMedium.copy(fontWeight = FontWeight.Bold))
                        Text(ca.detail, style = typo.caption.copy(color = palette.foreground, lineHeight = 18.sp))
                    }
                }
            }
        }

        fda.allergenAlerts.forEach { aa ->
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.warning.copy(alpha = 0.09f),
                border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.32f)),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(DawaIcons.AlertTriangle, contentDescription = null, tint = palette.warning, modifier = Modifier.size(18.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "ALLERGEN ALERT: ${aa.allergy.uppercase()}",
                            style = typo.monoEyebrow.copy(color = palette.warning, fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                        )
                        Text(aa.drugName, style = typo.labelMedium.copy(fontWeight = FontWeight.Bold))
                        Text(aa.detail, style = typo.caption.copy(color = palette.foreground, lineHeight = 18.sp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InteractionCard(
    ix: ParsedInteraction,
    isExpanded: Boolean,
    explanationState: PlainExplanationState?,
    onTogglePlainEnglish: () -> Unit,
    onConsultDawaGpt: () -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val isHigh = ix.severity.lowercase() in listOf("high", "critical", "severe")
    val accent = if (isHigh) palette.destructive else palette.warning

    EditorialCard(
        borderColor = accent.copy(alpha = 0.38f),
        contentPadding = PaddingValues(0.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(accent),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "${ix.drug1} + ${ix.drug2}",
                            style = typo.titleMedium.copy(fontWeight = FontWeight.Medium, color = palette.foreground),
                        )
                    }
                    Surface(
                        shape = DawaShapes.pill,
                        color = accent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
                    ) {
                        Text(
                            text = if (isHigh) "SEVERE" else "WARNING",
                            style = typo.monoEyebrow.copy(color = accent, fontSize = 9.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                // Clinical Details Badges (`InteractionsPage.tsx` lines 969-991)
                if (ix.clinicalDetails.title.isNotBlank() || ix.clinicalDetails.spacingHours != null || ix.clinicalDetails.organRisk.isNotBlank() || isHigh) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (ix.clinicalDetails.title.isNotBlank()) {
                            Text(
                                text = ix.clinicalDetails.title,
                                style = typo.caption.copy(fontWeight = FontWeight.SemiBold, color = palette.foreground),
                                modifier = Modifier.padding(end = 4.dp, top = 2.dp),
                            )
                        }
                        if (ix.clinicalDetails.spacingHours != null) {
                            Surface(
                                shape = DawaShapes.pill,
                                color = palette.warning.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.28f)),
                            ) {
                                Text(
                                    text = "Space by ${ix.clinicalDetails.spacingHours}+ hrs",
                                    style = typo.monoEyebrow.copy(color = palette.warning, fontSize = 9.sp),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                )
                            }
                        } else if (isHigh) {
                            Surface(
                                shape = DawaShapes.pill,
                                color = palette.destructive.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, palette.destructive.copy(alpha = 0.28f)),
                            ) {
                                Text(
                                    text = "Avoid Combination",
                                    style = typo.monoEyebrow.copy(color = palette.destructive, fontSize = 9.sp),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                )
                            }
                        }
                        if (ix.clinicalDetails.organRisk.isNotBlank()) {
                            Surface(
                                shape = DawaShapes.pill,
                                color = palette.secondary,
                                border = BorderStroke(1.dp, palette.border),
                            ) {
                                Text(
                                    text = "Target: ${ix.clinicalDetails.organRisk}",
                                    style = typo.monoEyebrow.copy(color = palette.mutedForeground, fontSize = 9.sp),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }

                Text(
                    text = ix.description,
                    style = typo.bodySmall.copy(color = palette.mutedForeground, lineHeight = 20.sp),
                )

                // Action Buttons: AI Plain English + Consult DawaGPT Icon-Only
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        modifier = Modifier
                            .height(40.dp)
                            .clip(DawaShapes.pill)
                            .clickable(onClick = onTogglePlainEnglish),
                        shape = DawaShapes.pill,
                        color = palette.primary.copy(alpha = 0.10f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(DawaIcons.Sparkles, contentDescription = null, tint = palette.primary, modifier = Modifier.size(14.dp))
                            Text(
                                text = if (isExpanded) "Close Breakdown" else "AI Plain English",
                                style = typo.caption.copy(color = palette.primary, fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    EditorialIconActionButton(
                        icon = DawaIcons.Brain,
                        contentDescription = "Consult DawaGPT",
                        onClick = onConsultDawaGpt,
                        size = 40.dp,
                        iconSize = 18.dp,
                        containerColor = palette.secondary,
                        contentColor = palette.foreground,
                    )
                }

                AnimatedVisibility(
                    visible = isExpanded,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    Column(modifier = Modifier.padding(top = 6.dp)) {
                        HorizontalDivider(color = palette.border.copy(alpha = 0.5f))
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = palette.secondary.copy(alpha = 0.4f),
                            border = BorderStroke(1.dp, palette.border.copy(alpha = 0.6f)),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(DawaIcons.Brain, contentDescription = null, tint = palette.primary, modifier = Modifier.size(12.dp))
                                    Text(
                                        text = "AI BREAKDOWN GUIDANCE",
                                        style = typo.monoEyebrow.copy(color = palette.primary, fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                    )
                                }
                                if (explanationState?.loading == true) {
                                    BouncingPillsLoader(size = PillLoaderSize.SM)
                                } else {
                                    DawaMarkdownText(
                                        markdown = explanationState?.text.orEmpty(),
                                        textColor = palette.foreground,
                                        fontSize = 12.8.sp,
                                        lineHeight = 19.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HolisticInteractionCard(item: HolisticInteractionItem) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography

    val riskColor = when (item.risk) {
        "High" -> palette.destructive
        "Medium" -> palette.warning
        "Low" -> Color(0xFF3B82F6)
        else -> palette.success
    }
    val riskIcon = when (item.risk) {
        "High" -> DawaIcons.ShieldAlert
        "Medium" -> DawaIcons.AlertTriangle
        "Low" -> DawaIcons.Info
        else -> DawaIcons.CheckCircle
    }

    EditorialCard(
        borderColor = riskColor.copy(alpha = 0.32f),
        contentPadding = PaddingValues(18.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(DawaIcons.Utensils, contentDescription = null, tint = palette.primary, modifier = Modifier.size(16.dp))
                    Text(
                        text = item.factor,
                        style = typo.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    shape = DawaShapes.pill,
                    color = riskColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, riskColor.copy(alpha = 0.30f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(riskIcon, contentDescription = null, tint = riskColor, modifier = Modifier.size(12.dp))
                        Text(
                            text = if (item.risk == "Safe") "SAFE" else "${item.risk.uppercase()} RISK",
                            style = typo.monoEyebrow.copy(color = riskColor, fontSize = 9.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            if (item.affectedMedicines.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "AFFECTS:",
                        style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground),
                        modifier = Modifier.padding(top = 3.dp),
                    )
                    item.affectedMedicines.forEach { med ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = palette.secondary,
                            border = BorderStroke(1.dp, palette.border),
                        ) {
                            Text(
                                text = med,
                                style = typo.caption.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(DawaIcons.CheckCircle, contentDescription = null, tint = palette.success, modifier = Modifier.size(13.dp))
                    Text(
                        text = "No known adverse interaction with your active medication regimen",
                        style = typo.caption.copy(color = palette.success, fontSize = 11.5.sp),
                    )
                }
            }

            if (!item.mechanism.isNullOrBlank()) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = palette.mutedForeground)) {
                            append("MECHANISM: ")
                        }
                        append(item.mechanism)
                    },
                    style = typo.caption.copy(color = palette.foreground, fontSize = 11.5.sp),
                )
            }

            DawaMarkdownText(
                markdown = item.explanation,
                textColor = palette.mutedForeground,
                fontSize = 13.sp,
                lineHeight = 19.sp,
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.secondary.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, palette.border),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(13.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(DawaIcons.Sparkles, contentDescription = null, tint = palette.primary, modifier = Modifier.size(11.dp))
                        Text(
                            text = "CLINICAL SAFETY ADVICE",
                            style = typo.monoEyebrow.copy(color = palette.primary, fontSize = 9.sp, fontWeight = FontWeight.Bold),
                        )
                    }
                    DawaMarkdownText(
                        markdown = item.advice,
                        textColor = palette.foreground,
                        fontSize = 12.8.sp,
                        lineHeight = 18.5.sp,
                    )
                }
            }
        }
    }
}

// ─── Family Hub & Care Circle Screen (`FamilyHubPage.tsx` 1:1) ────────────────

private val PROFILE_COLOR_KEYS = listOf(
    "blue" to "Sapphire",
    "emerald" to "Emerald",
    "violet" to "Violet",
    "rose" to "Rose",
    "amber" to "Amber",
    "teal" to "Teal",
    "indigo" to "Indigo",
    "slate" to "Slate",
)

private data class MemberAdherenceStats(
    val meds: Int,
    val reminders: Int,
    val adherenceRate: Int?,
    val missedToday: Int,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FamilyHubScreen(
    repository: DawaRepository,
    haptics: NativeHapticsManager,
    onNavigate: (String) -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    val patients by repository.patients.collectAsStateWithLifecycle()
    val allMedicines by repository.medicines.collectAsStateWithLifecycle()
    val allReminders by repository.reminders.collectAsStateWithLifecycle()
    val allLogs by repository.doseLogs.collectAsStateWithLifecycle()
    val userProfile by repository.userProfile.collectAsStateWithLifecycle()
    val prefs by repository.prefsFlow.collectAsStateWithLifecycle()

    var editingPatient by remember { mutableStateOf<Patient?>(null) }
    var showPatientSheet by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<Patient?>(null) }

    val todayPrefix = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val sevenDayCutoff = remember { System.currentTimeMillis() - 7L * 86_400_000L }

    fun statsFor(patientId: String?): MemberAdherenceStats {
        val key = patientId ?: ""
        val mCount = allMedicines.count { (it.patientId ?: "") == key }
        val rCount = allReminders.count { (it.patientId ?: "") == key && it.enabled }
        val pLogs = allLogs.filter { (it.patientId ?: "") == key && it.action != "snoozed" }
        val recent = pLogs.filter { l ->
            com.dawainnovation.lens.core.data.repository.ScheduleLogic.parseIsoToDate(l.actionTime)?.time?.let { it >= sevenDayCutoff } == true
        }
        val rate = if (recent.isNotEmpty()) (recent.count { it.action == "taken" } * 100) / recent.size else null
        val missed = pLogs.count { it.action == "missed" && it.actionTime.startsWith(todayPrefix) }
        return MemberAdherenceStats(mCount, rCount, rate, missed)
    }

    val selfStats = remember(allMedicines, allReminders, allLogs) { statsFor(null) }
    val patientStatsMap = remember(patients, allMedicines, allReminders, allLogs) {
        patients.associate { it.id to statsFor(it.id) }
    }

    val selectedPatient = patients.find { it.id == prefs.selectedPatientId }
    val activeStats = if (selectedPatient == null) selfStats else (patientStatsMap[selectedPatient.id] ?: MemberAdherenceStats(0, 0, null, 0))
    val activeAccent = if (selectedPatient == null) palette.primary else DawaJewelBrushes.accentForKey(selectedPatient.color)

    val circleTotal = patients.size + 1
    val circleActiveMeds = allMedicines.size
    val allRates = remember(selfStats, patientStatsMap) {
        (listOfNotNull(selfStats.adherenceRate) + patientStatsMap.values.mapNotNull { it.adherenceRate })
    }
    val circleRate = if (allRates.isNotEmpty()) "${allRates.average().toInt()}%" else "—"
    val circleMissedToday = selfStats.missedToday + patientStatsMap.values.sumOf { it.missedToday }

    if (deleteCandidate != null) {
        val target = deleteCandidate!!
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            icon = {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.destructive.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(DawaIcons.AlertTriangle, contentDescription = null, tint = palette.destructive)
                }
            },
            title = { Text("Delete Health Profile?", style = typo.headlineSmall) },
            text = {
                Text(
                    text = "This will permanently delete the profile for ${target.name}. Associated reminders and medication schedules for this profile will also be unlinked.",
                    style = typo.bodySmall.copy(color = palette.mutedForeground),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            if (prefs.selectedPatientId == target.id) {
                                repository.setSelectedPatient(null)
                            }
                            repository.deletePatient(target.id)
                        }
                        deleteCandidate = null
                    },
                    shape = DawaShapes.pill,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.destructive),
                ) {
                    Text("Delete Profile", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showPatientSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPatientSheet = false },
            containerColor = palette.card,
        ) {
            PatientProfileFormSheet(
                existing = editingPatient,
                onSave = { p ->
                    scope.launch {
                        if (editingPatient != null) repository.updatePatient(p)
                        else repository.addPatient(p)
                        showPatientSheet = false
                    }
                },
            )
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // 01 / Editorial Split Hero (`ScreenHeroImage` 1:1)
        item(key = "fam_hero", contentType = "hero") {
        ScreenHeroImage(
            indexLabel = "01",
            assetPath = "images/screens/family-hub.webp",
            alt = "Multigenerational Ugandan family coordinating daily care",
            eyebrow = "Circle of Care · Family Hub",
            title = "Family Hub & Care Circle",
            accentWord = "Care Circle",
            subtitle = "Coordinate medications, reminders, allergies, and adherence across everyone you care for from one hub.",
            actions = {
                EditorialPillButton(
                    text = "Add Profile",
                    onClick = {
                        haptics.impact(HapticImpactStyle.LIGHT, view)
                        editingPatient = null
                        showPatientSheet = true
                    },
                    trailingChip = {
                        Icon(DawaIcons.UserPlus, contentDescription = null, tint = palette.primary, modifier = Modifier.size(15.dp))
                    },
                )
            },
        )

        }

        // Circle Overview Telemetry Strip
        item(key = "fam_telemetry", contentType = "telemetry") {
        EditorialCard {
            EditorialMetricStrip(
                items = listOf(
                    EditorialMetricItem("Circle", "$circleTotal"),
                    EditorialMetricItem("Active Meds", "$circleActiveMeds", tone = MetricTone.PRIMARY),
                    EditorialMetricItem("Circle Rate", circleRate, tone = MetricTone.SUCCESS),
                    EditorialMetricItem(
                        "Missed Today",
                        "$circleMissedToday",
                        tone = if (circleMissedToday > 0) MetricTone.DANGER else MetricTone.DEFAULT,
                    ),
                ),
            )
        }

        }

        // 02 / Compact Profile Switcher Dropdown + Icon-Only Add Button
        item(key = "fam_switcher", contentType = "switcher") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            EditorialEyebrow(index = "02", label = "Profile Switcher", dotColor = palette.primary)
            val switcherOptions = remember(patients, userProfile?.name) {
                listOf(
                    DropdownOption<String?>(
                        value = null,
                        label = userProfile?.name?.takeIf { it.isNotBlank() } ?: "You (Host)",
                        dotColor = palette.primary,
                    )
                ) + patients.map { p ->
                    DropdownOption<String?>(
                        value = p.id,
                        label = p.name,
                        dotColor = DawaJewelBrushes.accentForKey(p.color),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EditorialFilterDropdown(
                    options = switcherOptions,
                    selected = selectedPatient?.id,
                    onSelect = { id ->
                        haptics.selection(view)
                        scope.launch { repository.setSelectedPatient(id) }
                    },
                    prefixLabel = "Active",
                    leadingIcon = DawaIcons.Users,
                    modifier = Modifier.weight(1f),
                )
                EditorialIconActionButton(
                    icon = DawaIcons.UserPlus,
                    contentDescription = "Add family profile",
                    onClick = {
                        haptics.impact(HapticImpactStyle.LIGHT, view)
                        editingPatient = null
                        showPatientSheet = true
                    },
                    size = 42.dp,
                    iconSize = 18.dp,
                    containerColor = palette.primary.copy(alpha = 0.12f),
                    contentColor = palette.primary,
                    borderColor = palette.primary.copy(alpha = 0.28f),
                )
            }
        }

        }

        // Active Member Spotlight Card (`FamilyHubPage.tsx` lines 690-908)
        item(key = "fam_active_spotlight", contentType = "spotlight") {
        EditorialCard(
            borderColor = activeAccent.copy(alpha = 0.45f),
            contentPadding = PaddingValues(0.dp),
        ) {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(activeAccent),
                )
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(15.dp))
                                    .background(activeAccent),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if ((selectedPatient?.age ?: 99) < 12) DawaIcons.Baby else DawaIcons.User,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Column {
                                Text(
                                    text = selectedPatient?.name ?: (userProfile?.name?.takeIf { it.isNotBlank() } ?: "You (Primary Account)"),
                                    style = typo.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val subMeta = if (selectedPatient != null) {
                                    listOfNotNull(
                                        selectedPatient.relation ?: "Family",
                                        selectedPatient.age?.let { "$it yrs" },
                                        selectedPatient.gender?.replaceFirstChar { it.uppercase() },
                                    ).joinToString(" · ")
                                } else {
                                    "Primary Account · Active Context"
                                }
                                Text(subMeta, style = typo.caption.copy(color = palette.mutedForeground))
                            }
                        }

                        if (selectedPatient != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                EditorialIconActionButton(
                                    icon = DawaIcons.Edit,
                                    contentDescription = "Edit ${selectedPatient.name}",
                                    onClick = {
                                        editingPatient = selectedPatient
                                        showPatientSheet = true
                                    },
                                    size = 40.dp,
                                    iconSize = 17.dp,
                                )
                                EditorialIconActionButton(
                                    icon = DawaIcons.Trash2,
                                    contentDescription = "Delete ${selectedPatient.name}",
                                    onClick = { deleteCandidate = selectedPatient },
                                    size = 40.dp,
                                    iconSize = 17.dp,
                                    containerColor = palette.destructive.copy(alpha = 0.10f),
                                    contentColor = palette.destructive,
                                    borderColor = palette.destructive.copy(alpha = 0.25f),
                                )
                            }
                        } else {
                            Surface(
                                shape = DawaShapes.pill,
                                color = palette.primary.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.25f)),
                            ) {
                                Text(
                                    text = "PRIMARY",
                                    style = typo.monoEyebrow.copy(color = palette.primary, fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }

                    // Conditions & Allergies Clinical Badges
                    val conds = selectedPatient?.conditions ?: userProfile?.conditions.orEmpty()
                    val algs = selectedPatient?.allergies ?: userProfile?.allergies.orEmpty()
                    if (conds.isNotEmpty() || algs.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            conds.forEach { c ->
                                Surface(
                                    shape = DawaShapes.pill,
                                    color = Color(0xFF8B5CF6).copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, Color(0xFF8B5CF6).copy(alpha = 0.28f)),
                                ) {
                                    Text(
                                        text = c,
                                        style = typo.caption.copy(color = Color(0xFF7C3AED), fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                    )
                                }
                            }
                            algs.forEach { a ->
                                Surface(
                                    shape = DawaShapes.pill,
                                    color = palette.destructive.copy(alpha = 0.10f),
                                    border = BorderStroke(1.dp, palette.destructive.copy(alpha = 0.28f)),
                                ) {
                                    Text(
                                        text = "Allergy: $a",
                                        style = typo.caption.copy(color = palette.destructive, fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                    }

                    // 2x2 Semantic Metric Grid
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SpotlightTile(
                            icon = DawaIcons.Pill,
                            iconColor = palette.primary,
                            label = "MEDICINES",
                            value = "${activeStats.meds}",
                            sub = "In active cabinet",
                            modifier = Modifier.weight(1f),
                        )
                        SpotlightTile(
                            icon = DawaIcons.Bell,
                            iconColor = Color(0xFF6366F1),
                            label = "REMINDERS",
                            value = "${activeStats.reminders}",
                            sub = "Active schedules",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val adhTone = when {
                            activeStats.adherenceRate == null -> palette.mutedForeground
                            activeStats.adherenceRate >= 80 -> palette.success
                            activeStats.adherenceRate >= 50 -> palette.warning
                            else -> palette.destructive
                        }
                        SpotlightTile(
                            icon = DawaIcons.TrendingUp,
                            iconColor = palette.success,
                            label = "ADHERENCE",
                            value = activeStats.adherenceRate?.let { "$it%" } ?: "—",
                            valueColor = adhTone,
                            sub = "7-day consistency",
                            modifier = Modifier.weight(1f),
                        )
                        SpotlightTile(
                            icon = DawaIcons.AlertTriangle,
                            iconColor = if (activeStats.missedToday > 0) palette.destructive else palette.mutedForeground,
                            label = "MISSED",
                            value = "${activeStats.missedToday}",
                            valueColor = if (activeStats.missedToday > 0) palette.destructive else palette.foreground,
                            sub = if (activeStats.missedToday > 0) "Attention needed" else "All taken today",
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // Single-row compact action bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = { onNavigate("add_reminder") },
                            shape = DawaShapes.pill,
                            colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                        ) {
                            Icon(DawaIcons.Plus, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(7.dp))
                            Text("Add Schedule", style = typo.labelMedium.copy(color = Color.White, fontWeight = FontWeight.SemiBold), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        EditorialIconActionButton(
                            icon = DawaIcons.Bell,
                            contentDescription = "View Reminders",
                            onClick = { onNavigate("reminders") },
                            size = 46.dp,
                            iconSize = 19.dp,
                            containerColor = palette.card,
                            contentColor = palette.primary,
                            borderColor = palette.border,
                        )
                        EditorialIconActionButton(
                            icon = DawaIcons.History,
                            contentDescription = "Health History",
                            onClick = { onNavigate("history") },
                            size = 46.dp,
                            iconSize = 19.dp,
                            containerColor = palette.card,
                            contentColor = palette.primary,
                            borderColor = palette.border,
                        )
                    }
                }
            }
        }

        }

        // Circle Directory
        item(key = "fam_roster_hdr", contentType = "section_header") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Circle Members",
                style = typo.titleMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            Text(
                text = "$circleTotal Managed",
                style = typo.caption.copy(color = palette.mutedForeground, fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                softWrap = false,
            )
        }

        }

        if (patients.isEmpty()) {
            item(key = "fam_empty", contentType = "empty") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.secondary.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, palette.border),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(palette.primary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(DawaIcons.Sparkles, contentDescription = null, tint = palette.primary, modifier = Modifier.size(22.dp))
                    }
                    Text("Expand Your Circle", style = typo.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Text(
                        text = "Manage health schedules, medications, allergies, and adherence alerts for your family or care clients in one synchronized hub.",
                        style = typo.caption.copy(color = palette.mutedForeground),
                        textAlign = TextAlign.Center,
                    )
                    Button(
                        onClick = {
                            editingPatient = null
                            showPatientSheet = true
                        },
                        shape = DawaShapes.pill,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                        modifier = Modifier.height(44.dp),
                    ) {
                        Icon(DawaIcons.UserPlus, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add First Member", color = Color.White, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            }
        } else {
            // Host Account Card
            item(key = "fam_host_card", contentType = "patient_card") {
            EditorialCard(
                onClick = { scope.launch { repository.setSelectedPatient(null) } },
                borderColor = if (selectedPatient == null) palette.primary else palette.border,
                containerColor = if (selectedPatient == null) palette.primary.copy(alpha = 0.05f) else palette.card,
                contentPadding = PaddingValues(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selectedPatient == null) palette.primary else palette.primary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = DawaIcons.User,
                            contentDescription = null,
                            tint = if (selectedPatient == null) Color.White else palette.primary,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = userProfile?.name?.takeIf { it.isNotBlank() } ?: "You (Primary Account)",
                                style = typo.titleSmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 6.dp),
                            )
                            Surface(
                                shape = DawaShapes.pill,
                                color = palette.primary.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.25f)),
                            ) {
                                Text(
                                    text = "PRIMARY",
                                    style = typo.monoEyebrow.copy(color = palette.primary, fontSize = 8.5.sp, fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                        Text(
                            text = "${selfStats.meds} Meds • ${selfStats.reminders} Reminders" +
                                (selfStats.adherenceRate?.let { " • $it% Adherence" }.orEmpty()),
                            style = typo.caption.copy(color = palette.mutedForeground),
                        )
                    }
                    Icon(DawaIcons.ChevronRight, contentDescription = null, tint = palette.mutedForeground, modifier = Modifier.size(16.dp))
                }
            }

            }

            // Individual Patient Directory Cards
            items(
                items = patients,
                key = { it.id },
                contentType = { "patient_card" },
            ) { pat ->
                val pAccent = DawaJewelBrushes.accentForKey(pat.color)
                val pStats = patientStatsMap[pat.id] ?: MemberAdherenceStats(0, 0, null, 0)
                val isSel = selectedPatient?.id == pat.id

                EditorialCard(
                    onClick = { scope.launch { repository.setSelectedPatient(pat.id) } },
                    borderColor = if (isSel) pAccent else palette.border,
                    containerColor = if (isSel) pAccent.copy(alpha = 0.06f) else palette.card,
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isSel) pAccent else pAccent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if ((pat.age ?: 99) < 12) DawaIcons.Baby else DawaIcons.User,
                                contentDescription = null,
                                tint = if (isSel) Color.White else pAccent,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = pat.name + (pat.age?.let { " ($it yrs)" }.orEmpty()),
                                    style = typo.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 6.dp),
                                )
                                Surface(
                                    modifier = Modifier.widthIn(max = 96.dp),
                                    shape = DawaShapes.pill,
                                    color = pAccent.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, pAccent.copy(alpha = 0.28f)),
                                ) {
                                    Text(
                                        text = (pat.relation ?: if (pat.type == "client") "Client" else "Family").uppercase(),
                                        style = typo.monoEyebrow.copy(color = pAccent, fontSize = 8.5.sp, fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }

                            if (!pat.conditions.isNullOrEmpty() || !pat.allergies.isNullOrEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    pat.conditions?.take(2)?.forEach { c ->
                                        Surface(
                                            shape = DawaShapes.pill,
                                            color = Color(0xFF8B5CF6).copy(alpha = 0.10f),
                                        ) {
                                            Text(
                                                text = c,
                                                style = typo.caption.copy(color = Color(0xFF7C3AED), fontSize = 10.sp),
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                    pat.allergies?.take(2)?.forEach { a ->
                                        Surface(
                                            shape = DawaShapes.pill,
                                            color = palette.destructive.copy(alpha = 0.10f),
                                        ) {
                                            Text(
                                                text = "Allergy: $a",
                                                style = typo.caption.copy(color = palette.destructive, fontSize = 10.sp),
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            Text(
                                text = "${pStats.meds} Meds • ${pStats.reminders} Reminders" +
                                    (pStats.adherenceRate?.let { " • $it% Adherence" }.orEmpty()) +
                                    (if (pStats.missedToday > 0) " • ${pStats.missedToday} missed today" else ""),
                                style = typo.caption.copy(
                                    color = if (pStats.missedToday > 0) palette.destructive else palette.mutedForeground,
                                ),
                            )
                        }
                        Icon(DawaIcons.ChevronRight, contentDescription = null, tint = palette.mutedForeground, modifier = Modifier.size(16.dp))
                    }
                }
            }

            // Phase 5: Cross-Account Invite-Code Caregiver Sharing
            item(key = "family_caregiver_sharing", contentType = "caregiver_sharing") {
                CaregiverSharingCard(repository = repository)
            }
        }
    }
}

@Composable
private fun SpotlightTile(
    icon: ImageVector,
    iconColor: Color,
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier,
    valueColor: Color = DawaTheme.palette.foreground,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = palette.secondary.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, palette.border),
    ) {
        Column(
            modifier = Modifier.padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(iconColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(11.dp))
                }
                Text(
                    text = label,
                    style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = value,
                style = typo.metricNumeral.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold, color = valueColor),
            )
            Text(sub, style = typo.caption.copy(fontSize = 10.5.sp, color = palette.mutedForeground))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PatientProfileFormSheet(
    existing: Patient?,
    onSave: (Patient) -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography

    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var relation by remember { mutableStateOf(existing?.relation ?: "Mother") }
    var ageStr by remember { mutableStateOf(existing?.age?.toString().orEmpty()) }
    var gender by remember { mutableStateOf(existing?.gender ?: "female") }
    var profileType by remember { mutableStateOf(existing?.type ?: "family") }
    var conditionsStr by remember { mutableStateOf(existing?.conditions?.joinToString(", ").orEmpty()) }
    var allergiesStr by remember { mutableStateOf(existing?.allergies?.joinToString(", ").orEmpty()) }
    var colorKey by remember { mutableStateOf(existing?.color ?: "blue") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(DawaJewelBrushes.accentForKey(colorKey)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (existing != null) DawaIcons.Edit else DawaIcons.UserPlus,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(21.dp),
                )
            }
            Column {
                Text(
                    text = if (existing != null) "Edit Profile" else "Add to Circle",
                    style = typo.headlineSmall.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    text = if (existing != null) "Updating details for ${existing.name}"
                    else "Create a distinct health profile for your family member or care client.",
                    style = typo.caption.copy(color = palette.mutedForeground),
                )
            }
        }

        // Compact Single-Row Signature Color Swatches
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val selectedColorLabel = PROFILE_COLOR_KEYS.firstOrNull { it.first == colorKey }?.second ?: colorKey
            Text(
                text = "PROFILE COLOR · ${selectedColorLabel.uppercase()}",
                style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PROFILE_COLOR_KEYS.forEach { (key, _) ->
                    val swatch = DawaJewelBrushes.accentForKey(key)
                    val sel = colorKey == key
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(swatch)
                            .border(
                                width = if (sel) 2.5.dp else 1.dp,
                                color = if (sel) palette.foreground else palette.border,
                                shape = CircleShape,
                            )
                            .clickable { colorKey = key },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (sel) {
                            Icon(
                                imageVector = DawaIcons.CheckPlain,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }
        }

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Full Name *") },
            placeholder = { Text("e.g. Sarah Namukasa") },
            singleLine = true,
            shape = DawaShapes.pill,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = relation,
                onValueChange = { relation = it },
                label = { Text("Relation") },
                placeholder = { Text("e.g. Mother, Son") },
                singleLine = true,
                shape = DawaShapes.pill,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = ageStr,
                onValueChange = { ageStr = it.filter { c -> c.isDigit() } },
                label = { Text("Age") },
                placeholder = { Text("Years") },
                singleLine = true,
                shape = DawaShapes.pill,
                modifier = Modifier.weight(0.65f),
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("GENDER", style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground))
            EditorialSegmentRail(
                options = listOf("male" to "Male", "female" to "Female"),
                selected = gender,
                onSelect = { gender = it },
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("PROFILE TYPE", style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground))
            EditorialSegmentRail(
                options = listOf("family" to "Family Circle", "client" to "Care Client"),
                selected = profileType,
                onSelect = { profileType = it },
            )
        }

        OutlinedTextField(
            value = conditionsStr,
            onValueChange = { conditionsStr = it },
            label = { Text("Chronic Conditions (comma-separated)") },
            placeholder = { Text("e.g. Hypertension, Asthma") },
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = allergiesStr,
            onValueChange = { allergiesStr = it },
            label = { Text("Known Drug/Food Allergies (comma-separated)") },
            placeholder = { Text("e.g. Penicillin, Peanuts") },
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        Button(
            onClick = {
                onSave(
                    Patient(
                        id = existing?.id.orEmpty(),
                        name = name.trim(),
                        age = ageStr.toIntOrNull(),
                        gender = gender,
                        relation = relation.trim().ifBlank { null },
                        type = profileType,
                        conditions = conditionsStr.split(",").map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { null },
                        allergies = allergiesStr.split(",").map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { null },
                        color = colorKey,
                        createdAt = existing?.createdAt.orEmpty(),
                    )
                )
            },
            enabled = name.isNotBlank(),
            shape = DawaShapes.pill,
            colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        ) {
            Text(
                text = if (existing != null) "Save Profile Changes" else "Create Profile",
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.height(20.dp))
    }
}
