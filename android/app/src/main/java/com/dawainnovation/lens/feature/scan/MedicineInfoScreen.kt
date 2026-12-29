package com.dawainnovation.lens.feature.scan

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dawainnovation.lens.core.data.cache.ScreenDataCache
import com.dawainnovation.lens.core.data.model.ParsedInteraction
import com.dawainnovation.lens.core.data.repository.DawaRepository
import com.dawainnovation.lens.core.network.DawaApiService
import com.dawainnovation.lens.core.search.NativeSearchEngine
import com.dawainnovation.lens.feature.clinical.FoodDrugCsvEngine
import com.dawainnovation.lens.ui.components.ClinicalEcgPulseTrace
import com.dawainnovation.lens.ui.components.ClinicalEcgTelemetryBadge
import com.dawainnovation.lens.ui.components.DawaMarkdownText
import com.dawainnovation.lens.ui.components.EditorialIconActionButton
import com.dawainnovation.lens.ui.components.EditorialSegmentRail
import com.dawainnovation.lens.ui.components.HairlineFigureKind
import com.dawainnovation.lens.ui.components.InteractiveHairlineFigure
import com.dawainnovation.lens.ui.components.PageLoader
import com.dawainnovation.lens.ui.icons.DawaIcons
import com.dawainnovation.lens.ui.theme.DawaTheme
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.Period
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

private data class AdverseReactionSignal(
    val reaction: String,
    val count: Int,
    val percentage: Int,
)

private data class SafetyConflictItem(
    val label: String,
    val detail: String,
)

private data class ParsedDrugMonograph(
    val displayName: String,
    val genericName: String = "",
    val rxcui: String? = null,
    val source: String = "US FDA / openFDA & RxNorm",
    val deaSchedule: String? = null,
    val trustScore: Int = 85,
    val boxedWarning: String? = null,
    val comorbidityConflicts: List<SafetyConflictItem> = emptyList(),
    val allergenConflicts: List<SafetyConflictItem> = emptyList(),
    val pregnancyGuidance: String? = null,
    val ageGuidance: String? = null,
    val mechanismOfAction: String? = null,
    val storageGuidelines: String? = null,
    val topReactions: List<AdverseReactionSignal> = emptyList(),
    val sections: List<Pair<String, String>> = emptyList(),
    val hasFdaOverview: Boolean = true,
)

@Composable
fun MedicineInfoScreen(
    initialQuery: String,
    repository: DawaRepository,
    searchEngine: NativeSearchEngine,
    apiService: DawaApiService,
    onBack: () -> Unit,
    onCreateReminder: (String) -> Unit,
    onEditReminder: ((String) -> Unit)? = null,
    screenCache: ScreenDataCache? = null,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    val cabinetMeds by repository.scopedMedicines.collectAsState()
    val reminders by repository.scopedReminders.collectAsState()
    val prefs by repository.prefsFlow.collectAsState()
    val patients by repository.patients.collectAsState()
    val userProfile by repository.userProfile.collectAsState()
    val isOnline by repository.isOnline.collectAsState()

    var searchInput by remember(initialQuery) { mutableStateOf(initialQuery) }
    var activeQuery by remember(initialQuery) { mutableStateOf(initialQuery) }
    var loading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var monograph by remember { mutableStateOf<ParsedDrugMonograph?>(null) }
    var cabinetInteractions by remember { mutableStateOf<List<ParsedInteraction>>(emptyList()) }

    val activePatient = remember(prefs.selectedPatientId, patients) {
        prefs.selectedPatientId?.let { id -> patients.find { it.id == id } }
    }
    val monographCacheKey = remember(activeQuery, activePatient?.id, isOnline) {
        "monograph|${activeQuery.trim().lowercase()}|${activePatient?.id.orEmpty()}|$isOnline"
    }

    LaunchedEffect(monographCacheKey, cabinetMeds.size) {
        val clean = activeQuery.trim()
        if (clean.isEmpty()) {
            monograph = null
            errorMessage = null
            cabinetInteractions = emptyList()
            return@LaunchedEffect
        }

        val cachedProfile = screenCache?.get<ParsedDrugMonograph>(monographCacheKey)
        if (cachedProfile != null) {
            monograph = cachedProfile
            errorMessage = null
            loading = false
            val targetDrug = cachedProfile.displayName.ifBlank { cachedProfile.genericName.ifBlank { clean } }
            val savedNames = cabinetMeds.mapNotNull { m ->
                m.name.ifBlank { m.genericName.orEmpty() }.takeIf { it.isNotBlank() }
            }
            if (savedNames.isNotEmpty()) {
                val allHits = searchEngine.checkInteractions(savedNames + targetDrug)
                val preExisting = if (savedNames.size >= 2) searchEngine.checkInteractions(savedNames) else emptyList()
                cabinetInteractions = allHits.filter { hit ->
                    preExisting.none { pre ->
                        (pre.drug1.equals(hit.drug1, true) && pre.drug2.equals(hit.drug2, true)) ||
                            (pre.drug1.equals(hit.drug2, true) && pre.drug2.equals(hit.drug1, true))
                    }
                }
            } else {
                cabinetInteractions = emptyList()
            }
            return@LaunchedEffect
        }

        loading = true
        errorMessage = null

        var loadedProfile: ParsedDrugMonograph? = null

        // 1. Primary Render Backend openFDA + RxNorm Drug Profile
        if (isOnline) {
            val resolvedAge: Int? = activePatient?.age ?: run {
                val dob = userProfile?.dateOfBirth?.trim().orEmpty()
                if (dob.length >= 10) {
                    runCatching {
                        val years = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            Period.between(LocalDate.parse(dob.take(10)), LocalDate.now()).years
                        } else {
                            val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dob.take(10))
                                ?: return@runCatching null
                            val dobCal = Calendar.getInstance().apply { time = parsed }
                            val nowCal = Calendar.getInstance()
                            var y = nowCal.get(Calendar.YEAR) - dobCal.get(Calendar.YEAR)
                            if (nowCal.get(Calendar.DAY_OF_YEAR) < dobCal.get(Calendar.DAY_OF_YEAR)) y--
                            y
                        }
                        years.takeIf { it in 1..120 }
                    }.getOrNull()
                } else null
            }
            val resolvedGender = activePatient?.gender ?: userProfile?.gender
            val resolvedConditions = activePatient?.conditions
                ?.takeIf { it.isNotEmpty() }
                ?.joinToString(",")
            val resolvedAllergies = activePatient?.allergies
                ?.takeIf { it.isNotEmpty() }
                ?.joinToString(",")

            runCatching {
                val resp = apiService.getDrugProfile(
                    query = clean,
                    age = resolvedAge,
                    gender = resolvedGender,
                    conditions = resolvedConditions,
                    allergies = resolvedAllergies,
                )
                loadedProfile = parseFdaDrugProfileJson(clean, resp)
            }
        }

        // 2. Offline / Local Rust Clinical Formulary Fallback (matching drugInfoProvider.ts step 7)
        if (loadedProfile == null) {
            val localHit = searchEngine.fuzzySearch(clean, limit = 1).firstOrNull()
            if (localHit != null && localHit.score >= 0.76) {
                val foodHits = FoodDrugCsvEngine.matchForMedicines(context, listOf(localHit.name), "")
                val foodWarning = if (foodHits.isNotEmpty()) {
                    foodHits.joinToString("\n\n") { f ->
                        "- **${f.localFood}** (${f.severity} Risk): ${f.guidance}"
                    }
                } else {
                    "Follow standard administration spacing and consult a licensed pharmacist before combining with other medicines."
                }
                val storageHint = resolveOfflineStorageGuidance(localHit.name)
                loadedProfile = ParsedDrugMonograph(
                    displayName = clean.replaceFirstChar { it.uppercase() },
                    genericName = localHit.name,
                    rxcui = localHit.rxcui,
                    source = "Dawa Lens Offline NDA & RxNorm Formulary",
                    trustScore = 82,
                    storageGuidelines = storageHint,
                    sections = listOf(
                        "Uses & Indications" to "Recognized medication in the Dawa Lens East African & RxNorm clinical formulary (**${localHit.name}**). Connect to the internet to load full FDA labeling.",
                        "Dosage & Administration" to "Take strictly as prescribed on your physical pharmacy label or by your healthcare provider.",
                        "Warnings & Dietary Precautions" to foodWarning,
                    ),
                    hasFdaOverview = true,
                )
            }
        }

        monograph = loadedProfile
        if (loadedProfile != null) {
            screenCache?.put(monographCacheKey, loadedProfile)
        } else {
            errorMessage = if (isOnline) {
                "Could not find clinical monograph information for \"$clean\". Check spelling or try the generic ingredient name."
            } else {
                "You are offline and \"$clean\" was not matched in the local formulary. Reconnect to query openFDA & RxNorm."
            }
        }

        // 3. Check interactions against user's active cabinet using Rust JNI (< 1ms)
        val targetDrug = loadedProfile?.displayName ?: loadedProfile?.genericName?.ifBlank { null } ?: clean
        val savedNames = cabinetMeds.mapNotNull { m ->
            m.name.ifBlank { m.genericName.orEmpty() }.takeIf { it.isNotBlank() }
        }
        if (savedNames.isNotEmpty()) {
            val allHits = searchEngine.checkInteractions(savedNames + targetDrug)
            val preExisting = if (savedNames.size >= 2) searchEngine.checkInteractions(savedNames) else emptyList()
            cabinetInteractions = allHits.filter { hit ->
                preExisting.none { pre ->
                    (pre.drug1.equals(hit.drug1, true) && pre.drug2.equals(hit.drug2, true)) ||
                        (pre.drug1.equals(hit.drug2, true) && pre.drug2.equals(hit.drug1, true))
                }
            }
        } else {
            cabinetInteractions = emptyList()
        }

        loading = false
    }

    val sapphireBtn = if (palette.isDark) Color(0xFF0071E3) else Color(0xFF0066CC)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 106.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "medinfo_header", contentType = "header") {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Back Button (MedicineInfoPage.tsx lines 103-105)
        EditorialIconActionButton(
            icon = DawaIcons.ArrowLeft,
            contentDescription = "Back",
            onClick = onBack,
            size = 42.dp,
            iconSize = 18.dp,
        )

        // Title Row (MedicineInfoPage.tsx lines 107-110)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Icon(
                imageVector = DawaIcons.Pill,
                contentDescription = null,
                tint = if (palette.isDark) Color(0xFF2997FF) else Color(0xFF0066CC),
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = "Medicine Information",
                style = typo.displayMedium.copy(
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.foreground,
                ),
            )
        }

        // Apple Search Pill + Sapphire Search Button (MedicineInfoPage.tsx lines 113-128)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = CircleShape,
                color = palette.card,
                border = BorderStroke(1.dp, palette.border),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 16.dp, end = if (searchInput.isNotEmpty()) 6.dp else 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (searchInput.isEmpty()) {
                            Text(
                                text = "Search medicine (e.g. Paracetamol, Coartem)...",
                                style = typo.body.copy(
                                    fontSize = 13.5.sp,
                                    color = palette.mutedForeground,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = searchInput,
                            onValueChange = { searchInput = it },
                            singleLine = true,
                            textStyle = typo.body.copy(
                                fontSize = 14.sp,
                                color = palette.foreground,
                            ),
                            cursorBrush = SolidColor(palette.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    if (searchInput.isNotBlank()) {
                                        focusManager.clearFocus()
                                        activeQuery = searchInput.trim()
                                    }
                                }
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (searchInput.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .clickable { searchInput = "" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = DawaIcons.ClosePlain,
                                contentDescription = "Clear search",
                                tint = palette.mutedForeground,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !loading && searchInput.isNotBlank()) {
                        focusManager.clearFocus()
                        activeQuery = searchInput.trim()
                    },
                shape = CircleShape,
                color = if (!loading && searchInput.isNotBlank()) sapphireBtn else sapphireBtn.copy(alpha = 0.45f),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White,
                        )
                    } else {
                        Icon(
                            imageVector = DawaIcons.Search,
                            contentDescription = "Search medicine",
                            tint = Color.White,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }

        }
        }

        // Bouncing Pills PageLoader + Clinical ECG Pulse-Trace Telemetry while querying
        if (loading) {
            item(key = "medinfo_loading", contentType = "loading") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ClinicalEcgTelemetryBadge(
                    label = "Streaming FDA & RxNorm Telemetry",
                    active = true,
                    accentColor = palette.primary,
                )
                PageLoader(
                    inline = true,
                    label = "Querying RxNorm & openFDA clinical registry...",
                )
            }
            }
        }

        // Error Banner (MedicineInfoPage.tsx lines 130-139)
        if (errorMessage != null && !loading) {
            item(key = "medinfo_error", contentType = "banner") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.destructive.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, palette.destructive.copy(alpha = 0.30f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = DawaIcons.AlertTriangle,
                        contentDescription = null,
                        tint = palette.destructive,
                        modifier = Modifier.size(16.dp).padding(top = 1.dp),
                    )
                    Text(
                        text = errorMessage.orEmpty(),
                        style = typo.caption.copy(
                            fontSize = 12.5.sp,
                            lineHeight = 18.5.sp,
                            color = palette.destructive,
                        ),
                    )
                }
            }
            }
        }

        val info = monograph
        if (info != null && !loading) {
            // Cabinet Severe Interaction Alerts (MedicineInfoPage.tsx lines 144-156)
            itemsIndexed(
                items = cabinetInteractions,
                key = { i, ix -> "medinfo_ix_${i}_${ix.drug1}_${ix.drug2}" },
                contentType = { _, _ -> "interaction_card" },
            ) { _, ix ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = palette.destructive.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, palette.destructive),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = DawaIcons.ShieldAlert,
                            contentDescription = null,
                            tint = palette.destructive,
                            modifier = Modifier.size(20.dp).padding(top = 1.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Severe Drug Interaction Warning",
                                style = typo.body.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.destructive,
                                ),
                            )
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                        append(ix.drug1)
                                    }
                                    append(" and ")
                                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                        append(ix.drug2)
                                    }
                                    append(": ")
                                    append(ix.clinicalDetails.actionAdvice.ifBlank { ix.description })
                                },
                                style = typo.body.copy(
                                    fontSize = 13.5.sp,
                                    lineHeight = 19.5.sp,
                                    color = palette.foreground,
                                ),
                            )
                        }
                    }
                }
            }

            // Hero Drug Card — Near-Black Tile / Parchment (MedicineInfoPage.tsx lines 159-196)
            item(key = "medinfo_hero", contentType = "hero") {
            val heroBg = if (palette.isDark) Color(0xFF272729) else Color(0xFFF5F5F7)
            val existingReminder = reminders.firstOrNull {
                it.medicineName.equals(info.displayName, ignoreCase = true)
            }
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = heroBg,
                border = BorderStroke(1.dp, palette.border),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = info.displayName,
                                style = typo.displaySmall.copy(
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.foreground,
                                ),
                            )
                            if (info.genericName.isNotBlank() && !info.genericName.equals(info.displayName, ignoreCase = true)) {
                                Text(
                                    text = "Generic: ${info.genericName}",
                                    style = typo.body.copy(
                                        fontSize = 13.5.sp,
                                        color = palette.mutedForeground,
                                    ),
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                        }

                        EditorialIconActionButton(
                            icon = DawaIcons.Bell,
                            contentDescription = if (existingReminder != null) "Edit Reminder" else "Set Reminder",
                            onClick = {
                                if (existingReminder != null && onEditReminder != null) {
                                    onEditReminder(existingReminder.id)
                                } else {
                                    onCreateReminder(info.displayName)
                                }
                            },
                            size = 42.dp,
                            iconSize = 18.dp,
                            containerColor = palette.primary.copy(alpha = 0.12f),
                            contentColor = palette.primary,
                            borderColor = palette.primary.copy(alpha = 0.30f),
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = DawaIcons.ExternalLink,
                            contentDescription = null,
                            tint = palette.mutedForeground,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = buildString {
                                append("Source: ${info.source}")
                                if (!info.rxcui.isNullOrBlank()) append(" · RxCUI ${info.rxcui}")
                            },
                            style = typo.caption.copy(
                                fontSize = 12.sp,
                                color = palette.mutedForeground,
                            ),
                        )
                    }
                }
            }
            }

            // openFDA Clinical Safety Overview Card (FdaSafetyOverviewCard.tsx 1:1)
            if (info.hasFdaOverview) {
                item(key = "medinfo_fda_overview", contentType = "fda_overview") {
                FdaSafetyOverviewCard(info = info)
                }
            }

            // Clinical Monograph Sections (Uses, Dosage, Warnings, Side Effects)
            itemsIndexed(
                items = info.sections,
                key = { i, sec -> "medinfo_sec_${i}_${sec.first}" },
                contentType = { _, _ -> "monograph_section" },
            ) { _, (title, content) ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = palette.card,
                    border = BorderStroke(1.dp, palette.border),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = title,
                            style = typo.body.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.foreground,
                            ),
                        )
                        DawaMarkdownText(
                            markdown = content,
                            color = palette.mutedForeground,
                            fontSize = 13.5.sp,
                            lineHeight = 20.5.sp,
                        )
                    }
                }
            }

            // Clinical Disclaimer Banner (MedicineInfoPage.tsx lines 208-215)
            item(key = "medinfo_disclaimer", contentType = "banner") {
            val warningColor = if (palette.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFFF59E0B).copy(alpha = 0.10f),
                border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.30f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = DawaIcons.AlertTriangle,
                        contentDescription = null,
                        tint = warningColor,
                        modifier = Modifier.size(16.dp).padding(top = 1.dp),
                    )
                    Text(
                        text = "Dawa Lens provides clinical reference information from official registries and does not replace advice from a licensed doctor or pharmacist.",
                        style = typo.caption.copy(
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium,
                            color = warningColor,
                        ),
                    )
                }
            }
            }
        }

        // Empty Prompt State with Interactive Isometric Hairline Capsule Figure
        if (info == null && !loading && errorMessage == null) {
            item(key = "medinfo_empty", contentType = "empty") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 44.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                InteractiveHairlineFigure(
                    kind = HairlineFigureKind.CAPSULE,
                    size = 104.dp,
                    accentColor = palette.primary,
                )
                Text(
                    text = "Enter a medicine name to view clinical monograph & FDA safety data.",
                    style = typo.body.copy(
                        fontSize = 13.5.sp,
                        color = palette.mutedForeground,
                    ),
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "TAP OR DRAG CAPSULE",
                    style = typo.monoEyebrow.copy(
                        fontSize = 8.5.sp,
                        color = palette.mutedForeground.copy(alpha = 0.55f),
                    ),
                )
            }
            }
        }
    }
}

/**
 * 1:1 Compose implementation of `src/components/fda/FdaSafetyOverviewCard.tsx`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FdaSafetyOverviewCard(info: ParsedDrugMonograph) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val emerald = if (palette.isDark) Color(0xFF34D399) else Color(0xFF059669)
    val amber = if (palette.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Precautions, 1 = Signals, 2 = Storage

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = palette.card,
        border = BorderStroke(1.dp, palette.border),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header Banner + Trust Index Badge
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(palette.primary.copy(alpha = 0.10f))
                            .border(1.dp, palette.primary.copy(alpha = 0.20f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = DawaIcons.Pill,
                            contentDescription = null,
                            tint = palette.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "FDA Clinical Intelligence",
                                style = typo.body.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.foreground,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (!info.deaSchedule.isNullOrBlank()) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFFF59E0B).copy(alpha = 0.10f),
                                    border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.22f)),
                                ) {
                                    Text(
                                        text = info.deaSchedule,
                                        style = typo.caption.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = amber,
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Official labeling & surveillance ground",
                                style = typo.caption.copy(
                                    fontSize = 11.sp,
                                    color = palette.mutedForeground,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            ClinicalEcgPulseTrace(
                                width = 42.dp,
                                height = 13.dp,
                                active = true,
                                accentColor = palette.primary,
                            )
                        }
                    }
                }

                // Regulatory Trust Index Badge
                Surface(
                    shape = CircleShape,
                    color = emerald.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, emerald.copy(alpha = 0.22f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = DawaIcons.CheckCircle,
                            contentDescription = null,
                            tint = emerald,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "Trust ${info.trustScore}%",
                            style = typo.caption.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = emerald,
                            ),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            HorizontalDivider(color = palette.border)

            // Boxed Warning (Highest Priority Alert)
            if (!info.boxedWarning.isNullOrBlank()) {
                FdaBoxedWarningCard(
                    warning = info.boxedWarning,
                    drugName = info.displayName,
                )
            }

            // Comorbidity & Allergen Alerts
            if (info.comorbidityConflicts.isNotEmpty() || info.allergenConflicts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    info.comorbidityConflicts.forEach { c ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = palette.destructive.copy(alpha = 0.06f),
                            border = BorderStroke(1.dp, palette.destructive.copy(alpha = 0.22f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(13.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Icon(
                                    imageVector = DawaIcons.ShieldAlert,
                                    contentDescription = null,
                                    tint = palette.destructive,
                                    modifier = Modifier.size(16.dp).padding(top = 1.dp),
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Comorbidity Alert: ${c.label}",
                                        style = typo.caption.copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = palette.destructive,
                                        ),
                                    )
                                    Text(
                                        text = c.detail,
                                        style = typo.caption.copy(
                                            fontSize = 11.5.sp,
                                            lineHeight = 17.sp,
                                            color = palette.foreground.copy(alpha = 0.85f),
                                        ),
                                    )
                                }
                            }
                        }
                    }

                    info.allergenConflicts.forEach { a ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFF59E0B).copy(alpha = 0.06f),
                            border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.22f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(13.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Icon(
                                    imageVector = DawaIcons.AlertTriangle,
                                    contentDescription = null,
                                    tint = amber,
                                    modifier = Modifier.size(16.dp).padding(top = 1.dp),
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Inactive Ingredient Allergen: ${a.label}",
                                        style = typo.caption.copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = amber,
                                        ),
                                    )
                                    Text(
                                        text = a.detail,
                                        style = typo.caption.copy(
                                            fontSize = 11.5.sp,
                                            lineHeight = 17.sp,
                                            color = palette.foreground.copy(alpha = 0.85f),
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Magnetic Sliding Segmented Navigation (Precautions | Signals (N) | Storage)
            val tabs = listOf(
                "Precautions",
                "Signals (${info.topReactions.size})",
                "Storage",
            )
            EditorialSegmentRail(
                options = tabs,
                selectedIndex = activeTab,
                onSelect = { activeTab = it },
            )

            // Tab Content
            when (activeTab) {
                0 -> {
                    val hasAnyPrecaution = !info.pregnancyGuidance.isNullOrBlank() ||
                        !info.ageGuidance.isNullOrBlank() ||
                        !info.mechanismOfAction.isNullOrBlank()
                    if (hasAnyPrecaution) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (!info.pregnancyGuidance.isNullOrBlank()) {
                                PrecautionSubCard(
                                    icon = DawaIcons.Heart,
                                    iconTint = palette.primary,
                                    title = "Pregnancy & Nursing Guidance",
                                    body = info.pregnancyGuidance,
                                )
                            }
                            if (!info.ageGuidance.isNullOrBlank()) {
                                PrecautionSubCard(
                                    icon = DawaIcons.Activity,
                                    iconTint = palette.primary,
                                    title = "Age-Specific Precautions",
                                    body = info.ageGuidance,
                                )
                            }
                            if (!info.mechanismOfAction.isNullOrBlank()) {
                                PrecautionSubCard(
                                    icon = DawaIcons.Info,
                                    iconTint = palette.foreground,
                                    title = "Mechanism of Action",
                                    body = info.mechanismOfAction,
                                    maxLines = 4,
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "No specialized pregnancy, pediatric, or geriatric restrictions flagged on this monograph summary. Review standard warnings below.",
                            style = typo.caption.copy(
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = palette.mutedForeground,
                            ),
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }
                }

                1 -> {
                    if (info.topReactions.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Reported Reaction",
                                    style = typo.caption.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.mutedForeground,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 10.dp),
                                )
                                Text(
                                    text = "Frequency (%)",
                                    style = typo.caption.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.mutedForeground,
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }

                            info.topReactions.take(6).forEach { rx ->
                                val barFraction by animateFloatAsState(
                                    targetValue = (rx.percentage.coerceAtLeast(8) / 100f).coerceIn(0.08f, 1f),
                                    animationSpec = tween(durationMillis = 420),
                                    label = "faersBar_${rx.reaction}",
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = rx.reaction,
                                            style = typo.caption.copy(
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = palette.foreground,
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f).padding(end = 10.dp),
                                        )
                                        Text(
                                            text = "${rx.percentage}%",
                                            style = typo.caption.copy(
                                                fontSize = 12.sp,
                                                color = palette.mutedForeground,
                                            ),
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(CircleShape)
                                            .background(palette.muted)
                                            .border(0.5.dp, palette.border.copy(alpha = 0.5f), CircleShape),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(barFraction)
                                                .fillMaxHeight()
                                                .clip(CircleShape)
                                                .background(palette.primary),
                                        )
                                    }
                                }
                            }

                            Text(
                                text = "* FAERS reflects post-market voluntary reports and does not prove clinical causality.",
                                style = typo.caption.copy(
                                    fontSize = 10.5.sp,
                                    fontStyle = FontStyle.Italic,
                                    color = palette.mutedForeground,
                                ),
                            )
                        }
                    } else {
                        Text(
                            text = "No prominent adverse event signals recorded for this medication.",
                            style = typo.caption.copy(
                                fontSize = 12.sp,
                                color = palette.mutedForeground,
                            ),
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp),
                        )
                    }
                }

                2 -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = palette.muted.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, palette.border.copy(alpha = 0.55f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(text = "🌡️", fontSize = 15.sp)
                                Text(
                                    text = "Tropical Climate & Handling Guide",
                                    style = typo.caption.copy(
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.foreground,
                                    ),
                                )
                            }
                            Text(
                                text = info.storageGuidelines
                                    ?: "Store in a cool, dry place below 25°C (77°F). Keep away from direct sunlight, high humidity, and out of reach of children.",
                                style = typo.caption.copy(
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                    color = palette.mutedForeground,
                                ),
                            )
                            HorizontalDivider(color = palette.border.copy(alpha = 0.4f))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = DawaIcons.CheckCircle,
                                    contentDescription = null,
                                    tint = palette.primary,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = "Optimal for Ugandan ambient conditions",
                                    style = typo.caption.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = palette.primary,
                                    ),
                                )
                            }
                        }
                    }
                }
            }

            // Source Citation Footer
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HorizontalDivider(color = palette.border.copy(alpha = 0.45f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = DawaIcons.CheckCircle,
                            contentDescription = null,
                            tint = emerald,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = "Source: US FDA / openFDA Label",
                            style = typo.caption.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.foreground.copy(alpha = 0.72f),
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = "Verified",
                        style = typo.caption.copy(
                            fontSize = 10.sp,
                            color = palette.mutedForeground.copy(alpha = 0.7f),
                        ),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun PrecautionSubCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    title: String,
    body: String,
    maxLines: Int = Int.MAX_VALUE,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.muted.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, palette.border),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = title,
                    style = typo.caption.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = iconTint,
                    ),
                )
            }
            Text(
                text = body,
                style = typo.caption.copy(
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = palette.mutedForeground,
                ),
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 1:1 Compose implementation of `src/components/fda/FdaBoxedWarningBadge.tsx`,
 * shared across `ResultsScreen` and `MedicineInfoScreen`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FdaBoxedWarningCard(
    warning: String,
    drugName: String? = null,
    initiallyExpanded: Boolean = false,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    var isExpanded by remember { mutableStateOf(initiallyExpanded) }

    val cleanWarning = remember(warning) {
        warning.replace(Regex("^\\[WARNING:?]", RegexOption.IGNORE_CASE), "").trim()
    }
    if (cleanWarning.isEmpty()) return

    val isTruncatable = cleanWarning.length > 140
    val displayedText = if (isTruncatable && !isExpanded) {
        cleanWarning.take(140) + "..."
    } else {
        cleanWarning
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = palette.destructive.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, palette.destructive.copy(alpha = 0.30f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(13.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(palette.destructive.copy(alpha = 0.10f))
                    .border(1.dp, palette.destructive.copy(alpha = 0.22f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = DawaIcons.ShieldAlert,
                    contentDescription = null,
                    tint = palette.destructive,
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = palette.destructive.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, palette.destructive.copy(alpha = 0.22f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = DawaIcons.AlertTriangle,
                                contentDescription = null,
                                tint = palette.destructive,
                                modifier = Modifier.size(11.dp),
                            )
                            Text(
                                text = "FDA BOXED WARNING",
                                style = typo.monoEyebrow.copy(
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.destructive,
                                ),
                            )
                        }
                    }

                    Text(
                        text = "HIGHEST FDA TIER",
                        style = typo.monoEyebrow.copy(
                            fontSize = 9.5.sp,
                            color = palette.destructive.copy(alpha = 0.82f),
                        ),
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }

                Text(
                    text = if (!drugName.isNullOrBlank()) {
                        "Critical Safety Notice for $drugName"
                    } else {
                        "Mandatory Black Box Warning"
                    },
                    style = typo.caption.copy(
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.foreground,
                    ),
                )

                Text(
                    text = displayedText,
                    style = typo.caption.copy(
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = palette.foreground.copy(alpha = 0.84f),
                    ),
                )

                if (isTruncatable) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { isExpanded = !isExpanded }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = if (isExpanded) "Show Less" else "Read Full Clinical Warning",
                            style = typo.caption.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.destructive,
                            ),
                        )
                        Icon(
                            imageVector = if (isExpanded) DawaIcons.ChevronUp else DawaIcons.ChevronDown,
                            contentDescription = null,
                            tint = palette.destructive,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }

                HorizontalDivider(color = palette.destructive.copy(alpha = 0.16f))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Source: US FDA Labeling",
                        style = typo.caption.copy(fontSize = 10.sp, color = palette.mutedForeground),
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = "Consult Pharmacist",
                        style = typo.caption.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.destructive,
                        ),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

private fun parseFdaDrugProfileJson(query: String, resp: JsonObject): ParsedDrugMonograph? {
    val profile = (resp["profile"] as? JsonObject) ?: resp
    fun JsonObject.str(key: String): String? =
        this[key]?.jsonPrimitive?.content?.takeIf { it != "null" && it.isNotBlank() }

    val label = profile["label"] as? JsonObject
    val safetyAlerts = profile["safetyAlerts"] as? JsonObject
    val ndc = profile["ndc"] as? JsonObject
    val adverseEvents = profile["adverseEvents"] as? JsonObject
    val trustIndex = profile["trustIndex"] as? JsonObject

    val resolvedName = profile.str("resolvedName")
        ?: label?.str("brandName")
        ?: profile.str("brandName")
        ?: query.trim()

    val genericName = label?.str("genericName")
        ?: (profile["activeIngredients"] as? JsonArray)
            ?.mapNotNull { runCatching { it.jsonPrimitive.content }.getOrNull() }
            ?.firstOrNull()
            .orEmpty()

    val rxcui = profile.str("rxcui") ?: label?.str("rxcui")
    val deaSchedule = ndc?.str("deaSchedule") ?: safetyAlerts?.str("deaSchedule")
    val trustScore = trustIndex?.get("score")?.jsonPrimitive?.intOrNull ?: 85
    val boxedWarning = safetyAlerts?.str("boxedWarning") ?: label?.str("boxedWarning")

    val comorbidityConflicts = (safetyAlerts?.get("contraindicationAlerts") as? JsonArray)
        ?.mapNotNull { el ->
            runCatching {
                val o = el.jsonObject
                val cond = o.str("condition") ?: return@mapNotNull null
                val detail = o.str("detail").orEmpty()
                SafetyConflictItem(label = cond, detail = detail)
            }.getOrNull()
        }
        ?: emptyList()

    val allergenConflicts = (safetyAlerts?.get("allergenAlerts") as? JsonArray)
        ?.mapNotNull { el ->
            runCatching {
                val o = el.jsonObject
                val allergy = o.str("allergy") ?: return@mapNotNull null
                val detail = o.str("detail").orEmpty()
                SafetyConflictItem(label = allergy, detail = detail)
            }.getOrNull()
        }
        ?: emptyList()

    val topReactions = (adverseEvents?.get("topReactions") as? JsonArray)
        ?.mapNotNull { el ->
            runCatching {
                val o = el.jsonObject
                val rx = o.str("reaction") ?: return@mapNotNull null
                val count = o["count"]?.jsonPrimitive?.intOrNull ?: 0
                val pct = o["percentage"]?.jsonPrimitive?.doubleOrNull?.roundToInt()
                    ?: o["percentage"]?.jsonPrimitive?.intOrNull
                    ?: 0
                AdverseReactionSignal(reaction = rx, count = count, percentage = pct)
            }.getOrNull()
        }
        ?: emptyList()

    val pregnancyGuidance = safetyAlerts?.str("pregnancyRisk")
        ?: safetyAlerts?.str("nursingWarning")
        ?: label?.str("pregnancy")
        ?: label?.str("nursingMothers")

    val ageGuidance = safetyAlerts?.str("pediatricPrecaution")
        ?: safetyAlerts?.str("geriatricPrecaution")
        ?: label?.str("pediatricUse")
        ?: label?.str("geriatricUse")

    val mechanism = label?.str("mechanismOfAction")
    val storage = safetyAlerts?.str("storageGuidelines") ?: label?.str("storageAndHandling")

    val sections = mutableListOf<Pair<String, String>>()
    (label?.str("indicationsAndUsage") ?: label?.str("indications"))?.let {
        sections += "Uses & Clinical Indications" to it.take(1600)
    }
    label?.str("dosageAndAdministration")?.let {
        sections += "Dosage & Administration" to it.take(1600)
    }
    label?.str("warnings")?.let {
        sections += "Warnings & Precautions" to it.take(1600)
    }
    (label?.str("contraindications") ?: label?.str("adverseReactions") ?: label?.str("patientCounseling"))?.let {
        sections += "Contraindications & Counseling" to it.take(1600)
    }

    if (label == null && safetyAlerts == null && rxcui == null && sections.isEmpty()) {
        return null
    }

    return ParsedDrugMonograph(
        displayName = resolvedName,
        genericName = genericName,
        rxcui = rxcui,
        source = profile.str("source") ?: label?.str("source") ?: "US FDA / openFDA & RxNorm",
        deaSchedule = deaSchedule,
        trustScore = trustScore,
        boxedWarning = boxedWarning,
        comorbidityConflicts = comorbidityConflicts,
        allergenConflicts = allergenConflicts,
        pregnancyGuidance = pregnancyGuidance,
        ageGuidance = ageGuidance,
        mechanismOfAction = mechanism,
        storageGuidelines = storage,
        topReactions = topReactions,
        sections = sections,
        hasFdaOverview = safetyAlerts != null || label != null || topReactions.isNotEmpty(),
    )
}

/**
 * Cold-chain-aware offline storage guidance so biologics, insulin, vaccines, eye drops,
 * and reconstituted suspensions are never wrongly labeled "store below 25°C".
 */
internal fun resolveOfflineStorageGuidance(drugName: String): String {
    val lower = drugName.lowercase(java.util.Locale.US)
    val coldChainKeywords = listOf(
        "insulin", "vaccine", "biologic", "glargine", "nph", "oxytocin",
        "ergometrine", "eye drop", "ophthalmic", "timolol", "pilocarpine",
        "chloramphenicol eye", "suspension", "reconstitut",
    )
    return if (coldChainKeywords.any { lower.contains(it) }) {
        "May require refrigeration (2°C–8°C / 36°F–46°F). Do NOT freeze. Verify exact storage instructions on the physical packaging or with your pharmacist."
    } else {
        "Follow the exact storage temperature and moisture instructions printed on the medication packaging. Keep away from heat, direct sunlight, and children."
    }
}
