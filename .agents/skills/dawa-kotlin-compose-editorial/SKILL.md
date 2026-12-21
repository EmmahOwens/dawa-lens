---
name: dawa-kotlin-compose-editorial
description: Project-tailored Jetpack Compose UI, fluid motion, and 120Hz frame-budget engineering skill for Dawa Lens Native (`android/`). Synthesizes Apple's WWDC Fluid Interfaces, Emil Kowalski's Design Engineering, and Google's Jetpack Compose Performance rules for Dawa Lens's Clinical Sapphire Editorial aesthetic. Activate whenever building, reviewing, styling, or optimizing Jetpack Compose screens, modifiers, animations, lazy lists, or theme tokens in Dawa Lens.
---

# Dawa Lens — Kotlin + Jetpack Compose Editorial & Fluid Motion Skill

This skill defines the exact visual, typographic, motion, and frame-budget engineering rules for Dawa Lens's pure Kotlin + Jetpack Compose Android app (`android/`).

---

## 1. Visual, Surface & Editorial System Rules

1. **Palette & Adaptive Mood Hierarchy (`DawaColors.kt` & `DawaTheme.kt`)**
   - Default primary: **Clinical Action Sapphire** (`#0066CC` light / `#2997FF` dark).
   - Adaptive Mood Themes (`1..5`): `Low` (Rose), `Meh` (Amber), `Okay` (Sage Teal), `Good` (Emerald), `Great` (Violet). Animate surface/accent transitions smoothly (`320ms` editorial curve) and draw animated backgrounds via `drawBehind { drawRect(color) }` when updating at frame rate.
   - Jewel Spotlight Panels (`DawaJewelBrushes` & `EditorialPanelCard`): Reserve `SAPPHIRE`, `TEAL`, `EMERALD`, and `INDIGO` for focal hero panels (Dashboard StatusHero, Settings Profile Spotlight, Med Vault telemetry, Reminders live schedule, History 7-day adherence, Report adherence rating, Travel boarding pass).
   - **Liquid-Glass Lens Rim & Pre-Cached Film Grain**: Apply a `180deg` `Brush.verticalGradient` lens rim (`0.36f` top -> `0.08f` mid -> `0.26f` bottom) on `EditorialPanelCard` and `FloatingBottomDock`, paired with deterministic micro-grain points cached inside `Modifier.drawWithCache` (`0.038f` alpha) to eliminate gradient banding at zero per-frame allocation cost.

2. **Three-Voice Editorial Typography & Variable Fonts (`DawaTypography.kt`)**
   - **Mandatory OpenType Variable Font Axes**: Both `R.font.inter_variable` and `R.font.jetbrains_mono` are variable `.ttf` fonts. Every `Font(...)` entry **must** declare explicit `variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))` so `Light` (`300`), `Regular` (`400`), `Medium` (`500`), `SemiBold` (`600`), and `Bold` (`700`) render identically to Web CSS instead of collapsing to `400`.
   - **Display & Body (`Inter`)**: Crisp negative tracking (`-0.02em` to `-0.035em`) on headlines; comfortable `20sp–22sp` line height on clinical guidance.
   - **Editorial Italic Accent (`Instrument Serif`)**: Use strictly for 1–3 italic emphasis words inside `EditorialSectionHeader`, `ScreenHeroImage`, or hero titles — never set multi-line paragraphs in `Instrument Serif`.
   - **Telemetry & Eyebrows (`JetBrains Mono` with `tnum`)**: Mandatory `fontFeatureSettings = "tnum"` on all countdowns, dose clocks (`08:00`), stock counts, adherence percentages, and `01 / SECTION` eyebrows so digits never jitter horizontally.

3. **Iconly Vector Pack, GFM Markdown, Loaders & Isometric Hairline Figures**
   - **Icons (`DawaIcons.kt`)**: Use `DawaIcons.*` (`react-iconly` Bold + custom rounded editorial vectors matching `src/lib/icons.tsx` 1:1). **Never** import `androidx.compose.material.icons.*` or re-add `compose-material-icons-extended` (saves ~45 MB uncompressed DEX).
   - **AI Markdown (`DawaMarkdownText.kt`)**: Render **all** AI-generated clinical output across the entire app (DawaGPT, Scan summary, Monograph sections, Interaction translations, Holistic & Meal safety, Wellness reflections, Travel advisories, Care Report assessment) through `DawaMarkdownText`.
   - **Loaders (`DawaLoaders.kt`)**: Use `BouncingPillsLoader`, `PageLoader` (`inline = true` or full skeleton), `DawaSplashScreen`, and `PremiumLoader` (3-step optical/safety diagnostic modal) so loading choreography matches the Web app 1:1.
   - **Animated Emojis (`DawaEmoji.kt`)**: Render mood selector emojis (`😔`, `😕`, `😐`, `🙂`, `🤩`) via 60fps offline `LottieMoji` and wellness/milestone badges via `RiveMoji`.
   - **Bundled Photography & Interactive Isometric Hairline Figures (`EditorialPrimitives.kt`)**: Render bundled `assets/images/...` WebPs via LRU-cached `DawaAssetImage` and `ScreenHeroImage` (zero frame-0 flicker; never use `AsyncImage` for bundled APK assets). Use `InteractiveHairlineFigure` (`CAPSULE`, `VAULT_BOTTLE`, `ALARM_BELL`, `CHRONO_DIAL`) on empty/prompt states for touch-responsive `1.25dp` isometric line art.
   - **Uiverse Clinical Micro-Interaction Primitives (`UiversePrimitives.kt` & `EditorialPrimitives.kt`)**:
     1. `HorizonThemeSwitch`: Daylight horizon sky (golden sun + solar rays + clouds) -> starry midnight cosmos (selenite moon + craters) toggle in `SettingsScreen`.
     2. `SpringDoseCheckbox`: Tactile rounded checkbox with animated `PathMeasure` stroke-dashoffset checkmark + radial emerald pulse on `DashboardScreen` and `RemindersScreen`.
     3. `ClinicalEcgPulseTrace` & `ClinicalEcgTelemetryBadge`: `1.35dp` hairline P-QRS-T waveform sweep for `FDA Clinical Intelligence` and `Vitality Trends` telemetry.
     4. `Modifier.specularGlassSheen`: `115°` diagonal specular light-sweep across `EditorialPillButton` and primary clinical CTA pills (`Analyze Trip & Dosing Drift`, `Check Holistic Safety`, `Save Reminder`).
     5. `EditorialSegmentRail`: Magnetic spring-gliding liquid-glass active indicator pill (`IntOffset` deferred to layout) across `Cabinet Safety`/`Safety Sandbox`, `Daily Journal`/`Food Log`, `Precautions`/`Signals`/`Storage`, and `Light`/`Dark`/`System`.
     6. `StackedFrostedToastOverlay` & `DawaRepository.statusToast`: 3-layer stacked frosted confirmation toast card with an animated bottom countdown hairline for `"Dose Logged"`, `"Saved to Cabinet"`, and `"Offline Sync Complete"`.

   - **Edge-to-Edge, Cold-Start Splash & Live GPU Frosty BottomNav (`MainActivity.kt`, `DawaLoaders.kt`, `ShellComponents.kt` & `DawaAppShell.kt`)**
     - `MainActivity` renders `DawaSplashScreen()` (`220dp` orbital `images/logo.webp`, dual radial pill glows, edge vignette, `"Dawa"` + `#E05C30` `"Lens"`, `"Smart Medicine Reminder"`, `0.85s` ring spinner) on cold startup matching `SplashScreen.tsx` 1:1.
     - `DawaAppShell` records the scrolling content tree into `rememberGraphicsLayer()` and passes it to `FloatingBottomDock`, which applies live 120Hz `BlurEffect` GPU backdrop blur (`API 31+`) + frosted milky glass veil + `180°` specular rim (never use M3 `Surface(shadowElevation)` on translucent docks, which casts an opaque shadow box).
     - `FloatingBottomDock` and `DawaGPTFloatingOrb` apply `navigationBarsPadding()` and auto-hide cleanly when `WindowInsets.isImeVisible` is true.
     - **Home Button Rule**: `navigateSingleTop(navController, "dashboard")` must call `navController.popBackStack("dashboard", inclusive = false)` and dock routes must set `saveState = false` / `restoreState = false` so tapping **Home** always opens `DashboardScreen` rather than restoring a cached sub-screen.
   - **Mobile Ergonomics, Maps & Chart Parity Rules**
     - **Compact Action Density**: Prefer `EditorialIconActionButton` (`40dp–44dp`, default `42dp` with `18dp` icon, circular icon-only buttons with descriptive `contentDescription`) for secondary toolbar/card actions (`Export/Import CSV`, `Preview/Share Report`, `Call/Verify Outlet`), `>= 44dp–52dp` for primary CTAs, and `EditorialFilterDropdown` / `FlowRow` instead of horizontal-scrolling chip bars (`horizontalScroll` is reserved strictly for wide code fences or photo carousels).
     - **Maps (`TravelWorldMapView` & `PharmacyFinderScreen`)**: Use online OpenFreeMap Positron vector tiles (`https://tiles.openfreemap.org/styles/positron`, OSM raster backup) for `TravelWorldMapView` with a tangent-rotated `SymbolLayer` jet sprite along the flight arc, reserving `maps/worldLand.json` strictly for offline mode. Provide full-screen map expansion (`Maximize2`/`Minimize2`) and mode-specific Ugandan transit ETAs (`boda_boda` ~30 km/h, `driving` ~20 km/h urban, `walking` ~4.8 km/h) on `PharmacyFinderScreen`.
     - **Vitality Trends (`VitalityTrendsCanvasCard`)**: Render dual Y-axes (`0%–100%` left, `1★–5★` right), dashed reference gridlines, 3 smooth cubic Bezier curves + vertical gradient area fills (`Adherence`, `Energy`, `Mood`), touch/drag snap crosshair with floating frosted tooltip, and toggleable legend pills.

---

## 2. Fluid Motion & Tactile Feedback Rules (Apple WWDC + Emil Kowalski -> Compose)

1. **Respond on Pointer-Down**
   - Interactive cards, pills, shutter rings, and dock buttons must respond on **pointer-down** (`collectIsPressedAsState()`), scaling to `0.97f` via `DawaMotion.tactileSpring()` (`Spring.DampingRatioNoBouncy`, `Stiffness = 400f`). On `EditorialPillButton`, rotate `trailingChip` by `-45f` degrees on press (`→` tilts to `↗`).
   - Pair key actions with `NativeHapticsManager`:
     - Tab / chip / toggle switch: `haptics.selection(view)`
     - Primary CTA / Scan shutter / Sync: `haptics.impact(HapticImpactStyle.MEDIUM, view)`
     - Dose taken / Reflection saved: `haptics.notify(HapticNotifyType.SUCCESS, view)`

2. **Interruptibility & Predictive Back**
   - Use **springs** for anything touch-driven or interruptible (`ModalBottomSheet`, press states, isometric `InteractiveHairlineFigure` tilt, expandable cards).
   - For route transitions, use `DawaMotion` (`CubicBezierEasing(0.22f, 1f, 0.36f, 1f)` under `240ms`, never `EaseIn`) with `android:enableOnBackInvokedCallback="true"` for Android 14/15/16 predictive back scrubbing.
   - Respect `rememberReducedMotion()` (`Settings.Global.ANIMATOR_DURATION_SCALE == 0f`).

---

## 3. 120Hz Compose Frame-Budget Rules (Google Compose Performance)

1. **Defer State Reads to Layout or Draw**
   - Never pass rapidly changing animated floats into `Modifier.alpha(alpha)` or `Modifier.scale(scale)` in Composition; always use `Modifier.graphicsLayer { alpha = ...; scaleX = ...; scaleY = ...; translationY = ...; rotationZ = ... }`.
   - Defer animated offsets to Layout with `Modifier.offset { IntOffset(xPx, yPx) }`.

2. **Lazy Layout Discipline (`LazyColumn` / `LazyRow`)**
   - Always supply **both** a stable `key` **and** `contentType` on every `item(...)` / `items(...)` block.
   - For small bounded lists (`<= 8` items inside a `verticalScroll` screen), use a plain `Column` / `Row` / `FlowRow` loop instead of nested lazy containers.

3. **Custom Drawing**
   - Cache `Brush`, `Path`, and deterministic grain `Offset` lists inside `Modifier.drawWithCache` rather than reallocating inside `onDraw`.
