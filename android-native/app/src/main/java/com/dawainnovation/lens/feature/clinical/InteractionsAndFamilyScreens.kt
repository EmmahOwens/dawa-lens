package com.dawainnovation.lens.feature.clinical

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.dawainnovation.lens.core.data.model.FuzzySearchHit
import com.dawainnovation.lens.core.data.model.ParsedInteraction
import com.dawainnovation.lens.core.data.model.Patient
import com.dawainnovation.lens.core.data.repository.DawaRepository
import com.dawainnovation.lens.core.search.NativeSearchEngine
import com.dawainnovation.lens.ui.components.EditorialCard
import com.dawainnovation.lens.ui.components.EditorialEyebrow
import com.dawainnovation.lens.ui.components.EditorialPillButton
import com.dawainnovation.lens.ui.components.EditorialSegmentRail
import com.dawainnovation.lens.ui.theme.DawaJewelBrushes
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

object FoodDrugCsvEngine {
    @Volatile private var cachedRules: List<UgandanFoodDrugRule>? = null

    suspend fun getRules(context: Context): List<UgandanFoodDrugRule> = withContext(Dispatchers.IO) {
        cachedRules?.let { return@withContext it }
        val rules = mutableListOf<UgandanFoodDrugRule>()
        runCatching {
            context.assets.open("data/localFoodDrugInteractions.csv").bufferedReader().useLines { seq ->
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
            val medMatches = lowerMeds.any { userMed -> drugTerms.any { term -> userMed.contains(term) || term.contains(userMed) } }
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

data class DuplicateTherapyAlert(
    val drug1: String,
    val drug2: String,
    val sharedClass: String,
    val sharedTask: String,
    val riskSummary: String,
)

data class ConditionContraindicationAlert(
    val condition: String,
    val drug: String,
    val severity: String,
    val warning: String,
    val source: String,
)

private object ClinicalSafetyGuard {
    private data class DrugClassBucket(
        val className: String,
        val task: String,
        val risk: String,
        val keywords: List<String>,
    )

    private val CLASS_BUCKETS = listOf(
        DrugClassBucket(
            className = "NSAID Analgesics",
            task = "Pain & inflammation relief",
            risk = "Ceiling effect with severe additive risk of gastric ulceration, GI bleeding, and acute kidney injury.",
            keywords = listOf("ibuprofen", "nurofen", "diclofenac", "naproxen", "meloxicam", "piroxicam", "celecoxib", "aspirin", "indomethacin"),
        ),
        DrugClassBucket(
            className = "Paracetamol / Acetaminophen",
            task = "Fever & pain relief",
            risk = "Exceeding 4,000mg/day across combined products causes acute toxic liver injury.",
            keywords = listOf("paracetamol", "acetaminophen", "panadol", "kamadol", "cetamol", "cold cap", "flu"),
        ),
        DrugClassBucket(
            className = "Artemisinin Antimalarials",
            task = "Uncomplicated malaria clearance",
            risk = "QT interval prolongation and cumulative cardiotoxicity/hepatotoxicity.",
            keywords = listOf("coartem", "artemether", "lumefantrine", "lonart", "duocotecxin", "artesunate", "dihydroartemisinin"),
        ),
        DrugClassBucket(
            className = "Sedating Antihistamines",
            task = "Allergy & rhinitis relief",
            risk = "Excessive CNS depression, drowsiness, anticholinergic toxicity, and fall risk.",
            keywords = listOf("chlorpheniramine", "piriton", "cetirizine", "loratadine", "promethazine", "diphenhydramine"),
        ),
    )

    private data class ConditionRule(
        val conditionKeywords: List<String>,
        val drugKeywords: List<String>,
        val labelCondition: String,
        val severity: String,
        val warning: String,
        val source: String,
    )

    private val CONDITION_RULES = listOf(
        ConditionRule(
            conditionKeywords = listOf("g6pd"),
            drugKeywords = listOf("primaquine", "dapsone", "nitrofurantoin", "ciprofloxacin"),
            labelCondition = "G6PD Deficiency",
            severity = "high",
            warning = "Risk of acute hemolytic anemia. Confirm G6PD status with clinician before use.",
            source = "WHO & NDA Uganda Malaria Guidelines",
        ),
        ConditionRule(
            conditionKeywords = listOf("pregnan"),
            drugKeywords = listOf("ciprofloxacin", "norfloxacin", "levofloxacin", "doxycycline", "tetracycline", "ibuprofen", "diclofenac", "warfarin", "misoprostol"),
            labelCondition = "Pregnancy",
            severity = "high",
            warning = "Contraindicated or restricted in pregnancy due to fetal cartilage, bone, or ductus arteriosus risk.",
            source = "NDA Uganda Clinical Guidelines",
        ),
        ConditionRule(
            conditionKeywords = listOf("kidney", "ckd", "renal"),
            drugKeywords = listOf("ibuprofen", "diclofenac", "naproxen", "meloxicam", "metformin", "gentamicin"),
            labelCondition = "Kidney Disease (CKD)",
            severity = "high",
            warning = "May precipitate acute renal decline or lactic acidosis. Consult clinician for renal-safe alternatives.",
            source = "NDA Uganda Essential Medicines",
        ),
        ConditionRule(
            conditionKeywords = listOf("sickle"),
            drugKeywords = listOf("pseudoephedrine", "phenylephrine", "decongestant"),
            labelCondition = "Sickle Cell Disease",
            severity = "moderate",
            warning = "Vasoconstrictive decongestants may trigger vaso-occlusive crisis. Prefer saline nasal care.",
            source = "Regional Hematology Protocols",
        ),
        ConditionRule(
            conditionKeywords = listOf("ulcer", "gastritis", "gerd"),
            drugKeywords = listOf("ibuprofen", "diclofenac", "aspirin", "naproxen", "prednisolone"),
            labelCondition = "Peptic Ulcer / Gastritis",
            severity = "high",
            warning = "Erodes protective gastric mucosa and increases GI bleeding risk.",
            source = "Uganda Clinical Guidelines (UCG)",
        ),
        ConditionRule(
            conditionKeywords = listOf("asthma"),
            drugKeywords = listOf("propranolol", "atenolol", "ibuprofen", "aspirin", "diclofenac"),
            labelCondition = "Asthma",
            severity = "moderate",
            warning = "Non-selective beta-blockers and NSAIDs can trigger bronchospasm in sensitive patients.",
            source = "Uganda Clinical Guidelines (UCG)",
        ),
    )

    fun detectDuplicates(drugNames: List<String>): List<DuplicateTherapyAlert> {
        if (drugNames.size < 2) return emptyList()
        val alerts = mutableListOf<DuplicateTherapyAlert>()
        for (bucket in CLASS_BUCKETS) {
            val matched = drugNames.filter { raw ->
                val lower = raw.lowercase()
                bucket.keywords.any { lower.contains(it) }
            }.distinct()
            if (matched.size >= 2) {
                alerts += DuplicateTherapyAlert(
                    drug1 = matched[0],
                    drug2 = matched[1],
                    sharedClass = bucket.className,
                    sharedTask = bucket.task,
                    riskSummary = bucket.risk,
                )
            }
        }
        return alerts
    }

    fun checkConditions(drugNames: List<String>, conditions: List<String>): List<ConditionContraindicationAlert> {
        if (drugNames.isEmpty() || conditions.isEmpty()) return emptyList()
        val lowerConds = conditions.map { it.lowercase() }
        val alerts = mutableListOf<ConditionContraindicationAlert>()
        for (rule in CONDITION_RULES) {
            if (lowerConds.any { c -> rule.conditionKeywords.any { c.contains(it) } }) {
                for (drug in drugNames) {
                    val dLower = drug.lowercase()
                    if (rule.drugKeywords.any { dLower.contains(it) }) {
                        alerts += ConditionContraindicationAlert(
                            condition = rule.labelCondition,
                            drug = drug,
                            severity = rule.severity,
                            warning = rule.warning,
                            source = rule.source,
                        )
                    }
                }
            }
        }
        return alerts
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InteractionsScreen(
    repository: DawaRepository,
    searchEngine: NativeSearchEngine,
    onConsultDawaGpt: (String) -> Unit,
) {
    val context = LocalContext.current
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography

    val medicines by repository.scopedMedicines.collectAsState()
    val patients by repository.patients.collectAsState()
    val prefs by repository.prefsFlow.collectAsState()
    val profile by repository.userProfile.collectAsState()
    var activeTab by remember { mutableStateOf(0) } // 0 = Cabinet, 1 = Sandbox

    val activeConditions = remember(prefs.selectedPatientId, patients, profile) {
        val pat = patients.find { it.id == prefs.selectedPatientId }
        pat?.conditions ?: profile?.conditions ?: emptyList()
    }

    // Cabinet state
    var cabinetInteractions by remember { mutableStateOf<List<ParsedInteraction>>(emptyList()) }
    var foodAlerts by remember { mutableStateOf<List<UgandanFoodDrugRule>>(emptyList()) }
    var selectedFoodFilter by remember { mutableStateOf("") }

    val duplicateAlerts = remember(medicines) {
        ClinicalSafetyGuard.detectDuplicates(medicines.map { "${it.name} ${it.genericName.orEmpty()}".trim() })
    }
    val conditionAlerts = remember(medicines, activeConditions) {
        ClinicalSafetyGuard.checkConditions(
            medicines.map { "${it.name} ${it.genericName.orEmpty()}".trim() },
            activeConditions,
        )
    }

    // Sandbox state
    var sandboxDrugs by remember { mutableStateOf(listOf("Warfarin", "Ibuprofen")) }
    var sandboxInput by remember { mutableStateOf("") }
    var sandboxSuggestions by remember { mutableStateOf<List<FuzzySearchHit>>(emptyList()) }
    var sandboxResults by remember { mutableStateOf<List<ParsedInteraction>>(emptyList()) }

    LaunchedEffect(medicines, selectedFoodFilter) {
        val medNames = medicines.map { it.name }
        cabinetInteractions = if (medNames.size >= 2) searchEngine.checkInteractions(medNames) else emptyList()
        foodAlerts = FoodDrugCsvEngine.matchForMedicines(context, medNames, selectedFoodFilter)
    }

    LaunchedEffect(sandboxDrugs) {
        sandboxResults = if (sandboxDrugs.size >= 2) searchEngine.checkInteractions(sandboxDrugs) else emptyList()
    }

    LaunchedEffect(sandboxInput) {
        sandboxSuggestions = if (sandboxInput.trim().length >= 2) {
            searchEngine.fuzzySearch(sandboxInput, limit = 5)
        } else emptyList()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Hero Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(168.dp)
                .clip(RoundedCornerShape(26.dp))
                .border(1.dp, palette.border, RoundedCornerShape(26.dp)),
        ) {
            AsyncImage(
                model = "file:///android_asset/images/screens/interactions-safety.webp",
                contentDescription = "Safety Guard",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.82f))))
            )
            Column(modifier = Modifier.align(Alignment.BottomStart).padding(20.dp)) {
                EditorialEyebrow(index = "05", label = "Clinical & Dietary Matrix", onDark = true)
                Text("Interactions & Safety Guard", style = typo.displayMedium.copy(color = Color.White))
            }
        }

        EditorialSegmentRail(
            options = listOf("My Cabinet (${medicines.size})", "Sandbox Checker"),
            selectedIndex = activeTab,
            onSelect = { activeTab = it },
        )

        if (activeTab == 0) {
            if (medicines.isEmpty()) {
                EditorialCard {
                    Text(
                        text = "Add medications to your Active Cabinet to automatically screen drug-drug conflicts and Ugandan food interactions.",
                        style = typo.body.copy(color = palette.mutedForeground),
                    )
                }
            } else {
                if (cabinetInteractions.isEmpty()) {
                    EditorialCard(borderColor = palette.success.copy(alpha = 0.35f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = palette.success, modifier = Modifier.size(24.dp))
                            Column {
                                Text("Zero Drug-Drug Conflicts", style = typo.body.copy(fontWeight = FontWeight.SemiBold))
                                Text("Screened ${medicines.size} active cabinet medicines via Rust Clinical Engine.", style = typo.caption.copy(color = palette.mutedForeground))
                            }
                        }
                    }
                } else {
                    cabinetInteractions.forEach { ix ->
                        InteractionAlertCard(
                            ix = ix,
                            onAskAi = {
                                onConsultDawaGpt(
                                    "Explain the interaction between ${ix.drug1} and ${ix.drug2} (${ix.severity}): ${ix.description}. Can I space them safely or should I consult my doctor?"
                                )
                            },
                        )
                    }
                }

                // Therapeutic Duplication Alerts (`therapeuticDuplicationService.ts` parity)
                duplicateAlerts.forEach { dup ->
                    EditorialCard(borderColor = palette.destructive.copy(alpha = 0.45f)) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "THERAPEUTIC DUPLICATION · ${dup.sharedClass.uppercase()}",
                                style = typo.monoEyebrow.copy(color = palette.destructive, fontSize = 10.sp),
                            )
                            Text(
                                text = "${dup.drug1} + ${dup.drug2} (${dup.sharedTask})",
                                style = typo.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp),
                            )
                            Text(
                                text = dup.riskSummary,
                                style = typo.caption.copy(color = palette.mutedForeground),
                            )
                        }
                    }
                }

                // Regional Condition-Drug Contraindications (`conditionInteractionService.ts` parity)
                conditionAlerts.forEach { cond ->
                    val cColor = if (cond.severity == "high") palette.destructive else palette.warning
                    EditorialCard(borderColor = cColor.copy(alpha = 0.45f)) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "CONDITION SAFETY · ${cond.condition.uppercase()}",
                                style = typo.monoEyebrow.copy(color = cColor, fontSize = 10.sp),
                            )
                            Text(
                                text = "${cond.drug} flagged for ${cond.condition}",
                                style = typo.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp),
                            )
                            Text(
                                text = cond.warning,
                                style = typo.caption.copy(color = palette.mutedForeground),
                            )
                            Text(
                                text = "Source: ${cond.source}",
                                style = typo.monoEyebrow.copy(color = palette.primary, fontSize = 9.5.sp),
                            )
                        }
                    }
                }

                // Ugandan Food & Lifestyle Guard
                EditorialEyebrow(label = "Ugandan Meal & Lifestyle Matrix", dotColor = Color(0xFFD97706))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("", "Matooke", "Waragi", "Mukene", "Sukuma Wiki", "Bushera", "G-Nut", "Milk", "Tea").forEach { chip ->
                        val label = chip.ifEmpty { "All Cabinet Foods" }
                        val sel = selectedFoodFilter == chip
                        Surface(
                            modifier = Modifier.clickable { selectedFoodFilter = chip },
                            shape = CircleShape,
                            color = if (sel) Color(0xFFD97706) else palette.secondary,
                        ) {
                            Text(label, color = if (sel) Color.White else palette.foreground, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                        }
                    }
                }

                if (foodAlerts.isEmpty()) {
                    EditorialCard {
                        Text(
                            text = "No known local Ugandan food-drug interactions flagged for the selected filter.",
                            style = typo.caption.copy(color = palette.mutedForeground),
                        )
                    }
                } else {
                    foodAlerts.forEach { rule ->
                        val sevColor = if (rule.severity in listOf("critical", "high")) palette.destructive else palette.warning
                        EditorialCard(borderColor = sevColor.copy(alpha = 0.35f)) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.Restaurant, contentDescription = null, tint = sevColor, modifier = Modifier.size(16.dp))
                                    Text("${rule.drugGeneric.uppercase()} × ${rule.localFood.uppercase()}", style = typo.monoEyebrow.copy(color = sevColor, fontSize = 10.sp))
                                }
                                Text(rule.risk, style = typo.body.copy(fontWeight = FontWeight.Medium, fontSize = 14.sp))
                                Text(rule.guidance, style = typo.caption.copy(color = palette.mutedForeground))
                                if (rule.spacingHours > 0) {
                                    Text("⏱ Recommended spacing: ${rule.spacingHours} hours", style = typo.monoEyebrow.copy(color = palette.primary, fontSize = 9.5.sp))
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Sandbox Tab
            EditorialCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("SANDBOX COMBINATION TESTER", style = typo.monoEyebrow.copy(color = palette.mutedForeground))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = sandboxInput,
                            onValueChange = { sandboxInput = it },
                            placeholder = { Text("Add medicine (e.g. Metronidazole, Aspirin)...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            singleLine = true,
                            shape = DawaShapes.pill,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                val clean = sandboxInput.trim()
                                if (clean.isNotEmpty() && sandboxDrugs.none { it.equals(clean, ignoreCase = true) }) {
                                    sandboxDrugs = sandboxDrugs + clean
                                    sandboxInput = ""
                                }
                            }
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Add", tint = palette.primary)
                        }
                    }

                    if (sandboxSuggestions.isNotEmpty()) {
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            sandboxSuggestions.forEach { hit ->
                                Surface(
                                    modifier = Modifier.clickable {
                                        if (sandboxDrugs.none { it.equals(hit.name, ignoreCase = true) }) {
                                            sandboxDrugs = sandboxDrugs + hit.name
                                        }
                                        sandboxInput = ""
                                    },
                                    shape = CircleShape,
                                    color = palette.primary.copy(alpha = 0.12f),
                                ) {
                                    Text("+ ${hit.name}", style = typo.caption.copy(color = palette.primary), modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                                }
                            }
                        }
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        sandboxDrugs.forEach { d ->
                            Surface(
                                shape = CircleShape,
                                color = palette.secondary,
                                border = BorderStroke(1.dp, palette.border),
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(d, style = typo.caption.copy(fontWeight = FontWeight.Medium))
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Remove",
                                        modifier = Modifier.size(14.dp).clickable { sandboxDrugs = sandboxDrugs - d },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (sandboxResults.isEmpty() && sandboxDrugs.size >= 2) {
                EditorialCard(borderColor = palette.success.copy(alpha = 0.35f)) {
                    Text("✅ No known interactions detected among ${sandboxDrugs.joinToString(", ")}.", style = typo.body)
                }
            } else {
                sandboxResults.forEach { ix ->
                    InteractionAlertCard(
                        ix = ix,
                        onAskAi = {
                            onConsultDawaGpt("Explain the clinical risk of combining ${ix.drug1} with ${ix.drug2}: ${ix.description}")
                        },
                    )
                }
            }
        }

        Spacer(Modifier.height(92.dp))
    }
}

@Composable
private fun InteractionAlertCard(
    ix: ParsedInteraction,
    onAskAi: () -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val tone = if (ix.severity in listOf("high", "critical")) palette.destructive else palette.warning

    EditorialCard(borderColor = tone.copy(alpha = 0.45f)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Shield, contentDescription = null, tint = tone, modifier = Modifier.size(17.dp))
                    Text("${ix.drug1} + ${ix.drug2}", style = typo.body.copy(fontWeight = FontWeight.SemiBold))
                }
                Surface(shape = CircleShape, color = tone.copy(alpha = 0.14f)) {
                    Text(ix.severity.uppercase(), style = typo.monoEyebrow.copy(color = tone, fontSize = 9.sp), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                }
            }
            if (ix.clinicalDetails.title.isNotBlank()) {
                Text(ix.clinicalDetails.title, style = typo.caption.copy(color = tone, fontWeight = FontWeight.SemiBold))
            }
            Text(ix.description, style = typo.body.copy(fontSize = 13.5.sp))
            if (ix.clinicalDetails.actionAdvice.isNotBlank()) {
                Text("Guidance: ${ix.clinicalDetails.actionAdvice}", style = typo.caption.copy(color = palette.mutedForeground))
            }
            Surface(
                modifier = Modifier.clickable(onClick = onAskAi),
                shape = CircleShape,
                color = palette.primary.copy(alpha = 0.10f),
            ) {
                Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = palette.primary, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Consult DawaGPT", style = typo.caption.copy(color = palette.primary, fontWeight = FontWeight.SemiBold))
                }
            }
        }
    }
}

// ─── Family Hub / CHW Client Hub Screen ──────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FamilyHubScreen(
    repository: DawaRepository,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val scope = rememberCoroutineScope()

    val patients by repository.patients.collectAsState()
    val allReminders by repository.reminders.collectAsState()
    val allLogs by repository.doseLogs.collectAsState()
    val prefs by repository.prefsFlow.collectAsState()

    var editingPatient by remember { mutableStateOf<Patient?>(null) }
    var showPatientSheet by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<Patient?>(null) }

    val isPro = prefs.isProfessionalMode

    if (deleteCandidate != null) {
        val target = deleteCandidate!!
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("Remove ${target.name}?") },
            text = { Text("Delete this profile from your ${if (isPro) "client directory" else "family circle"}?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch { repository.deletePatient(target.id) }
                        deleteCandidate = null
                    }
                ) { Text("Delete", color = palette.destructive) }
            },
            dismissButton = { TextButton(onClick = { deleteCandidate = null }) { Text("Cancel") } },
        )
    }

    if (showPatientSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPatientSheet = false },
            containerColor = palette.card,
        ) {
            PatientProfileFormSheet(
                existing = editingPatient,
                isProfessionalMode = isPro,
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
                .clip(RoundedCornerShape(26.dp))
                .border(1.dp, palette.border, RoundedCornerShape(26.dp)),
        ) {
            AsyncImage(
                model = "file:///android_asset/images/screens/family-hub.webp",
                contentDescription = "Family Hub",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.82f))))
            )
            Column(modifier = Modifier.align(Alignment.BottomStart).padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                EditorialEyebrow(index = "06", label = if (isPro) "CHW Care Directory" else "Shared Caregiver Circle", onDark = true)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(if (isPro) "Client Hub" else "Family Hub", style = typo.displayMedium.copy(color = Color.White))
                    Surface(
                        modifier = Modifier.clickable {
                            editingPatient = null
                            showPatientSheet = true
                        },
                        shape = CircleShape,
                        color = palette.primary,
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isPro) "Add Client" else "Add Member", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Host Card (You)
        EditorialCard(
            onClick = { scope.launch { repository.setSelectedPatient(null) } },
            borderColor = if (prefs.selectedPatientId == null) palette.primary else palette.border,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("You (Account Host)", style = typo.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp))
                    val hostRems = allReminders.count { it.patientId.isNullOrBlank() && it.enabled }
                    Text("$hostRems active schedules", style = typo.caption.copy(color = palette.mutedForeground))
                }
                if (prefs.selectedPatientId == null) {
                    Surface(shape = CircleShape, color = palette.primary.copy(alpha = 0.14f)) {
                        Text("ACTIVE", style = typo.monoEyebrow.copy(color = palette.primary, fontSize = 9.5.sp), modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                    }
                }
            }
        }

        if (patients.isEmpty()) {
            EditorialCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Default.Group, contentDescription = null, tint = palette.mutedForeground)
                    Text(
                        text = if (isPro) "Add community clients to track regimens, allergies, and clinical reports separately."
                        else "Add parents, children, or dependents to coordinate reminders and stock counts from one phone.",
                        style = typo.caption.copy(color = palette.mutedForeground),
                    )
                }
            }
        } else {
            patients.forEach { pat ->
                val accent = DawaJewelBrushes.accentForKey(pat.color)
                val active = prefs.selectedPatientId == pat.id
                val patRems = allReminders.count { it.patientId == pat.id && it.enabled }
                val patLogs = allLogs.filter { it.patientId == pat.id && it.action != "snoozed" }
                val patAdh = if (patLogs.isNotEmpty()) (patLogs.count { it.action == "taken" } * 100) / patLogs.size else 100

                EditorialCard(
                    onClick = { scope.launch { repository.setSelectedPatient(pat.id) } },
                    borderColor = if (active) accent else palette.border,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier.size(42.dp).clip(CircleShape).background(accent),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(pat.name.take(2).uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
                                }
                                Column {
                                    Text(pat.name, style = typo.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 16.sp))
                                    val meta = listOfNotNull(
                                        pat.relation,
                                        pat.age?.let { "$it yrs" },
                                        pat.bloodType,
                                        "$patRems schedules · $patAdh% adherence",
                                    ).joinToString(" · ")
                                    Text(meta, style = typo.caption.copy(color = palette.mutedForeground))
                                }
                            }
                            Row {
                                IconButton(
                                    onClick = {
                                        editingPatient = pat
                                        showPatientSheet = true
                                    }
                                ) { Icon(Icons.Default.Edit, contentDescription = "Edit", tint = palette.mutedForeground) }
                                IconButton(onClick = { deleteCandidate = pat }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = palette.destructive)
                                }
                            }
                        }

                        if (!pat.allergies.isNullOrEmpty() || !pat.conditions.isNullOrEmpty()) {
                            Text(
                                text = buildString {
                                    if (!pat.conditions.isNullOrEmpty()) append("Conditions: ${pat.conditions.joinToString(", ")}  ")
                                    if (!pat.allergies.isNullOrEmpty()) append("Allergies: ${pat.allergies.joinToString(", ")}")
                                },
                                style = typo.caption.copy(color = palette.warning),
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(92.dp))
    }
}

@Composable
private fun PatientProfileFormSheet(
    existing: Patient?,
    isProfessionalMode: Boolean,
    onSave: (Patient) -> Unit,
) {
    val typo = DawaTheme.typography
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var relation by remember { mutableStateOf(existing?.relation ?: if (isProfessionalMode) "Client" else "Mother") }
    var ageStr by remember { mutableStateOf(existing?.age?.toString().orEmpty()) }
    var weightStr by remember { mutableStateOf(existing?.weight?.toString().orEmpty()) }
    var gender by remember { mutableStateOf(existing?.gender ?: "female") }
    var bloodType by remember { mutableStateOf(existing?.bloodType.orEmpty()) }
    var conditionsStr by remember { mutableStateOf(existing?.conditions?.joinToString(", ").orEmpty()) }
    var allergiesStr by remember { mutableStateOf(existing?.allergies?.joinToString(", ").orEmpty()) }
    var colorKey by remember { mutableStateOf(existing?.color ?: "blue") }
    var notes by remember { mutableStateOf(existing?.notes.orEmpty()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(if (existing != null) "Edit Care Profile" else "New Care Profile", style = typo.displaySmall)
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name *") }, singleLine = true, shape = DawaShapes.inputField, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(value = relation, onValueChange = { relation = it }, label = { Text("Relation / Role") }, singleLine = true, shape = DawaShapes.inputField, modifier = Modifier.weight(1f))
            OutlinedTextField(value = ageStr, onValueChange = { ageStr = it.filter { c -> c.isDigit() } }, label = { Text("Age (yrs)") }, singleLine = true, shape = DawaShapes.inputField, modifier = Modifier.weight(0.6f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(value = weightStr, onValueChange = { weightStr = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Weight (kg)") }, singleLine = true, shape = DawaShapes.inputField, modifier = Modifier.weight(1f))
            OutlinedTextField(value = bloodType, onValueChange = { bloodType = it }, label = { Text("Blood Type") }, singleLine = true, shape = DawaShapes.inputField, modifier = Modifier.weight(1f))
        }
        EditorialSegmentRail(
            options = listOf("Female", "Male"),
            selectedIndex = if (gender == "male") 1 else 0,
            onSelect = { gender = if (it == 1) "male" else "female" },
        )
        OutlinedTextField(value = conditionsStr, onValueChange = { conditionsStr = it }, label = { Text("Conditions (comma-separated, e.g. Hypertension)") }, shape = DawaShapes.inputField, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = allergiesStr, onValueChange = { allergiesStr = it }, label = { Text("Allergies (comma-separated, e.g. Penicillin)") }, shape = DawaShapes.inputField, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Caregiver Notes") }, shape = DawaShapes.inputField, modifier = Modifier.fillMaxWidth())

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("blue", "rose", "amber", "emerald", "violet", "slate").forEach { sw ->
                val c = DawaJewelBrushes.accentForKey(sw)
                Box(
                    modifier = Modifier.size(28.dp).clip(CircleShape).background(c).clickable { colorKey = sw },
                    contentAlignment = Alignment.Center,
                ) {
                    if (colorKey == sw) Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                }
            }
        }

        EditorialPillButton(
            text = if (existing != null) "Update Profile" else "Add to Care Circle",
            enabled = name.isNotBlank(),
            onClick = {
                onSave(
                    Patient(
                        id = existing?.id.orEmpty(),
                        name = name.trim(),
                        age = ageStr.toIntOrNull(),
                        weight = weightStr.toDoubleOrNull(),
                        gender = gender,
                        relation = relation.trim().ifBlank { null },
                        type = if (isProfessionalMode) "client" else "family",
                        bloodType = bloodType.trim().ifBlank { null },
                        conditions = conditionsStr.split(",").map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { null },
                        allergies = allergiesStr.split(",").map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { null },
                        color = colorKey,
                        notes = notes.trim().ifBlank { null },
                        createdAt = existing?.createdAt.orEmpty(),
                    )
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(20.dp))
    }
}
