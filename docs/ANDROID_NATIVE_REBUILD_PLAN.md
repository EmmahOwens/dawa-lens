# Dawa Lens — Fully Native Android (Kotlin + Jetpack Compose) Rebuild Plan

> **Goal:** Rebuild the Android application as a 100% pure native Kotlin + Jetpack Compose + Rust JNI application with zero WebView/Capacitor runtime overhead, while preserving the React/Vite Web app (`src/`), Express API gateway (`server/`), and shared Rust engine (`rust/`) under the same Firebase project (`medicine-d3ba2`).

---

## 1. Why the Current Capacitor Build Still Lags (Root-Cause Audit)

Although the current `android/` shell already offloaded several operations to Kotlin plugins and Rust JNI (`AdherenceGuardianService`, `NativeRecurrenceEngine`, `NativeSqlitePlugin`, `NativeSearchPlugin` + `libdawa_search.so`, `NativeOcrPlugin`, `NativeScanActivity`, `NativeSoundPlugin`, `NativeHapticsPlugin`, `NativePdfPlugin`), the **presentation, navigation, animations, and state orchestration still execute inside an Android `WebView` (`BridgeActivity`)**:

1. **WebView & Bridge Serialization Overhead:** Every UI state read/write and plugin invocation crosses JS ↔ JSON ↔ Capacitor Bridge ↔ Kotlin (e.g., `NativeSqlitePlugin` and `NativeSearchPlugin` serialize JSON strings back and forth across the bridge).
2. **DOM + React Reconciliation + Framer Motion on Main Thread:** Every route transition (`src/App.tsx`), sheet, and list runs DOM layout/paint + React reconciliation + Framer Motion inside Chromium instead of native Android RenderThread / Skia / Compose.
3. **Expensive CSS & SVG Compositing Effects:** Effects such as `backdrop-blur-2xl` (`AppShell.tsx`), `editorial-glass-dark`, SVG `<feGaussianBlur>` + SMIL `<animateTransform>` (`VitalityTrends2D.tsx`), and SVG `stroke-dashoffset` rings (`MedVaultPage.tsx`, `StatusHero.tsx`) are notoriously heavy on budget Android WebViews (Tecno, Infinix, Redmi/Xiaomi).
4. **WebGL Map & Canvas Animations Inside WebView:** `TravelMap.tsx` and `PharmacyRouteMap.tsx` run `maplibre-gl` WebGL inside WebView; `RiveMoji.tsx` runs `@rive-app/react-canvas` (JS/WASM canvas); `LottieMoji.tsx` prefetches Noto Lottie JSONs over HTTPS from `fonts.gstatic.com`.
5. **CameraX Bypassed by WebView `getUserMedia`:** Even though `NativeScanActivity.kt` exists, `src/pages/ScanPage.tsx` still runs WebView `navigator.mediaDevices.getUserMedia()`, copies frames onto an HTML `<canvas>`, downscales, and Base64-encodes them before sending to OCR/Vision.
6. **Duplicate Data Stores & Cold Boot:** V8 parses large bundled JSON datasets (`ndaPharmacies.json` 2.3 MB, `ndaDrugShops.json` 3.5 MB, `worldLand.json` 412 KB), while `AppContext.tsx` (3,027 lines) coordinates `firebase/firestore` JS IndexedDB cache, `localStorage`, `offlineQueue`, and `NativeSqlitePlugin` in parallel.

---

## 2. Target Native Android Architecture

| Subsystem | Current (Capacitor + WebView) | Target (100% Native Kotlin) |
| :--- | :--- | :--- |
| **UI & Styling** | React 18 + Tailwind + Radix + Framer Motion | **Jetpack Compose + Material 3 + Custom Dawa Editorial Design System** (Light/Dark + 5 Adaptive Mood Themes) |
| **Navigation** | `react-router-dom` inside WebView | **Jetpack Navigation Compose** (type-safe routes, predictive back, shared element transitions, native adaptive rail/bottom dock) |
| **Animations** | Framer Motion + `@rive-app/react-canvas` + `@lottiefiles/dotlottie-react` (CDN) | **Compose Springs/Transitions** + **Rive Android SDK** (`res/raw/animated_emoji_pack.riv`) + **Lottie Compose** (offline bundled Noto JSONs) |
| **Charts & Rings** | DOM SVG + `feGaussianBlur` (`VitalityTrends2D`, `StockRing`) | **Hardware-accelerated Compose `Canvas`** (Bezier curves, touch scrubbing, 60/120 Hz VSync-locked) |
| **Maps & Routing** | `maplibre-gl` WebGL inside WebView | **MapLibre Native Android SDK** (OpenGL/Vulkan native rendering + bundled GeoJSON + native polylines) or Google Maps Compose *(pending decision)* |
| **Camera & OCR** | WebView `<video>` + `<canvas>` + Base64 -> `NativeOcrPlugin` | **CameraX `PreviewView` (`PERFORMANCE` mode)** + direct **ML Kit Text Recognition** on `ImageProxy`/`Bitmap` (zero Base64 round-trip) |
| **Search, Interactions & Spatial Math** | JS -> Capacitor Bridge -> `NativeSearchPlugin` -> JNI -> `libdawa_search.so` | **Direct Kotlin JNI (`NativeSearchEngine`) -> `libdawa_search.so`** (shared `rust/` crate; zero Capacitor bridge) |
| **Cloud & Auth** | `firebase/auth` + `firebase/firestore` JS SDK | **Firebase Android BoM** (`firebase-auth`, `firebase-firestore` with `PersistentCacheSettings`, `firebase-messaging`, Crashlytics, Performance) + **Credential Manager** (Google Sign-In) |
| **Local DB & Headless Alarms** | `NativeSqlitePlugin` + `localStorage` + `IndexedDB` + `NativeRecurrenceStore` | **Unified SQLite / Room (`dawa_lens.db`)** shared directly with `AdherenceGuardianService`, `AlarmReceiver`, `NativeActionReceiver`, `BootReceiver`, `MissedDoseWorker` |
| **Backend API (`server/`)** | `fetch()` + `ReadableStream` in `src/services/api.ts` | **OkHttp + Retrofit + Kotlinx Serialization + `okhttp-sse`** (streaming DawaGPT + Firebase ID Token `Interceptor`) |
| **Audio, Haptics, PDF, Location** | Capacitor plugins wrapping Kotlin | **Direct Kotlin Managers** (reusing `SoundPool`, `View.performHapticFeedback`, `PdfDocument`, `FusedLocationProviderClient`) |
| **Startup & Frame Pacing** | WebView cold boot + V8 JS parse | **Baseline Profiles (`androidx.profileinstaller`) + R8 Full Mode + Coil 3 + ABI splits** |

---

## 3. Prerequisites: Actions Required From You (Firebase & Release Setup)

Before and during the rebuild, you will need to complete these external console/configuration steps:

1. **Decide Android Application ID (`applicationId`) & Register/Update in Firebase Console (`medicine-d3ba2`):**
   - `android/app/google-services.json` currently has `com.dawainnovation.lens` registered (`mobilesdk_app_id: 1:78961271210:android:bb1e8bd09301b86ed28bd3`), **but it has no Android SHA-1 OAuth client (`client_type: 1`)**.
   - **If keeping `com.dawainnovation.lens`:** Do not register a duplicate app; update the existing Android app entry in Firebase Console (`Project Settings -> Your apps`).
   - **If choosing a new package name** (e.g., `com.dawainnovation.lens.native` for side-by-side testing with the Capacitor APK): Register a new Android app in Firebase Console under project `medicine-d3ba2`.
2. **Add SHA-1 and SHA-256 Fingerprints in Firebase Console:**
   - Generate your **debug keystore** SHA-1 & SHA-256 (`~/.android/debug.keystore`) and your **release keystore** (and Google Play App Signing certificate, if using Play Store) SHA-1 & SHA-256.
   - Add all fingerprints to the Android app in Firebase Console. (Required for native **Google Sign-In**, **App Links / email verification deep linking**, and **App Check**.)
   - **Download the updated `google-services.json`** and replace the local gitignored file.
3. **Verify Firebase Authentication & Web Client ID:**
   - Confirm **Email/Password** and **Google** providers are enabled in **Firebase Console -> Authentication -> Sign-in method**.
   - Copy the **Web Client ID** (`client_type: 3`, currently `78961271210-2gpab7dn81etserqhja299sqvqcrbe42.apps.googleusercontent.com`) for Android Credential Manager Google Sign-In.
   - *(Optional)* Configure **Firebase Hosting `.well-known/assetlinks.json`** if email verification / password reset links should open directly inside the native Android app.
4. **Verify Firebase Cloud Messaging (FCM) & Observability:**
   - Ensure **Firebase Cloud Messaging API (V1)** is enabled in Google Cloud Console for `medicine-d3ba2`.
   - Enable **Firebase Crashlytics** and **Firebase Performance Monitoring** in Firebase Console.
5. **Align `firestore.rules` Schema Allowlists (Important):**
   - Today `firestore.rules` allowlists `'fcmTokens'` on `users/{userId}`, while `pushNotificationService.ts` writes `'fcmToken'` & `'fcmUpdatedAt'`, `AppContext.tsx` uses `'dateOfBirth'` & `'language'`, and `Patient` uses `'weight'` & `'bloodType'`. We should audit and deploy any missing allowlist keys in `firestore.rules` so both Web and Native Android sync cleanly without `PERMISSION_DENIED` errors.
6. **Production Release Keystore & CI Secrets:**
   - `android/app/build.gradle` currently signs `release` builds with `signingConfigs.debug`. Create a dedicated `.jks` release keystore (kept outside git) and configure GitHub Actions secrets (`ANDROID_KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`, and `GOOGLE_SERVICES_JSON`) if automating releases.

---

## 4. Step-by-Step Rebuild Plan

### Phase 0 — Repository Isolation, Architecture Lock & Web Preservation
1. **Confirm Project Layout:** Keep `src/`, `public/`, `vite.config.ts`, `firebase.json`, `server/`, and `rust/` intact for the Web/PWA version. Place the native Kotlin app either in a new clean Gradle project (e.g., `android-native/`) during parallel development or migrate `android/` once parity is reached *(confirm preference before starting)*.
2. **Decouple `rust/` Build Scripts Safely:** Keep `rust/build-wasm.sh` untouched for Web. Ensure `rust/src/lib.rs` JNI functions support the native Android package/class (`NativeSearchEngine`) cleanly while preserving `rust/build-android.sh` (`arm64-v8a`, `armeabi-v7a`, `x86_64`).
3. **Audit `firestore.rules` & Backend Contracts:** Lock the shared JSON/Firestore DTO contract between Web (`src/contexts/AppContext.tsx`), Express (`server/src/validations/*.js`), and Kotlin (`kotlinx.serialization` + Firestore models).

### Phase 1 — Native Android Project Foundation & Design System
1. **Gradle & Modular Setup:** Configure Kotlin 2.1+, AGP 8.9+, `minSdk = 24`, `compileSdk = 36`, `targetSdk = 36`, Compose BOM, Version Catalog (`libs.versions.toml`), Hilt (DI), Coroutines/Flow, Kotlinx Serialization, and Navigation Compose.
2. **Design System (`core:ui`):**
   - Port all design tokens from `src/index.css`, `tailwind.config.ts`, and `EditorialPrimitives.tsx` into Compose: Pure White (`#FFFFFF`) / Parchment (`#F5F5F7`) / Pure Black (`#000000`) / Surface Tiles (`#272729`, `#2A2A2C`, `#252527`), Action Blue (`#0066CC` / `#2997FF`), editorial typography (Grotesk display + `Instrument Serif` italic accents + `JetBrains Mono` tabular labels), and 18dp/28dp rounded surfaces.
   - Implement **Adaptive Mood Themes (Mood 1–5)** + Light/Dark/System switching + dynamic Android status/navigation bar contrast (`enableEdgeToEdge()`).
   - Build reusable Compose primitives: `EditorialEyebrow`, `EditorialSectionHeader`, `EditorialMetricStrip`, `StatusHeroCard`, `EditorialPillButton`, `PatientContextBanner`, and custom spring animation specs matching `EDITORIAL_EASE` & `prefers-reduced-motion` (`ANIMATOR_DURATION_SCALE`).
3. **Native Media & Animation Components:**
   - Bundle `animated_emoji_pack.riv` in `res/raw/` and wrap `app.rive:rive-android` into a reusable `RiveMoji` composable.
   - Bundle the 5 Noto animated emoji Lottie JSONs locally in `res/raw/` and build `LottieMoji` using `lottie-compose` (zero network fetches).
   - Bundle WebP screen hero assets (`src/assets/screens/*.webp`, `src/assets/onboarding/*.webp`, `logo.webp`, `dawa-gpt.webp`) and 10 `mixkit_*.mp3` tones in `res/drawable` / `res/raw`.

### Phase 2 — Core Infrastructure: Rust JNI, Room/SQLite, Firebase & Networking
1. **Direct Rust JNI Engine (`NativeSearchEngine`):**
   - Call `libdawa_search.so` directly on `Dispatchers.Default` (no Capacitor bridge, no `JSObject` conversion).
   - Expose typed Kotlin models for `fuzzySearch`, `checkInteractions`, `evaluateInteraction`, `isSameDrugSubstance`, `haversineDistance`, `computeAuditHash`, `loadOutlets`, `queryOutlets`, and `computeVitality`.
2. **Unified Local Database (`dawa_lens.db`):**
   - Build a unified Room / SQLite layer sharing `dawa_lens.db` (WAL mode) with existing headless receivers (`AdherenceGuardianService`, `AlarmReceiver`, `NativeActionReceiver`, `BootReceiver`, `MissedDoseWorker`), supporting both:
     - **Cloud Sync Mode:** Firestore `PersistentCacheSettings` + offline write queue + reconciliation of headless notification actions (`taken`/`skipped`/`snoozed`).
     - **Local-Only Privacy Mode:** Purely on-device persistence (with `EncryptedSharedPreferences` for sensitive prefs/tokens and optional SQLCipher encryption).
   - Pre-index `ndaPharmacies.json` (1,800+ outlets), `ndaDrugShops.json`, and `localFoodDrugInteractions.csv` from Android `assets/` on a background thread on first run / version bump.
3. **Firebase Auth & Native Credential Manager:**
   - Implement Firebase Email/Password sign-in, sign-up, password reset, email verification checks, and **Google Sign-In via Android Credential Manager** (`androidx.credentials`).
   - Automatically sync FCM token (`FirebaseMessaging.getInstance().token`) to Firestore `users/{uid}` and handle incoming FCM data notifications natively.
4. **Express API Client & SSE Streaming (`core:network`):**
   - Implement OkHttp + Retrofit client targeting `https://dawa-lens.onrender.com/api/v1` (and configurable debug `http://10.0.2.2:5000/api/v1`), with an interceptor attaching the fresh Firebase ID token (`Authorization: Bearer <token>`).
   - Implement `okhttp-sse` streaming client for `/api/v1/ai/chat/stream` so DawaGPT streams tokens smoothly at 60/120 Hz.
   - Warm `/api/health` in the background on startup when network is available.
5. **Port Native Hardware Utilities:**
   - Convert `NativeSoundPlugin` -> `NativeSoundManager` (`SoundPool`), `NativeHapticsPlugin` -> `NativeHapticsManager`, `NativeLocationPlugin` -> `NativeLocationManager` (`FusedLocationProviderClient` + `Geocoder` + `ugandaGazetteer`), `NativePdfPlugin` -> `NativePdfReportGenerator` (`PdfDocument` + `FileProvider` share sheet), and `AppUpdaterPlugin` -> `NativeAppUpdater` (with SHA-256 check).

### Phase 3 — Background Adherence Engine & Alarms (Zero-WebView Watchdog)
1. Refactor and polish the existing Kotlin adherence engine to remove any legacy WebView dependencies:
   - `AdherenceGuardianService.kt` (live countdown notification + OEM battery survival)
   - `NativeRecurrenceEngine.kt` & `NativeRecurrenceStore.kt` (next-occurrence exact computation + overlap conflict check + dynamic shift interval calculation)
   - `AlarmReceiver.kt` (custom `mixkit_*.mp3` sound channels, vibration, full-screen/heads-up actions)
   - `NativeActionReceiver.kt` (headless Take / Snooze 15m / Skip writing directly to `dawa_lens.db` + stock decrement + enqueueing Firestore sync)
   - `BootReceiver.kt` (`LOCKED_BOOT_COMPLETED` Direct Boot + Transsion/Xiaomi/HTC boot recovery)
   - `MissedDoseWorker.kt` (15-minute periodic WorkManager reconciliation)
2. Build native **Reliability Readiness & OEM Autostart Helper** (equivalent to `BatteryOptimizationGate.tsx`) in Compose.

### Phase 4 — Onboarding, Auth & Home Shell
1. **Welcome Carousel:** 8-step horizontal `HorizontalPager` with smooth parallax/fade transitions, bundled WebP art, and skip/continue controls.
2. **Auth & Email Verification Screens:** Sign-in/Sign-up toggle, 4-segment password strength meter, Forgot Password sheet, Google Sign-In button, Email Verification status screen.
3. **Onboarding Profile Screen:** Full name, native Material/wheel Date of Birth picker, biological sex selector -> calibrates clinical checks.
4. **Adaptive App Shell & Floating Bottom Dock:** Custom floating pill `BottomNav` (Home, Reminders with pending badge, elevated Scan FAB, History, Settings) that auto-hides smoothly on IME keyboard open, dialogs, and form routes (`WindowInsets.ime`), plus `NavigationRail` + optional side intelligence drawer on tablets/foldables.

### Phase 5 — Core Daily Flow: Dashboard, Reminders & History
1. **Dashboard:** Time-aware greeting, `StatusHero` (next-dose countdown + native Compose animated adherence ring), `DailyTimeline` (Take / Skip / Snooze / Undo with instant haptic & SoundPool feedback), `FamilyStatusDots`, `HealthWidgets`, `AIInsightCard` (deterministic daily quotes + `/api/v1/ai/coach`), refill warning strip, quick actions grid, and native particle `AchievementOverlay`.
2. **Reminders & Add/Edit Reminder:** Multi-slot time picker, repeat schedule (`daily`, `weekly`, `custom`, `once`), overlap conflict alert (<10m), optional MedVault stock link, instant alarm rescheduling.
3. **History:** Date-grouped `LazyColumn` with stable keys, patient/status/search filters, adherence stats, Android Storage Access Framework (SAF) CSV export & import.

### Phase 6 — Optical Pill Scanner, Results & Drug Intelligence
1. **CameraX Scanner Screen:** Upgrade `NativeScanActivity` into a Compose/CameraX screen (`PreviewView.ImplementationMode.PERFORMANCE`, tap-to-focus reticle, pinch-to-zoom, torch, flip lens, laser line `rememberInfiniteTransition`, Android Photo Picker upload).
2. **Offline + Cloud Recognition Pipeline:** Run ML Kit Text Recognition directly on captured image -> run Rust Jaro-Winkler fuzzy search & `offlineMedicationExtractor` -> race/execute `/api/v1/vision/pill-id` with compressed JPEG + OCR text -> clean offline fallback if >2.5s or disconnected.
3. **Results & Medicine Info Screens:** High/low confidence matches, FDA boxed warning badges, RxNorm/openFDA drug profile (`/api/v1/fda/drug-profile`), one-tap Add to Medications + Create Reminder.

### Phase 7 — Medications, MedVault & Uganda NDA Pharmacy Locator
1. **Medications Cabinet:** Scoped CRUD list, color themes & icon selection, search, edit sheet.
2. **MedVault:** Native Compose animated `StockRing` cards, days/doses remaining math, `RefillSheet` modal.
3. **NDA Pharmacy & Drug Shop Locator:** Query pre-indexed 1,800+ NDA pharmacies & drug shops via Rust O(N) Haversine search, native `PharmacyRouteMap` (MapLibre Native Android / Google Maps with Boda Boda / Driving / Walking OSRM routes + offline `ugandaBoundary.json` fallback + native Google Maps Intent handoff + community verification submission).

### Phase 8 — Clinical Safety, Family Hub, Wellness, Travel & Care Reports
1. **Interactions & Safety Guard:** Cabinet Check (Rust JNI drug-drug + RxNorm/openFDA + therapeutic duplication + allergy/condition check + boxed warnings), Sandbox Checker, Holistic Lifestyle & Ugandan Food-Drug Guard (`localFoodDrugInteractions.csv` + `/api/v1/ai/meal-check`).
2. **Family / CHW Hub:** Multi-dependent & client profile management, profile color palette, clinical fields (DOB/age, weight, blood type, conditions, allergies), live adherence overview, instant patient-scope switching.
3. **Wellness Hub:** Mood (`LottieMoji` 1–5 triggering live Adaptive Mood Theme), Energy (1–5), Symptoms chips, AI Emotion Reflection (`/api/v1/ai/emotion-reflection`), native Compose `Canvas` `VitalityTrends2D` 7-day chart with touch scrubbing, Nutritional Guidance & Meal Check tab, `WellnessInsightCard` (with offline `clinicalAssessmentService` fallback).
4. **Travel Companion:** Native `TravelMap` with flight arc & offline `worldLand.json`, GPS country detection, timezone drift schedule recomputation, DRA emergency/regulator lookup (100+ countries), local brand equivalents (`offlineTravelService` + `/api/v1/ai/travel`).
5. **Care Reports:** Adherence & wellness summary screen, native `PdfDocument` A4 report export + ShareSheet + PrintManager support.

### Phase 9 — DawaGPT Conversational Copilot & Agentic Actions
1. **Native DawaGPT Sheet:** Draggable `ModalBottomSheet` with smooth `imePadding()`, typewriter sample prompts, contextual suggestion chips, Markdown renderer (`Text` / `AnnotatedString` + clickable internal app links).
2. **Streaming & Safety Pipeline:** SSE token streaming (`/api/v1/ai/chat/stream`), PII stripping before request dispatch, emergency red-flag detector, luganda/swahili/english FAQ & offline deterministic fallback.
3. **Agentic Action Dispatcher:** Native equivalent of `useAIActions` supporting all 19 `AIActionType` actions (adding/updating/removing reminders, logging/undoing doses, managing meds/patients, opening pharmacy locator, navigating screens), with human-in-the-loop confirmation dialogs for destructive or clinical-risk mutations.

### Phase 10 — Settings, Parity QA, Baseline Profiles & Performance Benchmarking
1. **Settings & Diagnostics:** Theme (Light/Dark/System), Adaptive Mood Theme toggle, Language (`en` / `lg` / `sw`), Storage Mode (Local-Only vs Cloud Sync + local-to-cloud merge), Professional CHW mode, Sound Selector (10 `mixkit_*.mp3` previews + notification channel rebuild), Adherence Guardian watchdog controls, 10s Test Alarm, OEM Autostart launcher, App Updater, Clear All Data.
2. **Performance Profiling & Optimization:**
   - Generate **Baseline Profiles** (`androidx.benchmark:benchmark-macro-junit4`) covering cold startup, Dashboard scroll, MedVault scroll, Scanner launch, and DawaGPT sheet open.
   - Verify Compose compiler stability reports (zero unstable recomposition hotspots).
   - Profile on low-RAM devices (e.g., Tecno/Infinix/Xiaomi 2–4 GB RAM) with Android Studio Profiler / Perfetto to verify <500ms cold start and locked 60/90/120 Hz frame pacing.
3. **Cutover Verification:** Side-by-side feature parity sign-off against the React Web app, automated unit + Robolectric + Compose UI tests, and CI/CD workflow update (keeping Web CI untouched).
