package com.dawainnovation.lens.feature.pharmacy

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dawainnovation.lens.core.data.model.NdaPharmacy
import com.dawainnovation.lens.core.data.model.OutletCompactInput
import com.dawainnovation.lens.core.data.repository.ScheduleLogic
import com.dawainnovation.lens.core.search.NativeSearchEngine
import com.dawainnovation.lens.core.util.NativeLocationManager
import com.dawainnovation.lens.core.util.NativeMapsNavigationManager
import com.dawainnovation.lens.ui.components.EditorialCard
import com.dawainnovation.lens.ui.components.EditorialEyebrow
import com.dawainnovation.lens.ui.components.EditorialSegmentRail
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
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
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class PharmaciesAssetWrapper(val pharmacies: List<NdaPharmacy> = emptyList())

@Serializable
private data class DrugShopsAssetWrapper(val drugShops: List<NdaPharmacy> = emptyList())

data class RouteGeometryResult(
    val coordinatesLngLat: List<Pair<Double, Double>>,
    val distanceKm: Double,
    val durationMinutes: Int,
)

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
    @Volatile private var pharmaciesIndexed = false
    @Volatile private var drugShopsIndexed = false

    private suspend fun ensureDatasetLoaded(datasetId: Int): List<NdaPharmacy> = withContext(Dispatchers.IO) {
        if (datasetId == 0) {
            pharmaciesCache?.let { return@withContext it }
            val raw = context.assets.open("data/ndaPharmacies.json").bufferedReader().use { it.readText() }
            val list = json.decodeFromString<PharmaciesAssetWrapper>(raw).pharmacies.map {
                it.copy(outletType = "pharmacy")
            }
            pharmaciesCache = list
            val compact = list.mapIndexed { idx, o ->
                OutletCompactInput(
                    i = idx,
                    la = o.latitude,
                    lo = o.longitude,
                    r = o.isRetail,
                    d = o.district,
                    s = "${o.name}\u001f${o.address}\u001f${o.street}\u001f${o.pharmacist}\u001f${o.district}",
                )
            }
            if (searchEngine.loadOutlets(0, compact) > 0) pharmaciesIndexed = true
            list
        } else {
            drugShopsCache?.let { return@withContext it }
            val raw = context.assets.open("data/ndaDrugShops.json").bufferedReader().use { it.readText() }
            val list = json.decodeFromString<DrugShopsAssetWrapper>(raw).drugShops.map {
                it.copy(outletType = "drug_shop")
            }
            drugShopsCache = list
            val compact = list.mapIndexed { idx, o ->
                OutletCompactInput(
                    i = idx,
                    la = o.latitude,
                    lo = o.longitude,
                    r = o.isRetail,
                    d = o.district,
                    s = "${o.name}\u001f${o.district}\u001f${o.address}\u001f${o.region}",
                )
            }
            if (searchEngine.loadOutlets(1, compact) > 0) drugShopsIndexed = true
            list
        }
    }

    suspend fun searchNearby(
        datasetId: Int,
        userLat: Double,
        userLng: Double,
        query: String = "",
        radiusKm: Double = 30.0,
        limit: Int = 40,
    ): List<NdaPharmacy> {
        val list = ensureDatasetLoaded(datasetId)
        val hits = searchEngine.queryOutlets(
            datasetId = datasetId,
            userLat = userLat,
            userLng = userLng,
            radiusKm = radiusKm,
            query = query.trim(),
            limit = limit,
            ignoreRadius = query.isNotBlank(),
        )
        if (hits.isNotEmpty()) {
            return hits.mapNotNull { h ->
                list.getOrNull(h.i)?.copy(distanceKm = h.d)
            }
        }
        // Fallback widen if user is outside 30km radius
        val topHits = searchEngine.queryOutlets(
            datasetId = datasetId,
            userLat = userLat,
            userLng = userLng,
            query = query.trim(),
            limit = limit,
            ignoreRadius = true,
        )
        return topHits.mapNotNull { h -> list.getOrNull(h.i)?.copy(distanceKm = h.d) }
    }

    suspend fun fetchRoute(
        userLat: Double,
        userLng: Double,
        destLat: Double,
        destLng: Double,
        mode: String, // "boda_boda" | "driving" | "walking"
    ): RouteGeometryResult = withContext(Dispatchers.IO) {
        val osrmProfile = if (mode == "walking") "foot" else "driving"
        val url = "https://router.project-osrm.org/route/v1/$osrmProfile/$userLng,$userLat;$destLng,$destLat?overview=full&geometries=geojson"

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
                val km = ((distMeters / 1000.0) * 100.0).toInt() / 100.0
                val mins = when (mode) {
                    "boda_boda" -> ((durSecs * 0.72) / 60.0).toInt().coerceAtLeast(1)
                    else -> (durSecs / 60.0).toInt().coerceAtLeast(1)
                }
                RouteGeometryResult(pts, km, mins)
            }
        }.getOrNull()

        if (cloudRoute != null) return@withContext cloudRoute

        val fallbackKm = searchEngine.haversineDistanceKm(userLat, userLng, destLat, destLng)
        val speedKmh = when (mode) {
            "walking" -> 4.8
            "boda_boda" -> 34.0
            else -> 26.0
        }
        val fallbackMins = ((fallbackKm / speedKmh) * 60.0).toInt().coerceAtLeast(1)
        RouteGeometryResult(
            coordinatesLngLat = listOf(userLng to userLat, destLng to destLat),
            distanceKm = fallbackKm,
            durationMinutes = fallbackMins,
        )
    }

    suspend fun submitCommunityFeedback(
        outlet: NdaPharmacy,
        userLat: Double,
        userLng: Double,
        feedbackType: String,
    ): Boolean {
        val uid = auth.currentUser?.uid ?: return false
        return runCatching {
            val doc = mapOf(
                "id" to "fb-${System.currentTimeMillis()}",
                "pharmacyId" to outlet.id.ifBlank { outlet.premiseNo },
                "pharmacyName" to outlet.name,
                "currentLat" to userLat,
                "currentLng" to userLng,
                "verifiedLat" to userLat,
                "verifiedLng" to userLng,
                "feedbackType" to feedbackType,
                "userId" to uid,
                "submittedAt" to ScheduleLogic.nowIso(),
                "synced" to true,
            )
            firestore.collection("pharmacy_feedback").add(doc).await()
            true
        }.getOrDefault(false)
    }
}

private const val OSM_RASTER_STYLE_JSON = """
{
  "version": 8,
  "sources": {
    "osm": {
      "type": "raster",
      "tiles": ["https://tile.openstreetmap.org/{z}/{x}/{y}.png"],
      "tileSize": 256,
      "attribution": "© OpenStreetMap contributors"
    }
  },
  "layers": [
    {
      "id": "osm-layer",
      "type": "raster",
      "source": "osm",
      "minzoom": 0,
      "maxzoom": 19
    }
  ]
}
"""

@Composable
fun PharmacyFinderScreen(
    pharmacyService: NdaPharmacyService,
    locationManager: NativeLocationManager,
    mapsNavigation: NativeMapsNavigationManager,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val scope = rememberCoroutineScope()

    // Default Kampala coordinates (0.3476, 32.5825) matching DEFAULT_KAMPALA_COORDS
    var userLat by remember { mutableDoubleStateOf(0.3476) }
    var userLng by remember { mutableDoubleStateOf(32.5825) }
    var outletTab by remember { mutableStateOf(0) } // 0 = NDA Pharmacies, 1 = Drug Shops
    var transportMode by remember { mutableStateOf("boda_boda") }
    var searchQuery by remember { mutableStateOf("") }
    var outlets by remember { mutableStateOf<List<NdaPharmacy>>(emptyList()) }
    var selectedOutlet by remember { mutableStateOf<NdaPharmacy?>(null) }
    var activeRoute by remember { mutableStateOf<RouteGeometryResult?>(null) }
    var loading by remember { mutableStateOf(true) }
    var verifyDialogOutlet by remember { mutableStateOf<NdaPharmacy?>(null) }
    var feedbackToast by remember { mutableStateOf<String?>(null) }

    val locPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) {
            scope.launch {
                locationManager.getCurrentLocation()?.let { fix ->
                    userLat = fix.latitude
                    userLng = fix.longitude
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
            }
        } else {
            locPermLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }

    LaunchedEffect(outletTab, userLat, userLng, searchQuery) {
        loading = true
        val results = pharmacyService.searchNearby(
            datasetId = outletTab,
            userLat = userLat,
            userLng = userLng,
            query = searchQuery,
        )
        outlets = results
        selectedOutlet = results.firstOrNull()
        loading = false
    }

    LaunchedEffect(selectedOutlet, transportMode, userLat, userLng) {
        val sel = selectedOutlet ?: run {
            activeRoute = null
            return@LaunchedEffect
        }
        activeRoute = pharmacyService.fetchRoute(userLat, userLng, sel.latitude, sel.longitude, transportMode)
    }

    if (verifyDialogOutlet != null) {
        val target = verifyDialogOutlet!!
        AlertDialog(
            onDismissRequest = { verifyDialogOutlet = null },
            title = { Text("Verify ${target.name}") },
            text = { Text("Submit ground-truth verification to the NDA community directory?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            val ok = pharmacyService.submitCommunityFeedback(target, userLat, userLng, "confirm_location")
                            feedbackToast = if (ok) "Verification recorded — webale nnyo!" else "Sign in to submit verification."
                            verifyDialogOutlet = null
                        }
                    }
                ) { Text("Confirm Location") }
            },
            dismissButton = {
                TextButton(onClick = { verifyDialogOutlet = null }) { Text("Cancel") }
            },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable(onClick = onBack)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        EditorialEyebrow(label = "Uganda NDA Registry", dotColor = Color(0xFF059669))
                        Text("Pharmacy & Drug Shop Locator", style = typo.displaySmall)
                    }
                }
                IconButton(
                    onClick = {
                        scope.launch {
                            locationManager.getCurrentLocation()?.let { fix ->
                                userLat = fix.latitude
                                userLng = fix.longitude
                            }
                        }
                    }
                ) {
                    Icon(Icons.Default.MyLocation, contentDescription = "Center GPS", tint = palette.primary)
                }
            }
        }

        if (feedbackToast != null) {
            item {
                Text(feedbackToast!!, style = typo.caption.copy(color = palette.success))
            }
        }

        item {
            EditorialSegmentRail(
                options = listOf("NDA Pharmacies", "Licensed Drug Shops"),
                selectedIndex = outletTab,
                onSelect = { outletTab = it },
            )
        }

        // MapLibre Native Android SDK Map Canvas + Transport Mode Overlay
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(265.dp)
                    .clip(RoundedCornerShape(24.dp))
            ) {
                MapLibreRouteView(
                    context = context,
                    userLat = userLat,
                    userLng = userLng,
                    outlets = outlets.take(25),
                    selectedOutlet = selectedOutlet,
                    route = activeRoute,
                )

                // Floating Transport Mode Selector (Boda Boda / Drive / Walk)
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(10.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        Triple("boda_boda", "Boda", Icons.AutoMirrored.Filled.DirectionsBike),
                        Triple("driving", "Drive", Icons.Default.DirectionsCar),
                        Triple("walking", "Walk", Icons.AutoMirrored.Filled.DirectionsWalk),
                    ).forEach { (key, label, icon) ->
                        val active = transportMode == key
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) palette.primary else Color.Transparent)
                                .clickable { transportMode = key }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Text(label, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }

        if (activeRoute != null && selectedOutlet != null) {
            item {
                val r = activeRoute!!
                val sel = selectedOutlet!!
                EditorialCard(borderColor = palette.primary.copy(alpha = 0.35f), contentPadding = PaddingValues(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sel.name, style = typo.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp))
                            Text(
                                text = "${r.distanceKm} km · ~${r.durationMinutes} min (${transportMode.replace('_', ' ')}) · ${sel.district}",
                                style = typo.caption.copy(color = palette.primary),
                            )
                        }
                        Surface(
                            modifier = Modifier.clickable {
                                mapsNavigation.launchExternalNavigation(sel.latitude, sel.longitude, sel.name, transportMode)
                            },
                            shape = CircleShape,
                            color = palette.primary,
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Navigation, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Go", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search name, street, pharmacist, or district...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = DawaShapes.pill,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (loading) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text("Indexing NDA licensed outlets via Rust engine...", style = typo.caption)
                }
            }
        } else {
            items(outlets, key = { it.id.ifBlank { it.premiseNo + it.name } }) { outlet ->
                val isSelected = selectedOutlet?.name == outlet.name && selectedOutlet?.latitude == outlet.latitude
                EditorialCard(
                    onClick = { selectedOutlet = outlet },
                    borderColor = if (isSelected) palette.primary else palette.border,
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(outlet.name, style = typo.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp))
                                Text(
                                    text = listOf(outlet.street, outlet.address, outlet.district).filter { it.isNotBlank() }.distinct().joinToString(", "),
                                    style = typo.caption.copy(color = palette.mutedForeground),
                                )
                            }
                            outlet.distanceKm?.let { km ->
                                Surface(shape = CircleShape, color = palette.secondary) {
                                    Text(
                                        text = "${km} km",
                                        style = typo.monoEyebrow.copy(color = palette.primary, fontSize = 10.sp),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                modifier = Modifier.clickable {
                                    mapsNavigation.launchExternalNavigation(outlet.latitude, outlet.longitude, outlet.name, transportMode)
                                },
                                shape = CircleShape,
                                color = palette.primary.copy(alpha = 0.12f),
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Navigation, contentDescription = null, tint = palette.primary, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Directions", style = typo.caption.copy(color = palette.primary, fontWeight = FontWeight.Medium))
                                }
                            }
                            if (!outlet.phone.isNullOrBlank()) {
                                Surface(
                                    modifier = Modifier.clickable { mapsNavigation.dialPhone(outlet.phone) },
                                    shape = CircleShape,
                                    color = palette.secondary,
                                ) {
                                    Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Call, contentDescription = null, tint = palette.foreground, modifier = Modifier.size(13.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Call", style = typo.caption)
                                    }
                                }
                            }
                            Surface(
                                modifier = Modifier.clickable { verifyDialogOutlet = outlet },
                                shape = CircleShape,
                                color = palette.success.copy(alpha = 0.12f),
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = palette.success, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Verify", style = typo.caption.copy(color = palette.success))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MapLibreRouteView(
    context: Context,
    userLat: Double,
    userLng: Double,
    outlets: List<NdaPharmacy>,
    selectedOutlet: NdaPharmacy?,
    route: RouteGeometryResult?,
) {
    remember { MapLibre.getInstance(context) }
    val mapView = remember { MapView(context).apply { onCreate(null) } }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    AndroidView(
        factory = { mapView },
        modifier = Modifier.fillMaxSize(),
        update = { mv ->
            mv.getMapAsync { map ->
                val targetLat = selectedOutlet?.latitude ?: userLat
                val targetLng = selectedOutlet?.longitude ?: userLng
                map.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng((userLat + targetLat) / 2.0, (userLng + targetLng) / 2.0), 12.5))

                val routeCoordsJson = (route?.coordinatesLngLat ?: emptyList())
                    .joinToString(",") { "[${it.first},${it.second}]" }
                val routeGeoJson = """{"type":"Feature","geometry":{"type":"LineString","coordinates":[$routeCoordsJson]}}"""

                val pointsFeatures = buildString {
                    append("""{"type":"Feature","properties":{"kind":"user"},"geometry":{"type":"Point","coordinates":[$userLng,$userLat]}}""")
                    outlets.forEach { o ->
                        append(",")
                        val kind = if (selectedOutlet?.name == o.name) "selected" else "outlet"
                        append("""{"type":"Feature","properties":{"kind":"$kind"},"geometry":{"type":"Point","coordinates":[${o.longitude},${o.latitude}]}}""")
                    }
                }
                val pointsGeoJson = """{"type":"FeatureCollection","features":[$pointsFeatures]}"""

                map.setStyle(Style.Builder().fromJson(OSM_RASTER_STYLE_JSON)) { style ->
                    style.addSource(GeoJsonSource("route-src", routeGeoJson))
                    style.addLayer(
                        LineLayer("route-layer", "route-src").withProperties(
                            PropertyFactory.lineColor("#0066CC"),
                            PropertyFactory.lineWidth(4.5f),
                        )
                    )
                    style.addSource(GeoJsonSource("pts-src", pointsGeoJson))
                    style.addLayer(
                        CircleLayer("pts-layer", "pts-src").withProperties(
                            PropertyFactory.circleRadius(6.5f),
                            PropertyFactory.circleColor("#10B981"),
                            PropertyFactory.circleStrokeWidth(2f),
                            PropertyFactory.circleStrokeColor("#FFFFFF"),
                        )
                    )
                }
            }
        },
    )
}
