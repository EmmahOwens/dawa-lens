package com.dawainnovation.lens.ui.navigation

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dawainnovation.lens.feature.clinical.FamilyHubScreen
import com.dawainnovation.lens.feature.clinical.InteractionsScreen
import com.dawainnovation.lens.feature.clinical.ReportScreen
import com.dawainnovation.lens.feature.clinical.TravelCompanionScreen
import com.dawainnovation.lens.feature.clinical.WellnessScreen
import com.dawainnovation.lens.feature.dashboard.DashboardScreen
import com.dawainnovation.lens.feature.dawagpt.DawaGPTViewModel
import com.dawainnovation.lens.feature.history.HistoryScreen
import com.dawainnovation.lens.feature.medications.MedVaultScreen
import com.dawainnovation.lens.feature.medications.MedicationsScreen
import com.dawainnovation.lens.feature.pharmacy.PharmacyFinderScreen
import com.dawainnovation.lens.feature.reminders.RemindersScreen
import com.dawainnovation.lens.feature.settings.SettingsScreen
import com.dawainnovation.lens.ui.theme.DawaMotion
import com.dawainnovation.lens.ui.theme.LocalIsActiveScreen
import com.dawainnovation.lens.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay

internal const val MAIN_TABS_ROUTE = "main_tabs"
internal val DOCK_TAB_ORDER = listOf("dashboard", "reminders", "history", "settings")
internal val DOCK_ROUTES = setOf("dashboard", "reminders", "history", "settings")
internal val WARM_SECONDARY_ROUTES = setOf(
    "medvault",
    "medications",
    "interactions",
    "wellness",
    "report",
    "family",
    "travel",
    "pharmacies",
)
private val HEAVY_GL_ROUTES = setOf("travel", "pharmacies")

/**
 * Per-slot [LifecycleOwner] that mirrors the parent Activity/NavHost lifecycle when active
 * and clamps down to [Lifecycle.State.CREATED] when hidden inside the warm screen pool.
 *
 * This lets cached Compose trees keep their slot tables, scroll positions, and remembered state
 * while pausing `collectAsStateWithLifecycle()` collectors and screen animations.
 */
class SlotLifecycleOwner(
    private val parentOwner: LifecycleOwner,
) : LifecycleOwner {
    private val registry = LifecycleRegistry(this)
    private var lastIsActive: Boolean = false

    override val lifecycle: Lifecycle
        get() = registry

    fun update(isActive: Boolean) {
        lastIsActive = isActive
        syncWithParent()
    }

    fun syncWithParent() {
        val current = registry.currentState
        if (current == Lifecycle.State.DESTROYED) return
        val parentState = parentOwner.lifecycle.currentState
        if (parentState == Lifecycle.State.DESTROYED) {
            registry.currentState = Lifecycle.State.DESTROYED
            return
        }
        val cap = if (lastIsActive) Lifecycle.State.RESUMED else Lifecycle.State.CREATED
        val target = minOf(parentState, cap)
        if (target == Lifecycle.State.INITIALIZED) return
        if (current != target) {
            registry.currentState = target
        }
    }

    fun destroy() {
        if (registry.currentState != Lifecycle.State.DESTROYED) {
            registry.currentState = Lifecycle.State.DESTROYED
        }
    }
}

@Composable
fun WarmScreenSlot(
    isActive: Boolean,
    content: @Composable () -> Unit,
) {
    val parentOwner = LocalLifecycleOwner.current
    val slotOwner = remember(parentOwner) { SlotLifecycleOwner(parentOwner) }

    DisposableEffect(parentOwner, slotOwner) {
        slotOwner.update(isActive)
        val observer = LifecycleEventObserver { _, _ ->
            slotOwner.syncWithParent()
        }
        parentOwner.lifecycle.addObserver(observer)
        onDispose {
            parentOwner.lifecycle.removeObserver(observer)
            slotOwner.destroy()
        }
    }

    LaunchedEffect(slotOwner, isActive) {
        slotOwner.update(isActive)
    }

    CompositionLocalProvider(
        LocalLifecycleOwner provides slotOwner,
        LocalIsActiveScreen provides isActive,
        content = content,
    )
}

@Stable
class WarmRoutePoolState(
    val isLowRam: Boolean,
    initialTab: String = "dashboard",
) {
    val maxSecondaryCapacity: Int = if (isLowRam) 1 else 4

    var visitedDockTabs by mutableStateOf(setOf(initialTab))
        private set

    // Ordered least-recently-used -> most-recently-used (tail is newest).
    var warmSecondaryLru by mutableStateOf<List<String>>(emptyList())
        private set

    fun touch(route: String) {
        when (route) {
            in DOCK_ROUTES -> {
                if (route !in visitedDockTabs) {
                    visitedDockTabs = visitedDockTabs + route
                }
                if (isLowRam && warmSecondaryLru.any { it in HEAVY_GL_ROUTES }) {
                    warmSecondaryLru = warmSecondaryLru.filterNot { it in HEAVY_GL_ROUTES }
                }
            }
            in WARM_SECONDARY_ROUTES -> {
                val next = warmSecondaryLru.filterNot {
                    it == route || (isLowRam && it in HEAVY_GL_ROUTES)
                } + route
                warmSecondaryLru = if (next.size > maxSecondaryCapacity) {
                    next.takeLast(maxSecondaryCapacity)
                } else {
                    next
                }
            }
        }
    }

    fun trimInactive(activeKey: String?) {
        val keptSecondary = if (activeKey != null && activeKey in warmSecondaryLru) {
            listOf(activeKey)
        } else {
            emptyList()
        }
        if (keptSecondary != warmSecondaryLru) {
            warmSecondaryLru = keptSecondary
        }
        val keptDock = if (activeKey != null && activeKey in DOCK_ROUTES) {
            setOf(activeKey)
        } else {
            setOf("dashboard")
        }
        if (keptDock != visitedDockTabs && visitedDockTabs.size > 1) {
            visitedDockTabs = keptDock
        }
    }

    fun resetForLogout(initialTab: String = "dashboard") {
        visitedDockTabs = setOf(initialTab)
        warmSecondaryLru = emptyList()
    }
}

@Composable
fun rememberWarmRoutePoolState(
    activeWarmKey: String?,
    initialTab: String = "dashboard",
): WarmRoutePoolState {
    val context = LocalContext.current
    val isLowRam = remember(context) {
        (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true
    }
    val poolState = remember(isLowRam) { WarmRoutePoolState(isLowRam = isLowRam, initialTab = initialTab) }
    val currentActiveKey by rememberUpdatedState(activeWarmKey)

    DisposableEffect(context, poolState) {
        val appContext = context.applicationContext
        val callbacks = object : ComponentCallbacks2 {
            @Suppress("DEPRECATION")
            override fun onTrimMemory(level: Int) {
                if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
                    poolState.trimInactive(currentActiveKey)
                }
            }

            override fun onConfigurationChanged(newConfig: Configuration) = Unit

            @Suppress("DEPRECATION")
            override fun onLowMemory() {
                poolState.trimInactive(currentActiveKey)
            }
        }
        appContext.registerComponentCallbacks(callbacks)
        onDispose { appContext.unregisterComponentCallbacks(callbacks) }
    }

    return poolState
}

@Composable
fun WarmScreensLayer(
    activeWarmKey: String?,
    poolState: WarmRoutePoolState,
    shellViewModel: AppShellViewModel,
    dawaGptViewModel: DawaGPTViewModel,
    onNavigate: (String) -> Unit,
    onBack: () -> Unit,
    onAddReminder: () -> Unit,
    onEditReminder: (String) -> Unit,
) {
    val reducedMotion = rememberReducedMotion()
    val transitionAlpha = remember { Animatable(1f) }
    var renderedWarmKey by remember { mutableStateOf(activeWarmKey) }

    LaunchedEffect(activeWarmKey, reducedMotion) {
        if (activeWarmKey != null) {
            val prevKey = renderedWarmKey
            renderedWarmKey = activeWarmKey
            poolState.touch(activeWarmKey)
            if (prevKey != null && prevKey != activeWarmKey) {
                if (reducedMotion) {
                    transitionAlpha.snapTo(1f)
                } else {
                    transitionAlpha.snapTo(0.88f)
                    transitionAlpha.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 120, easing = DawaMotion.EditorialOut),
                    )
                }
            } else {
                transitionAlpha.snapTo(1f)
            }
        } else {
            // Keep the outgoing warm screen drawn underneath while NavHost plays its enter transition.
            delay(160L)
            renderedWarmKey = null
        }
    }

    val onOpenDawaGptDashboard = remember(dawaGptViewModel) {
        { prompt: String? -> dawaGptViewModel.open("dashboard", prompt) }
    }
    val onOpenDawaGptInteractions = remember(dawaGptViewModel) {
        { prompt: String? -> dawaGptViewModel.open("interactions", prompt) }
    }
    val onOpenPharmacies = remember(onNavigate) { { onNavigate("pharmacies") } }
    val onOpenMedications = remember(onNavigate) { { onNavigate("medications") } }
    val onOpenMedVault = remember(onNavigate) { { onNavigate("medvault") } }
    val onOpenMonograph = remember(onNavigate) {
        { medName: String -> onNavigate("medicine_info/${android.net.Uri.encode(medName)}") }
    }
    val onCreateReminderWithPrefill = remember(onNavigate) {
        { medName: String, dosage: String ->
            if (medName.isBlank()) {
                onAddReminder()
            } else {
                onNavigate("add_reminder?medName=${android.net.Uri.encode(medName)}&dose=${android.net.Uri.encode(dosage)}")
            }
        }
    }

    val slotsToKeep: List<String> = remember(poolState.visitedDockTabs, poolState.warmSecondaryLru, activeWarmKey, renderedWarmKey) {
        buildList {
            for (tab in DOCK_TAB_ORDER) {
                if (tab in poolState.visitedDockTabs || tab == activeWarmKey || tab == renderedWarmKey) {
                    add(tab)
                }
            }
            for (route in poolState.warmSecondaryLru) {
                if (route !in this) add(route)
            }
            activeWarmKey?.let { key ->
                if (key in WARM_SECONDARY_ROUTES && key !in this) add(key)
            }
            renderedWarmKey?.let { key ->
                if (key in WARM_SECONDARY_ROUTES && key !in this) add(key)
            }
        }
    }

    Layout(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = transitionAlpha.value },
        content = {
            slotsToKeep.forEach { slotKey ->
                key(slotKey) {
                    Box(modifier = Modifier.layoutId(slotKey).fillMaxSize()) {
                        WarmScreenSlot(isActive = (slotKey == activeWarmKey)) {
                            when (slotKey) {
                                "dashboard" -> DashboardScreen(
                                    repository = shellViewModel.repository,
                                    alarmManager = shellViewModel.alarmManager,
                                    haptics = shellViewModel.haptics,
                                    soundManager = shellViewModel.soundManager,
                                    onNavigate = onNavigate,
                                    onOpenDawaGpt = onOpenDawaGptDashboard,
                                    onOpenPharmacies = onOpenPharmacies,
                                )
                                "reminders" -> RemindersScreen(
                                    repository = shellViewModel.repository,
                                    onAddReminder = onAddReminder,
                                    onEditReminder = onEditReminder,
                                    onOpenMedications = onOpenMedications,
                                    onOpenMedVault = onOpenMedVault,
                                )
                                "history" -> HistoryScreen(
                                    repository = shellViewModel.repository,
                                    onNavigate = onNavigate,
                                )
                                "settings" -> SettingsScreen(
                                    onNavigate = onNavigate,
                                )
                                "medications" -> MedicationsScreen(
                                    repository = shellViewModel.repository,
                                    onCreateReminder = onCreateReminderWithPrefill,
                                    onOpenMonograph = onOpenMonograph,
                                    onOpenMedVault = onOpenMedVault,
                                )
                                "medvault" -> MedVaultScreen(
                                    repository = shellViewModel.repository,
                                    onOpenPharmacies = onOpenPharmacies,
                                    onOpenMedications = onOpenMedications,
                                    onOpenMonograph = onOpenMonograph,
                                )
                                "pharmacies" -> PharmacyFinderScreen(
                                    pharmacyService = shellViewModel.pharmacyService,
                                    locationManager = shellViewModel.locationManager,
                                    mapsNavigation = shellViewModel.mapsNavigation,
                                    repository = shellViewModel.repository,
                                    onBack = onBack,
                                    screenCache = shellViewModel.screenCache,
                                )
                                "interactions" -> InteractionsScreen(
                                    repository = shellViewModel.repository,
                                    searchEngine = shellViewModel.searchEngine,
                                    apiService = shellViewModel.apiService,
                                    haptics = shellViewModel.haptics,
                                    onConsultDawaGpt = onOpenDawaGptInteractions,
                                    screenCache = shellViewModel.screenCache,
                                )
                                "family" -> FamilyHubScreen(
                                    repository = shellViewModel.repository,
                                    haptics = shellViewModel.haptics,
                                    onNavigate = onNavigate,
                                )
                                "wellness" -> WellnessScreen(
                                    repository = shellViewModel.repository,
                                    searchEngine = shellViewModel.searchEngine,
                                    apiService = shellViewModel.apiService,
                                    haptics = shellViewModel.haptics,
                                    screenCache = shellViewModel.screenCache,
                                )
                                "travel" -> TravelCompanionScreen(
                                    repository = shellViewModel.repository,
                                    apiService = shellViewModel.apiService,
                                    locationManager = shellViewModel.locationManager,
                                    haptics = shellViewModel.haptics,
                                    screenCache = shellViewModel.screenCache,
                                )
                                "report" -> ReportScreen(
                                    repository = shellViewModel.repository,
                                    searchEngine = shellViewModel.searchEngine,
                                    apiService = shellViewModel.apiService,
                                    pdfGenerator = shellViewModel.pdfGenerator,
                                    haptics = shellViewModel.haptics,
                                    screenCache = shellViewModel.screenCache,
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { measurables, constraints ->
        // Only measure and place the active warm screen so inactive cached screens cost 0 layout/draw.
        val activeMeasurable = renderedWarmKey?.let { key ->
            measurables.firstOrNull { it.layoutId == key }
        }
        val placeable = activeMeasurable?.measure(constraints)
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable?.placeRelative(0, 0)
        }
    }
}
