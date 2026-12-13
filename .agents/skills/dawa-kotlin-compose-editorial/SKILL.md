---
name: dawa-kotlin-compose-editorial
description: Project-tailored Jetpack Compose UI, fluid motion, and 120Hz frame-budget engineering skill for Dawa Lens Native (`android-native/`). Synthesizes Apple's WWDC Fluid Interfaces, Emil Kowalski's Design Engineering, and Google's Jetpack Compose Performance rules for Dawa Lens's Clinical Sapphire Editorial aesthetic. Activate whenever building, reviewing, styling, or optimizing Jetpack Compose screens, modifiers, animations, lazy lists, or theme tokens in Dawa Lens.
---

# Dawa Lens — Kotlin + Jetpack Compose Editorial & Fluid Motion Skill

This skill defines the exact visual, typographic, motion, and frame-budget engineering rules for Dawa Lens's pure Kotlin + Jetpack Compose Android app (`android-native/`).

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

4. **Edge-to-Edge & Single-Top Dock Navigation (`ShellComponents.kt` & `DawaAppShell.kt`)**
   - `MainActivity` runs `enableEdgeToEdge()` with `WindowCompat.getInsetsController` syncing status/navigation bar icon luminance to `isDark`.
   - `FloatingBottomDock` and `DawaGPTFloatingOrb` apply `navigationBarsPadding()` and auto-hide cleanly when `WindowInsets.isImeVisible` is true.
   - **Home Button Rule**: `navigateSingleTop(navController, "dashboard")` must call `navController.popBackStack("dashboard", inclusive = false)` and dock routes must set `saveState = false` / `restoreState = false` so tapping **Home** always opens `DashboardScreen` rather than restoring a cached sub-screen.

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
