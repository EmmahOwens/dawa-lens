package com.dawainnovation.lens.feature.scan

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dawainnovation.lens.core.data.model.ParsedInteraction
import com.dawainnovation.lens.core.data.repository.DawaRepository
import com.dawainnovation.lens.core.network.DawaApiService
import com.dawainnovation.lens.core.search.NativeSearchEngine
import com.dawainnovation.lens.ui.components.EditorialCard
import com.dawainnovation.lens.ui.components.EditorialEyebrow
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Composable
fun MedicineInfoScreen(
    initialQuery: String,
    repository: DawaRepository,
    searchEngine: NativeSearchEngine,
    apiService: DawaApiService,
    onBack: () -> Unit,
    onCreateReminder: (String) -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val scope = rememberCoroutineScope()

    val cabinetMeds by repository.scopedMedicines.collectAsState()
    var queryInput by remember(initialQuery) { mutableStateOf(initialQuery) }
    var activeQuery by remember(initialQuery) { mutableStateOf(initialQuery) }
    var loading by remember { mutableStateOf(false) }
    var fdaSections by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var boxedWarning by remember { mutableStateOf<String?>(null) }
    var rxcui by remember { mutableStateOf<String?>(null) }
    var cabinetInteractions by remember { mutableStateOf<List<ParsedInteraction>>(emptyList()) }

    suspend fun loadMonograph(q: String) {
        val clean = q.trim()
        if (clean.isEmpty()) return
        loading = true
        boxedWarning = null
        fdaSections = emptyList()

        // 1. Check interactions against user's active cabinet using Rust JNI (< 1ms)
        val cabinetNames = cabinetMeds.map { it.name }
        if (cabinetNames.isNotEmpty()) {
            val allHits = searchEngine.checkInteractions(cabinetNames + clean)
            val preExisting = if (cabinetNames.size >= 2) searchEngine.checkInteractions(cabinetNames) else emptyList()
            cabinetInteractions = allHits.filter { hit ->
                preExisting.none { pre ->
                    (pre.drug1 == hit.drug1 && pre.drug2 == hit.drug2) ||
                        (pre.drug1 == hit.drug2 && pre.drug2 == hit.drug1)
                }
            }
        } else {
            cabinetInteractions = emptyList()
        }

        // 2. Fetch openFDA / RxNorm monograph when online
        if (repository.isOnline.value) {
            runCatching {
                val resp: JsonObject = apiService.getDrugProfile(clean)
                val profile = (resp["profile"] as? JsonObject) ?: resp
                rxcui = profile["rxcui"]?.jsonPrimitive?.content
                val label = profile["label"]?.jsonObject
                boxedWarning = label?.get("boxedWarning")?.jsonPrimitive?.content
                val sections = mutableListOf<Pair<String, String>>()
                label?.get("indications")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let {
                    sections += "Clinical Indications & Uses" to it
                }
                label?.get("dosageAndAdministration")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let {
                    sections += "Dosage & Administration" to it
                }
                label?.get("warnings")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let {
                    sections += "Warnings & Precautions" to it
                }
                label?.get("adverseReactions")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let {
                    sections += "Side Effects & Adverse Reactions" to it
                }
                fdaSections = sections
            }
        }
        loading = false
    }

    LaunchedEffect(activeQuery) {
        if (activeQuery.isNotBlank()) loadMonograph(activeQuery)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable(onClick = onBack)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = palette.mutedForeground, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("BACK", style = typo.monoEyebrow.copy(color = palette.mutedForeground))
        }

        EditorialEyebrow(label = "NIH RxNorm · OpenFDA Monograph", dotColor = palette.primary)
        Text("Medicine Safety Reference", style = typo.displayMedium.copy(color = palette.foreground))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = queryInput,
                onValueChange = { queryInput = it },
                placeholder = { Text("Enter medicine (e.g. Amoxicillin, Warfarin)...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = DawaShapes.pill,
                modifier = Modifier.weight(1f),
            )
            Surface(
                modifier = Modifier.clickable {
                    activeQuery = queryInput
                    scope.launch { loadMonograph(queryInput) }
                },
                shape = CircleShape,
                color = palette.primary,
            ) {
                Text("Search", color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 13.dp))
            }
        }

        if (loading) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Text("Querying RxNorm & OpenFDA clinical registry...", style = typo.caption.copy(color = palette.mutedForeground))
            }
        }

        // Cabinet Interaction Alerts
        cabinetInteractions.forEach { ix ->
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.destructive.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, palette.destructive.copy(alpha = 0.4f)),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = palette.destructive, modifier = Modifier.size(18.dp))
                        Text("CABINET INTERACTION ALERT (${ix.severity.uppercase()})", style = typo.monoEyebrow.copy(color = palette.destructive))
                    }
                    Text("${ix.drug1} + ${ix.drug2}: ${ix.clinicalDetails.title.ifBlank { ix.description }}", style = typo.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp))
                    Text(ix.clinicalDetails.actionAdvice.ifBlank { ix.description }, style = typo.caption.copy(color = palette.foreground))
                }
            }
        }

        if (activeQuery.isNotBlank()) {
            EditorialCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(activeQuery, style = typo.displaySmall)
                        if (!rxcui.isNullOrBlank()) {
                            Text("RxCUI: $rxcui", style = typo.monoEyebrow.copy(color = palette.primary))
                        }
                    }
                    Surface(
                        modifier = Modifier.clickable { onCreateReminder(activeQuery) },
                        shape = CircleShape,
                        color = palette.primary.copy(alpha = 0.12f),
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Notifications, contentDescription = null, tint = palette.primary, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Schedule", style = typo.caption.copy(color = palette.primary, fontWeight = FontWeight.SemiBold))
                        }
                    }
                }
            }
        }

        if (!boxedWarning.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.destructive.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, palette.destructive),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("⚠️ FDA BOXED WARNING", style = typo.monoEyebrow.copy(color = palette.destructive))
                    Text(boxedWarning!!, style = typo.caption.copy(color = palette.foreground))
                }
            }
        }

        fdaSections.forEach { (title, content) ->
            EditorialCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(title.uppercase(), style = typo.monoEyebrow.copy(color = palette.primary))
                    Text(content.take(1200), style = typo.body.copy(fontSize = 14.sp, color = palette.foreground))
                }
            }
        }

        Spacer(Modifier.height(92.dp))
    }
}
