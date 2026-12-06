---
name: dawa-kotlin-compose-editorial
description: Project-tailored Jetpack Compose UI, fluid motion, and 120Hz frame-budget engineering skill for Dawa Lens Native (`android-native/`). Synthesizes Apple's WWDC Fluid Interfaces, Emil Kowalski's Design Engineering, and Google's Jetpack Compose Performance rules for Dawa Lens's Clinical Sapphire Editorial aesthetic. Activate whenever building, reviewing, styling, or optimizing Jetpack Compose screens, modifiers, animations, lazy lists, or theme tokens in Dawa Lens.
---

# Dawa Lens — Kotlin + Jetpack Compose Editorial & Fluid Motion Skill

This skill defines the exact visual, typographic, motion, and frame-budget engineering rules for Dawa Lens's pure Kotlin + Jetpack Compose Android app (`android-native/`).

---

## 1. Visual & Editorial System Rules

1. **Palette & Adaptive Mood Hierarchy (`DawaColors.kt` & `DawaTheme.kt`)**
   - Default primary: **Clinical Action Sapphire** (`#0066CC` light / `#2E90FA` dark).
   - Adaptive Mood Themes (`1..5`): `Low` (Rose), `Meh` (Amber), `Okay` (Indigo), `Good` (Emerald), `Great` (Violet). Animate surface/accent transitions smoothly (`320ms` editorial curve) and draw animated backgrounds via `drawBehind { drawRect(color) }` when updating at frame rate.
   - Jewel Spotlight Panels (`DawaJewelBrushes`): Reserve `heroSapphire`, `tealPanel`, `emeraldPanel`, and `indigoPanel` for focal hero cards (Dashboard StatusHero, Settings Profile Spotlight, Med Vault header, Report header). Never stack multiple heavy dark jewel panels back-to-back without light parchment/card breathing room.

2. **Three-Voice Editorial Typography (`DawaTypography.kt`)**
   - **Display & Body (`Inter`)**: Crisp negative tracking (`-0.78sp` to `-1.26sp`) on headlines; comfortable `20sp–23sp` line height on clinical guidance.
   - **Editorial Italic Accent (`Instrument Serif`)**: Use strictly for 1–3 italic emphasis words inside `EditorialSectionHeader` or hero greetings — never set multi-line paragraphs in `Instrument Serif`.
   - **Telemetry & Eyebrows (`JetBrains Mono` with `tnum`)**: Mandatory `fontFeatureSettings = "tnum"` on all countdowns, dose clocks (`08:00`), stock counts, adherence percentages, and `01 · SECTION` eyebrows so digits never jitter horizontally.

3. **Edge-to-Edge & Translucent Chrome (`ShellComponents.kt`)**
   - `MainActivity` runs `enableEdgeToEdge()` with `WindowCompat.getInsetsController` syncing status/navigation bar icon luminance to `isDark`.
   - `FloatingBottomDock` and `DawaGPTFloatingOrb` must apply `navigationBarsPadding()` and auto-hide cleanly when `WindowInsets.isImeVisible` is true so the keyboard never collides with floating navigation.

---

## 2. Fluid Motion & Tactile Feedback Rules (Apple WWDC + Emil Kowalski -> Compose)

1. **Respond on Pointer-Down (`Modifier.dawaPressFeedback`)**
   - Interactive cards, pills, and dock buttons must respond on **pointer-down** (`collectIsPressedAsState()` or `Modifier.Node` pointer input), scaling to `0.97f` via a critically-damped spring (`Spring.DampingRatioNoBouncy`, `Spring.StiffnessMediumLow = 400f`) — never wait for touch-up to show visual response.
   - Pair key actions with `NativeHapticsManager`:
     - Tab / chip / toggle switch: `haptics.selection(view)`
     - Primary CTA / Scan shutter / Sync: `haptics.impact(HapticImpactStyle.MEDIUM, view)`
     - Dose taken / Alarm verified: `haptics.notify(HapticNotifyType.SUCCESS, view)`

2. **Interruptibility First**
   - Use **springs** (`spring(dampingRatio = 1.0f, stiffness = 380f)`) for anything the user touches, drags, or can reverse mid-flight (`ModalBottomSheet`, press states, expandable cards). Springs preserve velocity on interruption; fixed-duration tweens hard-cut velocity.
   - For non-interactive enter/exit transitions (route changes, banners), use Dawa Lens's strong `EaseOut` cubic-bezier (`CubicBezierEasing(0.22f, 1f, 0.36f, 1f)`) under `260ms`. **Never** use `EaseIn` on UI entrances.
   - Respect Android's system animator scale / reduced motion (`DawaMotion.isReducedMotionEnabled(context)`).

3. **Predictive Back Support**
   - Keep `android:enableOnBackInvokedCallback="true"` enabled in `AndroidManifest.xml`.
   - Use `NavHost` `enterTransition`, `exitTransition`, `popEnterTransition`, and `popExitTransition` from `DawaMotion` so Android 14/15/16 predictive back gestures scrub smoothly at 60–120Hz.

---

## 3. 120Hz Compose Frame-Budget Rules (Google Compose Performance)

1. **Defer State Reads to Layout or Draw**
   - **Never** pass rapidly changing animated floats into `Modifier.alpha(alpha)` or `Modifier.scale(scale)` in Composition. Always defer to Draw:
     ```kotlin
     Modifier.graphicsLayer {
         this.alpha = animatedAlpha
         this.scaleX = animatedScale
         this.scaleY = animatedScale
     }
     ```
   - **Never** pass animated `Dp` into `Modifier.offset(x, y)`. Defer to Layout with `Modifier.offset { IntOffset(xPx, yPx) }`.

2. **Lazy Layout Discipline (`LazyColumn` / `LazyRow`)**
   - Always supply **both** a primitive saveable `key = { it.id }` **and** `contentType = { "reminder_card" }` on every `items(...)` / `itemsIndexed(...)` block so Compose recycles slot compositions during fast scrolling.
   - For small bounded lists (`<= 8` items, e.g. 5 mood chips or 7 sound categories inside an already-scrollable screen), use a plain `Column` / `Row` loop instead of nested lazy containers.
   - Hoist `LocalContext.current`, `LocalView.current`, and `DateTimeFormatter` / `SimpleDateFormat` instances outside `items(...)` scopes.

3. **Custom Modifiers & Drawing**
   - Prefer `ModifierNodeElement` + `Modifier.Node` over legacy `Modifier.composed`.
   - Use `Modifier.drawWithCache` to cache `Brush`, `Path`, and `Paint` objects across frames (e.g., `StockRing`, `VitalityTrendsCanvasCard`) rather than reallocating inside `onDraw`.
   - Never add `@Immutable` to models wrapping `List<T>` under Strong Skipping Mode (avoids `O(N)` structural `.equals()` checks on every recomposition).
