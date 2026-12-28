package com.dawainnovation.lens.feature.pharmacy

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.dawainnovation.lens.ui.components.DawaDialogTone
import com.dawainnovation.lens.ui.components.DawaEditorialDialog
import com.dawainnovation.lens.ui.components.SuppressWindowScrollbars
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dawainnovation.lens.core.data.cache.MapAssetCache
import com.dawainnovation.lens.core.data.cache.ScreenDataCache
import com.dawainnovation.lens.core.data.model.Medicine
import com.dawainnovation.lens.core.data.model.NdaPharmacy
import com.dawainnovation.lens.core.data.model.OutletCompactInput
import com.dawainnovation.lens.core.data.repository.DawaRepository
import com.dawainnovation.lens.core.data.repository.ScheduleLogic
import com.dawainnovation.lens.core.maps.OfflineUgandaMapManager
import com.dawainnovation.lens.core.ota.OtaAssetStore
import com.dawainnovation.lens.core.search.NativeSearchEngine
import com.dawainnovation.lens.core.util.NativeLocationManager
import com.dawainnovation.lens.core.util.NativeMapsNavigationManager
import com.dawainnovation.lens.ui.components.DropdownOption
import com.dawainnovation.lens.ui.components.EditorialCard
import com.dawainnovation.lens.ui.components.EditorialEyebrow
import com.dawainnovation.lens.ui.components.EditorialFilterDropdown
import com.dawainnovation.lens.ui.components.EditorialIconActionButton
import com.dawainnovation.lens.ui.components.EditorialSegmentRail
import com.dawainnovation.lens.ui.icons.DawaIcons
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

@Serializable
private data class PharmaciesAssetWrapper(val pharmacies: List<NdaPharmacy> = emptyList())

@Serializable
private data class DrugShopsAssetWrapper(val drugShops: List<NdaPharmacy> = emptyList())

data class RouteStep(
    val instruction: String,
    val distanceMeters: Int,
)

data class RouteGeometryResult(
    val coordinatesLngLat: List<Pair<Double, Double>>,
    val distanceKm: Double,
    val durationMinutes: Int,
    val rawDrivingSeconds: Double? = null,
    val steps: List<RouteStep> = emptyList(),
)

data class FeedbackSubmitResult(
    val success: Boolean,
    val queued: Boolean,
)

internal fun resolveOsrmProfile(mode: String): String =
    if (mode == "walking") "foot" else "driving"

internal fun formatOsrmStepInstruction(type: String?, modifier: String?, roadName: String?): String {
    val cleanType = (type?.takeIf { it.isNotBlank() } ?: "continue").replace("_", " ")
    val cleanMod = modifier?.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()
    val cleanRoad = roadName?.takeIf { it.isNotBlank() }?.let { " onto $it" }.orEmpty()
    val combined = "$cleanType$cleanMod$cleanRoad".trim()
    return combined.replaceFirstChar { if (it.isLowerCase()) it.titlecase(java.util.Locale.US) else it.toString() }
}

private val PRIORITY_UGANDA_HUBS = listOf("Kampala", "Wakiso", "Mukono", "Jinja", "Mbarara", "Gulu")

internal fun extractUgandaDistricts(outlets: List<NdaPharmacy>): List<String> {
    val seen = LinkedHashMap<String, String>()
    for (o in outlets) {
        val clean = o.district.trim()
        if (clean.isEmpty()) continue
        val key = clean.lowercase(java.util.Locale.US)
        if (!seen.containsKey(key)) seen[key] = clean
    }
    val ordered = mutableListOf<String>()
    for (hub in PRIORITY_UGANDA_HUBS) {
        val key = hub.lowercase(java.util.Locale.US)
        seen.remove(key)?.let { ordered += it }
    }
    ordered.addAll(seen.values.sortedBy { it.lowercase(java.util.Locale.US) })
    return listOf("All") + ordered
}

/**
 * Mode-aware travel time estimator ensuring intuitive ordering (`driving` <= `boda_boda` <= `walking`):
 * - `driving` (Car): OSRM driving duration when available, else ~40 km/h fallback
 * - `boda_boda` (Boda): ~26 km/h motorcycle average (and >= 1.25x car route time, never faster than car)
 * - `walking` (Walk): ~4.8 km/h pedestrian pace
 */
internal fun computeModeEtaMinutes(
    distanceKm: Double,
    mode: String,
    osrmDrivingSeconds: Double? = null,
): Int {
    if (distanceKm <= 0.03) return 1
    val validDrivingSecs = osrmDrivingSeconds?.takeIf { it > 0.0 }
    val carMins = validDrivingSecs
        ?.let { (it / 60.0).roundToInt().coerceAtLeast(1) }
        ?: ((distanceKm / 40.0) * 60.0).roundToInt().coerceAtLeast(1)
    val walkMins = ((distanceKm / 4.8) * 60.0).roundToInt().coerceAtLeast(1)

    return when (mode) {
        "walking" -> max(walkMins, if (distanceKm >= 0.2) carMins + 2 else carMins)
        "boda_boda" -> {
            val speedBodaMins = ((distanceKm / 26.0) * 60.0).roundToInt().coerceAtLeast(1)
            val scaledCarBodaMins = validDrivingSecs
                ?.let { ((it / 60.0) * 1.25).roundToInt().coerceAtLeast(1) }
                ?: speedBodaMins
            val minAboveCar = if (distanceKm >= 0.35) carMins + 1 else carMins
            val bodaMins = max(max(speedBodaMins, scaledCarBodaMins), minAboveCar)
            if (walkMins > minAboveCar) bodaMins.coerceAtMost(walkMins - 1) else bodaMins
        }
        else -> carMins
    }
}

private fun formatEtaMinutes(minutes: Int): String {
    if (minutes < 60) return "$minutes min"
    val hrs = minutes / 60
    val rem = minutes % 60
    return if (rem == 0) "${hrs}h" else "${hrs}h ${rem}m"
}

@Singleton
class NdaPharmacyService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
    private val searchEngine: NativeSearchEngine,
    private val okHttpClient: OkHttpClient,
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth,
) {
    @Volatile private var pharmaciesCache: List<NdaPharmacy>? = null
    @Volatile private var drugShopsCache: List<NdaPharmacy>? = null

    fun invalidateCache(datasetId: Int? = null) {
        if (datasetId == null || datasetId == 0) pharmaciesCache = null
        if (datasetId == null || datasetId == 1) drugShopsCache = null
    }

    private suspend fun ensureDatasetLoaded(datasetId: Int): List<NdaPharmacy> = withContext(Dispatchers.IO) {
        if (datasetId == 0) {
            pharmaciesCache?.let { return@withContext it }
            val assetPath = "data/ndaPharmacies.json"
            val hadOtaOverride = OtaAssetStore.hasOtaOverride(context, assetPath)
            val list = runCatching {
                val raw = OtaAssetStore.openAsset(context, assetPath).bufferedReader().use { it.readText() }
                json.decodeFromString<PharmaciesAssetWrapper>(raw).pharmacies.map {
                    it.copy(outletType = "pharmacy")
                }
            }.recoverCatching { firstErr ->
                if (!hadOtaOverride) throw firstErr
                OtaAssetStore.clearCorruptOverride(context, assetPath)
                val raw = context.assets.open(assetPath).bufferedReader().use { it.readText() }
                json.decodeFromString<PharmaciesAssetWrapper>(raw).pharmacies.map {
                    it.copy(outletType = "pharmacy")
                }
            }.getOrThrow()
            pharmaciesCache = list
            val compact = list.mapIndexed { idx, o ->
                OutletCompactInput(
                    i = idx,
                    la = o.latitude,
                    lo = o.longitude,
                    r = o.isRetail,
                    d = o.district,
                    s = "${o.name}\u001f${o.address}\u001f${o.street}\u001f${o.pharmacist}\u001f${o.district}\u001f${o.premiseNo}",
                )
            }
            searchEngine.loadOutlets(0, compact)
            list
        } else {
            drugShopsCache?.let { return@withContext it }
            val assetPath = "data/ndaDrugShops.json"
            val hadOtaOverride = OtaAssetStore.hasOtaOverride(context, assetPath)
            val list = runCatching {
                val raw = OtaAssetStore.openAsset(context, assetPath).bufferedReader().use { it.readText() }
                json.decodeFromString<DrugShopsAssetWrapper>(raw).drugShops.map {
                    it.copy(outletType = "drug_shop")
                }
            }.recoverCatching { firstErr ->
                if (!hadOtaOverride) throw firstErr
                OtaAssetStore.clearCorruptOverride(context, assetPath)
                val raw = context.assets.open(assetPath).bufferedReader().use { it.readText() }
                json.decodeFromString<DrugShopsAssetWrapper>(raw).drugShops.map {
                    it.copy(outletType = "drug_shop")
                }
            }.getOrThrow()
            drugShopsCache = list
            val compact = list.mapIndexed { idx, o ->
                OutletCompactInput(
                    i = idx,
                    la = o.latitude,
                    lo = o.longitude,
                    r = o.isRetail,
                    d = o.district,
                    s = "${o.name}\u001f${o.district}\u001f${o.address}\u001f${o.region}\u001f${o.premiseNo}",
                )
            }
            searchEngine.loadOutlets(1, compact)
            list
        }
    }

    suspend fun searchNearby(
        datasetId: Int,
        userLat: Double,
        userLng: Double,
        query: String = "",
        district: String = "",
        onlyRetail: Boolean = false,
        radiusKm: Double = 30.0,
        limit: Int = 50,
    ): List<NdaPharmacy> {
        val list = ensureDatasetLoaded(datasetId)
        val cleanQuery = query.trim()
        val cleanDistrict = district.trim()
        val hits = searchEngine.queryOutlets(
            datasetId = datasetId,
            userLat = userLat,
            userLng = userLng,
            radiusKm = radiusKm,
            query = cleanQuery,
            district = cleanDistrict,
            onlyRetail = onlyRetail,
            limit = limit,
            ignoreRadius = cleanQuery.isNotEmpty() || (cleanDistrict.isNotEmpty() && cleanDistrict != "all"),
        )
        if (hits.isNotEmpty()) {
            return hits.mapNotNull { h ->
                list.getOrNull(h.i)?.copy(distanceKm = h.d)
            }
        }
        val topHits = searchEngine.queryOutlets(
            datasetId = datasetId,
            userLat = userLat,
            userLng = userLng,
            query = cleanQuery,
            district = cleanDistrict,
            onlyRetail = onlyRetail,
            limit = limit,
            ignoreRadius = true,
        )
        return topHits.mapNotNull { h -> list.getOrNull(h.i)?.copy(distanceKm = h.d) }
    }

    suspend fun getAvailableDistricts(datasetId: Int): List<String> = withContext(Dispatchers.Default) {
        val list = ensureDatasetLoaded(datasetId)
        extractUgandaDistricts(list)
    }

    suspend fun fetchRoute(
        userLat: Double,
        userLng: Double,
        destLat: Double,
        destLng: Double,
        mode: String,
    ): RouteGeometryResult = withContext(Dispatchers.IO) {
        val profile = resolveOsrmProfile(mode)
        val url = "https://router.project-osrm.org/route/v1/$profile/$userLng,$userLat;$destLng,$destLat?overview=full&geometries=geojson&steps=true"

        val cloudRoute = runCatching {
            val req = Request.Builder().url(url).header("User-Agent", "DawaLens-Android").build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string() ?: return@runCatching null
                val root = json.parseToJsonElement(body).jsonObject
                val route0 = root["routes"]?.jsonArray?.firstOrNull()?.jsonObject ?: return@runCatching null
                val distMeters = route0["distance"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: 0.0
                val durSecs = route0["duration"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: 0.0
                val coordsArr = route0["geometry"]?.jsonObject?.get("coordinates")?.jsonArray ?: return@runCatching null
                val pts = coordsArr.mapNotNull { pair ->
                    val arr = pair.jsonArray
                    val lng = arr.getOrNull(0)?.jsonPrimitive?.content?.toDoubleOrNull() ?: return@mapNotNull null
                    val lat = arr.getOrNull(1)?.jsonPrimitive?.content?.toDoubleOrNull() ?: return@mapNotNull null
                    lng to lat
                }
                if (pts.size < 2) return@runCatching null
                val stepsArr = route0["legs"]?.jsonArray?.firstOrNull()?.jsonObject?.get("steps")?.jsonArray
                val parsedSteps = stepsArr?.take(25)?.mapNotNull { el ->
                    val sObj = el.jsonObject
                    val man = sObj["maneuver"]?.jsonObject
                    val ins = formatOsrmStepInstruction(
                        type = man?.get("type")?.jsonPrimitive?.content,
                        modifier = man?.get("modifier")?.jsonPrimitive?.content,
                        roadName = sObj["name"]?.jsonPrimitive?.content,
                    )
                    val dist = sObj["distance"]?.jsonPrimitive?.content?.toDoubleOrNull()?.roundToInt() ?: 0
                    if (ins.isBlank()) null else RouteStep(ins, dist.coerceAtLeast(0))
                }.orEmpty()
                val km = ((distMeters / 1000.0) * 100.0).roundToInt() / 100.0
                val drivingSecs = if (profile == "driving") durSecs else null
                val mins = computeModeEtaMinutes(km, mode, drivingSecs)
                RouteGeometryResult(pts, km, mins, rawDrivingSeconds = drivingSecs, steps = parsedSteps)
            }
        }.getOrNull()

        if (cloudRoute != null) return@withContext cloudRoute

        val fallbackKm = ((searchEngine.haversineDistanceKm(userLat, userLng, destLat, destLng)) * 100.0).roundToInt() / 100.0
        val fallbackMins = computeModeEtaMinutes(fallbackKm, mode, null)
        RouteGeometryResult(
            coordinatesLngLat = listOf(userLng to userLat, destLng to destLat),
            distanceKm = fallbackKm,
            durationMinutes = fallbackMins,
            rawDrivingSeconds = null,
            steps = emptyList(),
        )
    }

    suspend fun submitCommunityFeedback(
        outlet: NdaPharmacy,
        userLat: Double,
        userLng: Double,
        feedbackType: String,
        notes: String? = null,
    ): FeedbackSubmitResult {
        val uid = auth.currentUser?.uid
        val fbId = "fb-${System.currentTimeMillis()}"
        val cleanNotes = notes?.trim()?.takeIf { it.isNotEmpty() }
        val doc = buildMap<String, Any?> {
            put("id", fbId)
            put("pharmacyId", outlet.id.ifBlank { outlet.premiseNo })
            put("pharmacyName", outlet.name)
            put("currentLat", outlet.latitude.takeIf { it.isFinite() } ?: userLat)
            put("currentLng", outlet.longitude.takeIf { it.isFinite() } ?: userLng)
            put("verifiedLat", userLat)
            put("verifiedLng", userLng)
            put("feedbackType", feedbackType)
            if (cleanNotes != null) put("notes", cleanNotes)
            if (uid != null) put("userId", uid)
            put("submittedAt", ScheduleLogic.nowIso())
            put("synced", true)
        }
        val pushed = if (uid != null) {
            runCatching {
                firestore.collection("pharmacy_feedback").add(doc).await()
                true
            }.getOrDefault(false)
        } else {
            false
        }
        if (pushed) return FeedbackSubmitResult(success = true, queued = false)

        // Queue locally in SharedPreferences for offline resilience
        runCatching {
            val prefs = context.getSharedPreferences("dawa_pharmacy_feedback_queue", Context.MODE_PRIVATE)
            val arr = runCatching { org.json.JSONArray(prefs.getString("queue", "[]") ?: "[]") }
                .getOrElse { org.json.JSONArray() }
            arr.put(org.json.JSONObject().apply {
                put("id", fbId)
                put("pharmacyId", outlet.id.ifBlank { outlet.premiseNo })
                put("pharmacyName", outlet.name)
                put("currentLat", outlet.latitude)
                put("currentLng", outlet.longitude)
                put("verifiedLat", userLat)
                put("verifiedLng", userLng)
                put("feedbackType", feedbackType)
                if (cleanNotes != null) put("notes", cleanNotes)
                put("submittedAt", ScheduleLogic.nowIso())
            })
            prefs.edit().putString("queue", arr.toString()).apply()
        }
        return FeedbackSubmitResult(success = true, queued = true)
    }
}

@Composable
fun PharmacyFinderScreen(
    pharmacyService: NdaPharmacyService,
    locationManager: NativeLocationManager,
    mapsNavigation: NativeMapsNavigationManager,
    onBack: () -> Unit,
    screenCache: ScreenDataCache? = null,
    repository: DawaRepository? = null,
) {
    val context = LocalContext.current
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val scope = rememberCoroutineScope()

    // Default Kampala coordinates (0.3476, 32.5825) matching DEFAULT_KAMPALA_COORDS
    var userLat by remember { mutableDoubleStateOf(0.3476) }
    var userLng by remember { mutableDoubleStateOf(32.5825) }
    var isUsingDefaultKampala by remember { mutableStateOf(true) }
    var outletTab by remember { mutableIntStateOf(0) } // 0 = NDA Pharmacies, 1 = Drug Shops
    var transportMode by remember { mutableStateOf("boda_boda") }
    var searchQuery by remember { mutableStateOf("") }
    var selectedDistrict by remember { mutableStateOf("All") }
    var availableDistricts by remember { mutableStateOf(listOf("All", "Kampala", "Wakiso", "Mukono")) }
    var retailOnly by remember { mutableStateOf(true) }
    var outlets by remember { mutableStateOf<List<NdaPharmacy>>(emptyList()) }
    var selectedOutlet by remember { mutableStateOf<NdaPharmacy?>(null) }
    var baseRoute by remember { mutableStateOf<RouteGeometryResult?>(null) }
    var stepsExpanded by remember { mutableStateOf(false) }
    var isMapFullscreen by remember { mutableStateOf(false) }
    var isSatelliteMap by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var verifyDialogOutlet by remember { mutableStateOf<NdaPharmacy?>(null) }
    var refillDialogOutlet by remember { mutableStateOf<NdaPharmacy?>(null) }
    var feedbackToast by remember { mutableStateOf<String?>(null) }
    var recenterTick by remember { mutableIntStateOf(0) }
    var cachedMedicines by remember { mutableStateOf<List<Medicine>>(emptyList()) }
    LaunchedEffect(repository) {
        if (repository != null) {
            cachedMedicines = repository.medicines.value.sortedBy { it.currentQuantity ?: Double.MAX_VALUE }
        }
    }
    LaunchedEffect(outletTab) {
        availableDistricts = pharmacyService.getAvailableDistricts(outletTab)
    }

    // Instant zero-latency ETA recalculation whenever transportMode changes (Boda / Drive / Walk)
    val activeRoute = remember(baseRoute, transportMode) {
        baseRoute?.let { r ->
            r.copy(durationMinutes = computeModeEtaMinutes(r.distanceKm, transportMode, r.rawDrivingSeconds))
        }
    }

    val locPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) {
            scope.launch {
                locationManager.getCurrentLocation()?.let { fix ->
                    userLat = fix.latitude
                    userLng = fix.longitude
                    isUsingDefaultKampala = false
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            locationManager.getCurrentLocation()?.let { fix ->
                userLat = fix.latitude
                userLng = fix.longitude
                isUsingDefaultKampala = false
            }
        } else {
            locPermLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }

    val pharmacyCacheKey = remember(outletTab, userLat, userLng, searchQuery, selectedDistrict, retailOnly) {
        val latBucket = (userLat * 100.0).roundToInt()
        val lngBucket = (userLng * 100.0).roundToInt()
        "pharmacies|$outletTab|$latBucket|$lngBucket|${searchQuery.trim().lowercase()}|$selectedDistrict|$retailOnly"
    }

    LaunchedEffect(pharmacyCacheKey) {
        val cached = screenCache?.get<List<NdaPharmacy>>(pharmacyCacheKey)
        if (cached != null) {
            outlets = cached
            if (selectedOutlet == null || cached.none { it.premiseNo == selectedOutlet?.premiseNo && it.name == selectedOutlet?.name }) {
                selectedOutlet = cached.firstOrNull()
            }
            loading = false
            return@LaunchedEffect
        }
        loading = true
        val results = pharmacyService.searchNearby(
            datasetId = outletTab,
            userLat = userLat,
            userLng = userLng,
            query = searchQuery,
            district = if (selectedDistrict == "All") "" else selectedDistrict,
            onlyRetail = outletTab == 0 && retailOnly,
            limit = 50,
        )
        outlets = results
        screenCache?.put(pharmacyCacheKey, results)
        if (selectedOutlet == null || results.none { it.premiseNo == selectedOutlet?.premiseNo && it.name == selectedOutlet?.name }) {
            selectedOutlet = results.firstOrNull()
        }
        loading = false
    }

    val osrmProfileKey = remember(transportMode) { resolveOsrmProfile(transportMode) }
    LaunchedEffect(selectedOutlet, userLat, userLng, osrmProfileKey) {
        val sel = selectedOutlet ?: run {
            baseRoute = null
            return@LaunchedEffect
        }
        val latBucket = (userLat * 100.0).roundToInt()
        val lngBucket = (userLng * 100.0).roundToInt()
        val routeKey = "route|${sel.premiseNo}|${sel.name}|$latBucket|$lngBucket|$osrmProfileKey"
        val cachedRoute = screenCache?.get<RouteGeometryResult>(routeKey)
        if (cachedRoute != null) {
            baseRoute = cachedRoute
            return@LaunchedEffect
        }
        val fetched = pharmacyService.fetchRoute(userLat, userLng, sel.latitude, sel.longitude, transportMode)
        baseRoute = fetched
        screenCache?.put(routeKey, fetched)
    }

    val transportModeLabel = when (transportMode) {
        "boda_boda" -> "Boda"
        "walking" -> "Walk"
        else -> "Car"
    }

    // Full-Screen Interactive Pharmacy Locator Map Dialog (Docked zero-overlap chrome)
    if (isMapFullscreen) {
        Dialog(
            onDismissRequest = { isMapFullscreen = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            SuppressWindowScrollbars()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.background),
            ) {
                // Docked Top Header (sits above the map — zero overlap with routes!)
                Surface(
                    color = palette.card,
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp),
                            shape = DawaShapes.pill,
                            color = palette.secondary,
                            border = BorderStroke(1.dp, palette.border),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (outletTab == 0) Color(0xFF10B981) else Color(0xFF0EA5E9)),
                                )
                                Text(
                                    text = "${outlets.size} ${if (outletTab == 0) "Pharmacies" else "Drug Shops"}",
                                    style = typo.monoEyebrow.copy(color = palette.foreground, fontSize = 10.sp),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PharmacyMapStyleTogglePill(
                                isSatellite = isSatelliteMap,
                                onToggle = { isSatelliteMap = !isSatelliteMap },
                                height = 42.dp,
                            )
                            EditorialIconActionButton(
                                icon = DawaIcons.Crosshair,
                                contentDescription = "Center Route & GPS",
                                onClick = {
                                    recenterTick++
                                    scope.launch {
                                        locationManager.getCurrentLocation()?.let { fix ->
                                            userLat = fix.latitude
                                            userLng = fix.longitude
                                        }
                                    }
                                },
                                size = 42.dp,
                                iconSize = 18.dp,
                                containerColor = palette.secondary,
                                contentColor = palette.primary,
                            )
                            EditorialIconActionButton(
                                icon = DawaIcons.Minimize2,
                                contentDescription = "Exit Full Screen",
                                onClick = { isMapFullscreen = false },
                                size = 42.dp,
                                iconSize = 18.dp,
                                containerColor = palette.secondary,
                                contentColor = palette.foreground,
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(palette.border),
                )

                // 100% Unobstructed Full-Screen Map Canvas
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    MapLibreRouteView(
                        context = context,
                        isDark = palette.isDark,
                        isSatellite = isSatelliteMap,
                        userLat = userLat,
                        userLng = userLng,
                        outlets = outlets.take(50),
                        selectedOutlet = selectedOutlet,
                        route = activeRoute,
                        onSelectOutlet = { clicked -> selectedOutlet = clicked },
                        edgePaddingDp = 44,
                        recenterTick = recenterTick,
                    )
                }

                // Docked Bottom Route & Transport Sheet (sits below the map — zero overlap with routes!)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(palette.border),
                )
                Surface(
                    color = palette.card,
                    shadowElevation = 6.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PharmacyTransportSelectorPill(
                            transportMode = transportMode,
                            activeEtaText = activeRoute?.let { "~${formatEtaMinutes(it.durationMinutes)}" },
                            primaryColor = palette.primary,
                            onSelectMode = { transportMode = it },
                        )

                        if (selectedOutlet != null && activeRoute != null) {
                            val sel = selectedOutlet!!
                            val r = activeRoute
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(
                                        text = sel.name,
                                        style = typo.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${r.distanceKm} km · ~${formatEtaMinutes(r.durationMinutes)} ($transportModeLabel) · ${sel.district}",
                                        style = typo.caption.copy(color = Color(0xFF0D9488), fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (!sel.phone.isNullOrBlank()) {
                                        EditorialIconActionButton(
                                            icon = DawaIcons.Phone,
                                            contentDescription = "Call Outlet",
                                            onClick = { mapsNavigation.dialPhone(sel.phone) },
                                            size = 44.dp,
                                            iconSize = 18.dp,
                                        )
                                    }
                                    Surface(
                                        onClick = {
                                            mapsNavigation.launchExternalNavigation(sel.latitude, sel.longitude, sel.name, transportMode)
                                        },
                                        shape = CircleShape,
                                        color = palette.primary,
                                        modifier = Modifier.height(44.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 16.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(DawaIcons.Navigation, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                            Text(
                                                text = "Start",
                                                color = Color.White,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                softWrap = false,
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

    if (verifyDialogOutlet != null) {
        val target = verifyDialogOutlet!!
        var selectedReportType by remember(target.id) { mutableStateOf("confirm_location") }
        var reportNotes by remember(target.id) { mutableStateOf("") }
        val reportOptions = listOf(
            "confirm_location" to "Confirm Location",
            "wrong_location" to "Wrong Coordinates",
            "permanently_closed" to "Closed",
            "suspected_counterfeit" to "Suspected Counterfeit",
            "unlicensed_outlet" to "Unlicensed Outlet",
        )
        DawaEditorialDialog(
            onDismissRequest = { verifyDialogOutlet = null },
            tone = if (selectedReportType == "suspected_counterfeit" || selectedReportType == "unlicensed_outlet") {
                DawaDialogTone.WARNING
            } else {
                DawaDialogTone.APPROVAL
            },
            eyebrow = "NDA DIRECTORY",
            eyebrowIndex = "01",
            icon = DawaIcons.ShieldCheck,
            title = "Verify or Report ${target.name}",
            confirmLabel = "Submit",
            onConfirm = {
                scope.launch {
                    val res = pharmacyService.submitCommunityFeedback(target, userLat, userLng, selectedReportType, reportNotes)
                    feedbackToast = if (res.queued) {
                        "Saved offline — will sync to NDA community directory when online."
                    } else {
                        "Report submitted — webale nnyo!"
                    }
                    verifyDialogOutlet = null
                }
            },
            dismissLabel = "Cancel",
            bodyContent = {
                reportOptions.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        pair.forEach { (key, label) ->
                            val active = selectedReportType == key
                            val danger = key == "suspected_counterfeit" || key == "unlicensed_outlet"
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { selectedReportType = key },
                                shape = CircleShape,
                                color = when {
                                    active && danger -> Color(0xFFE11D48).copy(alpha = 0.16f)
                                    active -> palette.primary.copy(alpha = 0.14f)
                                    else -> palette.secondary
                                },
                                border = BorderStroke(
                                    1.dp,
                                    when {
                                        active && danger -> Color(0xFFE11D48)
                                        active -> palette.primary
                                        else -> palette.border
                                    }
                                ),
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = when {
                                        active && danger -> Color(0xFFE11D48)
                                        active -> palette.primary
                                        else -> palette.mutedForeground
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = reportNotes,
                    onValueChange = { reportNotes = it },
                    label = { Text("Notes / landmark (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFE11D48).copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, Color(0xFFE11D48).copy(alpha = 0.25f)),
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Official Uganda NDA Whistleblower Hotline", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE11D48))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            Surface(
                                modifier = Modifier.weight(1f).clickable { mapsNavigation.dialPhone("0800101999") },
                                shape = CircleShape,
                                color = Color(0xFFE11D48),
                            ) {
                                Text("Call 0800 101 999", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp), maxLines = 1)
                            }
                            Surface(
                                modifier = Modifier.weight(1f).clickable {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/256791415555")))
                                    }
                                },
                                shape = CircleShape,
                                color = Color(0xFF059669),
                            ) {
                                Text("WhatsApp 0791 415 555", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp), maxLines = 1)
                            }
                        }
                    }
                }
            },
        )
    }

    if (refillDialogOutlet != null && repository != null) {
        val targetOutlet = refillDialogOutlet!!
        val meds = remember(cachedMedicines) {
            cachedMedicines.ifEmpty { repository.medicines.value.sortedBy { it.currentQuantity ?: Double.MAX_VALUE } }
        }
        var pickedMedId by remember(targetOutlet.id) { mutableStateOf(meds.firstOrNull()?.id.orEmpty()) }
        var qtyText by remember(targetOutlet.id) {
            mutableStateOf((meds.firstOrNull()?.totalQuantity?.toInt() ?: 30).toString())
        }
        var batchText by remember(targetOutlet.id) { mutableStateOf("") }
        var expiryText by remember(targetOutlet.id) { mutableStateOf("") }
        DawaEditorialDialog(
            onDismissRequest = { refillDialogOutlet = null },
            tone = DawaDialogTone.APPROVAL,
            eyebrow = "MED VAULT REFILL",
            eyebrowIndex = "01",
            icon = DawaIcons.Package,
            title = "Log Refill at ${targetOutlet.name}",
            message = if (meds.isEmpty()) "No medicines in your MedVault yet. Add a medicine first to track refills." else null,
            confirmLabel = if (meds.isNotEmpty()) "Save Refill" else "Close",
            confirmEnabled = true,
            onConfirm = {
                if (meds.isEmpty()) {
                    refillDialogOutlet = null
                    return@DawaEditorialDialog
                }
                val pickedMed = meds.find { it.id == pickedMedId } ?: return@DawaEditorialDialog
                val qty = (qtyText.toDoubleOrNull() ?: 30.0).coerceAtLeast(1.0)
                scope.launch {
                    val notePart = "Refilled at ${targetOutlet.name}"
                    val updatedNotes = listOfNotNull(pickedMed.notes?.takeIf { it.isNotBlank() }, notePart).joinToString(" · ")
                    repository.updateMedicine(
                        pickedMed.copy(
                            currentQuantity = qty,
                            totalQuantity = maxOf(qty, pickedMed.totalQuantity ?: qty),
                            batchNumber = batchText.trim().ifBlank { pickedMed.batchNumber },
                            expiryDate = expiryText.trim().ifBlank { pickedMed.expiryDate },
                            notes = updatedNotes,
                        )
                    )
                    feedbackToast = "Refilled ${pickedMed.name} (${qty.toInt()}) at ${targetOutlet.name}."
                    refillDialogOutlet = null
                }
            },
            dismissLabel = if (meds.isNotEmpty()) "Cancel" else null,
            bodyContent = if (meds.isNotEmpty()) {
                {
                    val pickedMed = meds.find { it.id == pickedMedId } ?: meds.first()
                    EditorialFilterDropdown(
                        options = meds.map { m -> DropdownOption(m.id, "${m.name} (${m.currentQuantity?.toInt() ?: 0} left)") },
                        selected = pickedMed.id,
                        onSelect = { id ->
                            pickedMedId = id
                            meds.find { it.id == id }?.totalQuantity?.toInt()?.let { qtyText = it.toString() }
                        },
                        prefixLabel = "Med",
                        leadingIcon = DawaIcons.Package,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it.filter(Char::isDigit).take(4) },
                        label = { Text("Refill Quantity") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = batchText,
                        onValueChange = { batchText = it.take(40) },
                        label = { Text("Batch / Lot (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = expiryText,
                        onValueChange = { expiryText = it.take(10) },
                        label = { Text("Expiry YYYY-MM-DD (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else null,
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header matching PharmacyFinderModal.tsx
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    EditorialIconActionButton(
                        icon = DawaIcons.ArrowLeft,
                        contentDescription = "Back",
                        onClick = onBack,
                        size = 42.dp,
                        iconSize = 18.dp,
                        containerColor = palette.secondary,
                    )
                    Column {
                        EditorialEyebrow(
                            label = if (outletTab == 0) "NDA Licensed Pharmacies" else "NDA Licensed Drug Shops",
                            dotColor = Color(0xFF059669),
                        )
                        Text("Uganda Outlet Locator", style = typo.displaySmall.copy(fontSize = 22.sp))
                    }
                }
                EditorialIconActionButton(
                    icon = DawaIcons.Crosshair,
                    contentDescription = "Center GPS",
                    onClick = {
                        recenterTick++
                        scope.launch {
                            locationManager.getCurrentLocation()?.let { fix ->
                                userLat = fix.latitude
                                userLng = fix.longitude
                            }
                        }
                    },
                    size = 42.dp,
                    iconSize = 18.dp,
                    contentColor = palette.primary,
                )
            }
        }

        if (feedbackToast != null) {
            item(key = "toast") {
                Surface(
                    shape = DawaShapes.md,
                    color = palette.success.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, palette.success.copy(alpha = 0.3f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(DawaIcons.CheckCircle, contentDescription = null, tint = palette.success, modifier = Modifier.size(15.dp))
                        Text(feedbackToast!!, style = typo.caption.copy(color = palette.foreground))
                    }
                }
            }
        }

        // GPS Fallback Banner when defaulting to Kampala
        if (isUsingDefaultKampala) {
            item(key = "gps_fallback_banner") {
                Surface(
                    onClick = {
                        locPermLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    },
                    shape = DawaShapes.md,
                    color = Color(0xFFF59E0B).copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.35f)),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(DawaIcons.Crosshair, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(14.dp))
                        Text(
                            text = "Showing default Kampala area · Tap to use live GPS",
                            style = typo.caption.copy(color = palette.foreground, fontWeight = FontWeight.Medium),
                        )
                    }
                }
            }
        }

        // Tabs: Pharmacies (3,827) vs Drug Shops (5,869)
        item(key = "tabs") {
            EditorialSegmentRail(
                options = listOf("NDA Pharmacies", "Licensed Drug Shops"),
                selectedIndex = outletTab,
                onSelect = {
                    outletTab = it
                    selectedOutlet = null
                },
            )
        }

        // Interactive Docked-Chrome MapLibre Canvas (zero floating overlays over route!)
        item(key = "map_card") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = palette.card,
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Docked Top Toolbar (above the map)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp),
                            shape = DawaShapes.pill,
                            color = palette.secondary,
                            border = BorderStroke(1.dp, palette.border),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (outletTab == 0) Color(0xFF10B981) else Color(0xFF0EA5E9)),
                                )
                                Text(
                                    text = "${outlets.size} ${if (outletTab == 0) "pharmacies" else "drug shops"}",
                                    style = typo.monoEyebrow.copy(color = palette.foreground, fontSize = 9.5.sp),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PharmacyMapStyleTogglePill(
                                isSatellite = isSatelliteMap,
                                onToggle = { isSatelliteMap = !isSatelliteMap },
                                height = 38.dp,
                            )
                            EditorialIconActionButton(
                                icon = DawaIcons.Crosshair,
                                contentDescription = "Center Route & GPS",
                                onClick = {
                                    recenterTick++
                                    scope.launch {
                                        locationManager.getCurrentLocation()?.let { fix ->
                                            userLat = fix.latitude
                                            userLng = fix.longitude
                                        }
                                    }
                                },
                                size = 38.dp,
                                iconSize = 17.dp,
                                containerColor = palette.secondary,
                                contentColor = palette.primary,
                            )
                            EditorialIconActionButton(
                                icon = DawaIcons.Maximize2,
                                contentDescription = "Full Screen Map",
                                onClick = { isMapFullscreen = true },
                                size = 38.dp,
                                iconSize = 17.dp,
                                containerColor = palette.secondary,
                                contentColor = palette.foreground,
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(palette.border),
                    )

                    // 100% Unobstructed Map Canvas (deferred past enter transition for jank-free open)
                    var mountInlineMap by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) {
                        withFrameNanos { }
                        delay(180L)
                        mountInlineMap = true
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                            .background(palette.muted.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (mountInlineMap) {
                            MapLibreRouteView(
                                context = context,
                                isDark = palette.isDark,
                                isSatellite = isSatelliteMap,
                                userLat = userLat,
                                userLng = userLng,
                                outlets = outlets.take(35),
                                selectedOutlet = selectedOutlet,
                                route = activeRoute,
                                onSelectOutlet = { clicked -> selectedOutlet = clicked },
                                edgePaddingDp = 36,
                                recenterTick = recenterTick,
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(DawaIcons.MapPin, contentDescription = null, tint = palette.primary, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "Loading route map...",
                                    style = typo.caption.copy(color = palette.mutedForeground, fontWeight = FontWeight.Medium),
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(palette.border),
                    )

                    // Docked Bottom Transport Bar (below the map)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        PharmacyTransportSelectorPill(
                            transportMode = transportMode,
                            activeEtaText = activeRoute?.let { "~${formatEtaMinutes(it.durationMinutes)}" },
                            primaryColor = palette.primary,
                            onSelectMode = { transportMode = it },
                        )
                    }
                }
            }
        }

        // Selected Outlet Active Route Summary Card
        if (activeRoute != null && selectedOutlet != null) {
            item(key = "active_route_banner") {
                val r = activeRoute!!
                val sel = selectedOutlet!!
                EditorialCard(
                    borderColor = Color(0xFF0D9488).copy(alpha = 0.45f),
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(DawaIcons.ShieldCheck, contentDescription = null, tint = Color(0xFF059669), modifier = Modifier.size(15.dp))
                                Text(
                                    text = sel.name,
                                    style = typo.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = "${r.distanceKm} km · ~${formatEtaMinutes(r.durationMinutes)} ($transportModeLabel) · ${sel.district}",
                                style = typo.caption.copy(color = Color(0xFF0D9488), fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (sel.premiseNo.isNotBlank()) {
                                Text(
                                    text = "NDA License: ${sel.premiseNo}${if (sel.pharmacist.isNotBlank()) " · Supt: ${sel.pharmacist}" else ""}",
                                    style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (r.steps.isNotEmpty()) {
                                Text(
                                    text = if (stepsExpanded) "Hide steps ▲" else "Turn-by-turn (${r.steps.size} steps) ▼",
                                    style = typo.caption.copy(color = palette.primary, fontWeight = FontWeight.SemiBold, fontSize = 11.sp),
                                    modifier = Modifier.clickable { stepsExpanded = !stepsExpanded },
                                )
                                if (stepsExpanded) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(top = 4.dp)) {
                                        r.steps.take(10).forEachIndexed { idx, step ->
                                            Text(
                                                text = "${idx + 1}. ${step.instruction} (${if (step.distanceMeters >= 1000) "${"%.1f".format(step.distanceMeters / 1000.0)} km" else "${step.distanceMeters} m"})",
                                                style = typo.caption.copy(fontSize = 10.5.sp, color = palette.mutedForeground),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Surface(
                            onClick = {
                                mapsNavigation.launchExternalNavigation(sel.latitude, sel.longitude, sel.name, transportMode)
                            },
                            shape = CircleShape,
                            color = palette.primary,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(DawaIcons.Navigation, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                Text(
                                    text = "Start",
                                    color = Color.White,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Search + District & Retail Filter Chips
        item(key = "search_and_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search pharmacy, street, pharmacist, or license…") },
                    leadingIcon = { Icon(DawaIcons.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(DawaIcons.ClosePlain, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = DawaShapes.pill,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.card,
                        unfocusedContainerColor = palette.card,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                // Compact District Dropdown + Retail Toggle (zero horizontal scroll!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val districtOptions = remember(availableDistricts) {
                        availableDistricts.map { dist ->
                            DropdownOption(
                                value = dist,
                                label = if (dist == "All") "All Districts (${(availableDistricts.size - 1).coerceAtLeast(0)})" else dist,
                            )
                        }
                    }
                    EditorialFilterDropdown(
                        options = districtOptions,
                        selected = selectedDistrict,
                        onSelect = { selectedDistrict = it },
                        prefixLabel = "District",
                        leadingIcon = DawaIcons.MapPin,
                        modifier = Modifier.weight(1f),
                    )

                    if (outletTab == 0) {
                        Surface(
                            onClick = { retailOnly = !retailOnly },
                            shape = DawaShapes.pill,
                            color = if (retailOnly) Color(0xFF059669).copy(alpha = 0.14f) else palette.card,
                            border = BorderStroke(1.dp, if (retailOnly) Color(0xFF059669) else palette.border),
                            modifier = Modifier.height(42.dp),
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 13.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (retailOnly) "Retail ✓" else "All Types",
                                    style = typo.caption.copy(
                                        fontSize = 12.sp,
                                        color = if (retailOnly) Color(0xFF059669) else palette.mutedForeground,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (loading) {
            item(key = "loading_row") {
                Row(
                    modifier = Modifier.padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text("Ranking NDA licensed outlets by distance…", style = typo.caption)
                }
            }
        } else if (outlets.isEmpty()) {
            item(key = "empty_row") {
                EditorialCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("No matching outlets found", style = typo.body.copy(fontWeight = FontWeight.SemiBold))
                        Text(
                            text = "Try clearing the search query or switching district filters to view nearby NDA licensed outlets.",
                            style = typo.caption.copy(color = palette.mutedForeground),
                        )
                    }
                }
            }
        } else {
            items(
                items = outlets,
                key = { "${it.outletType}_${it.premiseNo}_${it.name}_${it.latitude}" },
                contentType = { "nda_outlet_card" },
            ) { outlet ->
                val isSelected = selectedOutlet?.name == outlet.name && selectedOutlet?.latitude == outlet.latitude
                EditorialCard(
                    onClick = { selectedOutlet = outlet },
                    borderColor = if (isSelected) palette.primary else palette.border,
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = outlet.name,
                                    style = typo.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
                                )
                                Text(
                                    text = listOf(outlet.street, outlet.address, outlet.district)
                                        .filter { it.isNotBlank() }
                                        .distinct()
                                        .joinToString(", "),
                                    style = typo.caption.copy(color = palette.mutedForeground),
                                )
                                if (outlet.premiseNo.isNotBlank() || outlet.pharmacist.isNotBlank()) {
                                    Text(
                                        text = buildString {
                                            if (outlet.premiseNo.isNotBlank()) append("NDA: ${outlet.premiseNo}")
                                            if (outlet.pharmacist.isNotBlank()) {
                                                if (isNotEmpty()) append(" · ")
                                                append(outlet.pharmacist)
                                            }
                                        },
                                        style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = Color(0xFF059669)),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            outlet.distanceKm?.let { km ->
                                val itemEta = formatEtaMinutes(computeModeEtaMinutes(km, transportMode, null))
                                Surface(shape = CircleShape, color = palette.secondary) {
                                    Text(
                                        text = "$km km · ~$itemEta",
                                        style = typo.monoEyebrow.copy(color = palette.primary, fontSize = 9.5.sp),
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                onClick = {
                                    mapsNavigation.launchExternalNavigation(outlet.latitude, outlet.longitude, outlet.name, transportMode)
                                },
                                shape = CircleShape,
                                color = palette.primary.copy(alpha = 0.12f),
                                modifier = Modifier.height(42.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(DawaIcons.Navigation, contentDescription = null, tint = palette.primary, modifier = Modifier.size(15.dp))
                                    Text(
                                        text = "Directions",
                                        style = typo.caption.copy(color = palette.primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (repository != null) {
                                    EditorialIconActionButton(
                                        icon = DawaIcons.RefreshCw,
                                        contentDescription = "Log refill at ${outlet.name}",
                                        onClick = { refillDialogOutlet = outlet },
                                        size = 42.dp,
                                        iconSize = 17.dp,
                                        containerColor = Color(0xFF0D9488).copy(alpha = 0.12f),
                                        contentColor = Color(0xFF0D9488),
                                        borderColor = Color(0xFF0D9488).copy(alpha = 0.30f),
                                    )
                                }
                                if (!outlet.phone.isNullOrBlank()) {
                                    EditorialIconActionButton(
                                        icon = DawaIcons.Phone,
                                        contentDescription = "Call ${outlet.name}",
                                        onClick = { mapsNavigation.dialPhone(outlet.phone) },
                                        size = 42.dp,
                                        iconSize = 18.dp,
                                        containerColor = palette.secondary,
                                    )
                                }
                                EditorialIconActionButton(
                                    icon = DawaIcons.CheckCircle,
                                    contentDescription = "Verify ${outlet.name}",
                                    onClick = { verifyDialogOutlet = outlet },
                                    size = 42.dp,
                                    iconSize = 18.dp,
                                    containerColor = palette.success.copy(alpha = 0.12f),
                                    contentColor = palette.success,
                                    borderColor = palette.success.copy(alpha = 0.30f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PharmacyTransportSelectorPill(
    transportMode: String,
    activeEtaText: String?,
    primaryColor: Color,
    onSelectMode: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(Color(0xFF0A101D).copy(alpha = 0.85f))
            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(
            Triple("boda_boda", "Boda", DawaIcons.Bike),
            Triple("driving", "Car", DawaIcons.Car),
            Triple("walking", "Walk", DawaIcons.Walk),
        ).forEach { (key, label, icon) ->
            val active = transportMode == key
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (active) primaryColor else Color.Transparent)
                    .clickable { onSelectMode(key) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.5.dp))
                Text(
                    text = if (active && !activeEtaText.isNullOrBlank()) "$label · $activeEtaText" else label,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun PharmacyMapStyleTogglePill(
    isSatellite: Boolean,
    onToggle: () -> Unit,
    height: Dp = 38.dp,
) {
    val palette = DawaTheme.palette
    val containerColor = if (isSatellite) Color(0xFF0D9488) else palette.secondary
    val borderColor = if (isSatellite) Color(0xFF14B8A6) else palette.border
    val contentColor = if (isSatellite) Color.White else palette.foreground
    Surface(
        onClick = onToggle,
        shape = DawaShapes.pill,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.height(height),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = DawaIcons.Layers,
                contentDescription = if (isSatellite) "Switch to Street Map" else "Switch to Satellite Imagery",
                tint = contentColor,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = if (isSatellite) "Streets" else "Satellite",
                color = contentColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

private class PharmacyMapController(
    val mapView: MapView,
) {
    var map: MapLibreMap? = null
    var styleReady: Boolean = false
    var appliedDarkStyle: Boolean? = null
    var appliedSatelliteStyle: Boolean? = null
    var fallbackToOfflineStyle: Boolean = false
    var appliedFallbackStyle: Boolean? = null
    var lastCameraKey: String = ""
}

/**
 * Single-`setStyle` MapLibre Native view matching `PharmacyRouteMap.tsx`:
 * Renders inside a 100% unobstructed docked-chrome container with zero floating overlays,
 * centering every active route symmetrically using `getCameraForLatLngBounds` capped at zoom 16.5.
 */
@Composable
private fun MapLibreRouteView(
    context: Context,
    isDark: Boolean,
    isSatellite: Boolean = false,
    userLat: Double,
    userLng: Double,
    outlets: List<NdaPharmacy>,
    selectedOutlet: NdaPharmacy?,
    route: RouteGeometryResult?,
    onSelectOutlet: (NdaPharmacy) -> Unit,
    edgePaddingDp: Int = 36,
    recenterTick: Int,
) {
    remember { MapLibre.getInstance(context) }
    val density = LocalDensity.current
    val edgePadPx = remember(density, edgePaddingDp) { with(density) { edgePaddingDp.dp.roundToPx() } }
    val ugandaGeoJson by produceState(
        initialValue = MapAssetCache.peekUgandaBoundaryJson() ?: """{"type":"FeatureCollection","features":[]}""",
        key1 = context,
    ) {
        if (MapAssetCache.peekUgandaBoundaryJson() == null) {
            value = MapAssetCache.getUgandaBoundaryJson(context)
        }
    }
    val currentOutlets by rememberUpdatedState(outlets)
    val currentOnSelect by rememberUpdatedState(onSelectOutlet)
    var layoutTick by remember { mutableIntStateOf(0) }
    var fallbackTick by remember { mutableIntStateOf(0) }

    val controller = remember {
        val mv = MapView(context).apply { onCreate(null) }
        PharmacyMapController(mv)
    }
    LaunchedEffect(controller, ugandaGeoJson) {
        if (ugandaGeoJson.length > 64) {
            controller.map?.style?.getSourceAs<GeoJsonSource>("uganda-src")?.setGeoJson(ugandaGeoJson)
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, controller) {
        var destroyed = false
        val failListener = MapView.OnDidFailLoadingMapListener {
            if (!controller.fallbackToOfflineStyle) {
                controller.fallbackToOfflineStyle = true
                controller.styleReady = false
                fallbackTick++
            }
        }
        controller.mapView.addOnDidFailLoadingMapListener(failListener)
        val observer = LifecycleEventObserver { _, event ->
            if (destroyed) return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_START -> controller.mapView.onStart()
                Lifecycle.Event.ON_RESUME -> controller.mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> controller.mapView.onPause()
                Lifecycle.Event.ON_STOP -> controller.mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> {
                    destroyed = true
                    controller.mapView.onDestroy()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            controller.mapView.removeOnDidFailLoadingMapListener(failListener)
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (!destroyed) {
                destroyed = true
                runCatching { controller.mapView.onDestroy() }
            }
        }
    }

    val routeGeoJson = remember(route) { buildRouteGeoJson(route) }
    val outletsGeoJson = remember(outlets, selectedOutlet) { buildOutletsGeoJson(outlets, selectedOutlet) }
    val userGeoJson = remember(userLat, userLng) { buildUserGeoJson(userLat, userLng) }

    AndroidView(
        factory = {
            controller.mapView.apply {
                addOnLayoutChangeListener { _, l, t, r, b, oldL, oldT, oldR, oldB ->
                    if ((r - l) != (oldR - oldL) || (b - t) != (oldB - oldT)) {
                        layoutTick++
                    }
                }
                getMapAsync { map ->
                    controller.map = map
                    map.uiSettings.isAttributionEnabled = false
                    map.uiSettings.isLogoEnabled = false
                    map.uiSettings.isCompassEnabled = false
                    map.addOnMapClickListener { latLng ->
                        val screenPt = map.projection.toScreenLocation(latLng)
                        val hits = map.queryRenderedFeatures(screenPt, "outlets-pin-layer", "outlets-selected-layer")
                        val idx = hits.firstOrNull()?.getNumberProperty("idx")?.toInt()
                        if (idx != null) {
                            currentOutlets.getOrNull(idx)?.let { currentOnSelect(it) }
                            true
                        } else {
                            false
                        }
                    }
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
        update = { mv ->
            // Read layoutTick and fallbackTick so Compose re-runs update on resize or offline fallback
            val resizeVersion = layoutTick
            val fallbackVersion = fallbackTick
            mv.getMapAsync { map ->
                fun fitRouteCentered() {
                    val viewW = mv.width
                    val viewH = mv.height
                    if (viewW <= 0 || viewH <= 0) {
                        mv.post { fitRouteCentered() }
                        return
                    }
                    val pad = edgePadPx.coerceAtMost((minOf(viewW, viewH) * 0.24f).toInt())
                    val sel = selectedOutlet
                    if (sel != null) {
                        val allPoints = buildList {
                            if (userLat.isFinite() && userLng.isFinite()) add(LatLng(userLat, userLng))
                            if (sel.latitude.isFinite() && sel.longitude.isFinite()) add(LatLng(sel.latitude, sel.longitude))
                            route?.coordinatesLngLat?.forEach { (lng, lat) ->
                                if (lng.isFinite() && lat.isFinite()) add(LatLng(lat, lng))
                            }
                        }
                        if (allPoints.isEmpty()) return
                        val minLat = allPoints.minOf { it.latitude }
                        val maxLat = allPoints.maxOf { it.latitude }
                        val minLng = allPoints.minOf { it.longitude }
                        val maxLng = allPoints.maxOf { it.longitude }
                        val boundsBuilder = LatLngBounds.Builder()
                        if ((maxLat - minLat) < 0.0008 && (maxLng - minLng) < 0.0008) {
                            val cLat = (minLat + maxLat) / 2.0
                            val cLng = (minLng + maxLng) / 2.0
                            boundsBuilder.include(LatLng(cLat - 0.0008, cLng - 0.0008))
                            boundsBuilder.include(LatLng(cLat + 0.0008, cLng + 0.0008))
                        } else {
                            allPoints.forEach { boundsBuilder.include(it) }
                        }
                        val bounds = boundsBuilder.build()
                        runCatching {
                            val rawCam = map.getCameraForLatLngBounds(bounds, intArrayOf(pad, pad, pad, pad))
                            if (rawCam != null) {
                                val clampedCam = CameraPosition.Builder(rawCam)
                                    .zoom(rawCam.zoom.coerceAtMost(16.5))
                                    .build()
                                map.animateCamera(CameraUpdateFactory.newCameraPosition(clampedCam), 550)
                            } else {
                                map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, pad), 550)
                            }
                        }.onFailure {
                            map.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(sel.latitude, sel.longitude), 13.5))
                        }
                    } else {
                        val pos = CameraPosition.Builder()
                            .target(LatLng(userLat, userLng))
                            .zoom(13.0)
                            .build()
                        map.animateCamera(CameraUpdateFactory.newCameraPosition(pos), 500)
                    }
                }

                fun syncSourcesAndCamera(style: Style) {
                    style.getSourceAs<GeoJsonSource>("route-src")?.setGeoJson(routeGeoJson)
                    style.getSourceAs<GeoJsonSource>("outlets-src")?.setGeoJson(outletsGeoJson)
                    style.getSourceAs<GeoJsonSource>("user-src")?.setGeoJson(userGeoJson)

                    val routePtCount = route?.coordinatesLngLat?.size ?: 0
                    val routeDist = route?.distanceKm ?: 0.0
                    val camKey = "${"%.4f".format(userLat)}:${"%.4f".format(userLng)}:${selectedOutlet?.latitude}:${selectedOutlet?.longitude}:$routePtCount:$routeDist:${mv.width}x${mv.height}:$resizeVersion:$recenterTick"
                    if (controller.lastCameraKey != camKey) {
                        controller.lastCameraKey = camKey
                        fitRouteCentered()
                    }
                }

                if ((controller.appliedDarkStyle != null && controller.appliedDarkStyle != isDark) ||
                    (controller.appliedSatelliteStyle != null && controller.appliedSatelliteStyle != isSatellite)
                ) {
                    controller.fallbackToOfflineStyle = false
                }
                if (controller.appliedDarkStyle != isDark ||
                    controller.appliedSatelliteStyle != isSatellite ||
                    controller.appliedFallbackStyle != controller.fallbackToOfflineStyle ||
                    !controller.styleReady ||
                    fallbackVersion < 0
                ) {
                    controller.appliedDarkStyle = isDark
                    controller.appliedSatelliteStyle = isSatellite
                    controller.appliedFallbackStyle = controller.fallbackToOfflineStyle
                    controller.styleReady = false
                    val localPmtilesPath = if (OfflineUgandaMapManager.isPackInstalled(context)) {
                        OfflineUgandaMapManager.getLocalPmtilesFile(context).absolutePath
                    } else null
                    val activeSatellite = isSatellite && !controller.fallbackToOfflineStyle
                    val useOfflineFill = controller.fallbackToOfflineStyle && localPmtilesPath.isNullOrBlank()
                    val styleBuilder = when {
                        activeSatellite ->
                            Style.Builder().fromJson(OfflineUgandaMapManager.buildSatelliteStyleJson())
                        !localPmtilesPath.isNullOrBlank() ->
                            Style.Builder().fromJson(OfflineUgandaMapManager.buildMapStyleJson(isDark, localPmtilesPath))
                        !controller.fallbackToOfflineStyle ->
                            Style.Builder().fromUri(OfflineUgandaMapManager.resolveOnlineStyleUri(isDark))
                        else ->
                            Style.Builder().fromJson(OfflineUgandaMapManager.buildMapStyleJson(isDark, null))
                    }
                    map.setStyle(styleBuilder) { style ->
                        // Offline Uganda border layer so geography is clear even without internet
                        style.addSource(GeoJsonSource("uganda-src", ugandaGeoJson))
                        if (!activeSatellite) {
                            style.addLayer(
                                FillLayer("uganda-fill", "uganda-src").withProperties(
                                    PropertyFactory.fillColor(if (isDark) "#16243B" else "#E2E8F0"),
                                    PropertyFactory.fillOpacity(if (useOfflineFill) 0.85f else 0.18f),
                                )
                            )
                        }
                        style.addLayer(
                            LineLayer("uganda-outline", "uganda-src").withProperties(
                                PropertyFactory.lineColor(if (activeSatellite) "#10B981" else if (isDark) "#38BDF8" else "#64748B"),
                                PropertyFactory.lineWidth(1.2f),
                                PropertyFactory.lineOpacity(if (activeSatellite) 0.6f else 0.45f),
                            )
                        )

                        // Route Glow + Core Line matching PharmacyRouteMap.tsx
                        style.addSource(GeoJsonSource("route-src", routeGeoJson))
                        style.addLayer(
                            LineLayer("route-glow-layer", "route-src").withProperties(
                                PropertyFactory.lineColor(if (activeSatellite) "#22D3EE" else "#0D9488"),
                                PropertyFactory.lineWidth(9f),
                                PropertyFactory.lineOpacity(if (activeSatellite) 0.70f else 0.35f),
                                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                            )
                        )
                        style.addLayer(
                            LineLayer("route-core-layer", "route-src").withProperties(
                                PropertyFactory.lineColor(if (activeSatellite) "#06B6D4" else "#0F766E"),
                                PropertyFactory.lineWidth(4.5f),
                                PropertyFactory.lineOpacity(0.95f),
                                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                            )
                        )

                        // NDA Pharmacies & Drug Shops pins
                        style.addSource(GeoJsonSource("outlets-src", outletsGeoJson))
                        style.addLayer(
                            CircleLayer("outlets-pin-layer", "outlets-src")
                                .withFilter(Expression.eq(Expression.get("selected"), Expression.literal(false)))
                                .withProperties(
                                    PropertyFactory.circleRadius(7.5f),
                                    PropertyFactory.circleColor(
                                        Expression.match(
                                            Expression.get("outletType"),
                                            Expression.literal("drug_shop"),
                                            Expression.color(android.graphics.Color.parseColor("#0284C7")),
                                            Expression.color(android.graphics.Color.parseColor("#10B981")),
                                        )
                                    ),
                                    PropertyFactory.circleStrokeWidth(2.2f),
                                    PropertyFactory.circleStrokeColor("#FFFFFF"),
                                )
                        )
                        style.addLayer(
                            CircleLayer("outlets-selected-layer", "outlets-src")
                                .withFilter(Expression.eq(Expression.get("selected"), Expression.literal(true)))
                                .withProperties(
                                    PropertyFactory.circleRadius(11f),
                                    PropertyFactory.circleColor("#0066CC"),
                                    PropertyFactory.circleStrokeWidth(3f),
                                    PropertyFactory.circleStrokeColor("#FFFFFF"),
                                )
                        )

                        // User GPS Location Halo + Beacon
                        style.addSource(GeoJsonSource("user-src", userGeoJson))
                        style.addLayer(
                            CircleLayer("user-halo-layer", "user-src").withProperties(
                                PropertyFactory.circleRadius(15f),
                                PropertyFactory.circleColor("#2E90FA"),
                                PropertyFactory.circleOpacity(0.24f),
                            )
                        )
                        style.addLayer(
                            CircleLayer("user-dot-layer", "user-src").withProperties(
                                PropertyFactory.circleRadius(7f),
                                PropertyFactory.circleColor("#0066CC"),
                                PropertyFactory.circleStrokeWidth(2.5f),
                                PropertyFactory.circleStrokeColor("#FFFFFF"),
                            )
                        )

                        controller.styleReady = true
                        syncSourcesAndCamera(style)
                    }
                } else {
                    map.style?.let { syncSourcesAndCamera(it) }
                }
            }
        },
    )
}

private fun buildRouteGeoJson(route: RouteGeometryResult?): String {
    val pts = route?.coordinatesLngLat.orEmpty()
    if (pts.size < 2) {
        return """{"type":"FeatureCollection","features":[]}"""
    }
    val coords = JSONArray()
    for ((lng, lat) in pts) {
        if (lng.isFinite() && lat.isFinite()) {
            coords.put(JSONArray().put(lng).put(lat))
        }
    }
    if (coords.length() < 2) {
        return """{"type":"FeatureCollection","features":[]}"""
    }
    val feature = JSONObject()
        .put("type", "Feature")
        .put("properties", JSONObject())
        .put("geometry", JSONObject().put("type", "LineString").put("coordinates", coords))
    return JSONObject()
        .put("type", "FeatureCollection")
        .put("features", JSONArray().put(feature))
        .toString()
}

private fun buildOutletsGeoJson(
    outlets: List<NdaPharmacy>,
    selectedOutlet: NdaPharmacy?,
): String {
    val features = JSONArray()
    outlets.forEachIndexed { idx, o ->
        if (!o.latitude.isFinite() || !o.longitude.isFinite()) return@forEachIndexed
        val isSel = selectedOutlet != null &&
            selectedOutlet.name == o.name &&
            selectedOutlet.latitude == o.latitude &&
            selectedOutlet.longitude == o.longitude
        val props = JSONObject()
            .put("idx", idx)
            .put("name", o.name)
            .put("outletType", o.outletType)
            .put("selected", isSel)
        val geom = JSONObject()
            .put("type", "Point")
            .put("coordinates", JSONArray().put(o.longitude).put(o.latitude))
        features.put(
            JSONObject()
                .put("type", "Feature")
                .put("properties", props)
                .put("geometry", geom)
        )
    }
    return JSONObject()
        .put("type", "FeatureCollection")
        .put("features", features)
        .toString()
}

private fun buildUserGeoJson(userLat: Double, userLng: Double): String {
    val features = JSONArray()
    if (userLat.isFinite() && userLng.isFinite()) {
        features.put(
            JSONObject()
                .put("type", "Feature")
                .put("properties", JSONObject().put("kind", "user"))
                .put("geometry", JSONObject().put("type", "Point").put("coordinates", JSONArray().put(userLng).put(userLat)))
        )
    }
    return JSONObject()
        .put("type", "FeatureCollection")
        .put("features", features)
        .toString()
}
