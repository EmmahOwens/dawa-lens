---
name: dawa-android-clinical-systems
description: Project-tailored Android 14/15/16 (API 34-36) systems engineering skill for Dawa Lens Native (`android-native/`). Covers authoritative Direct-Boot medication alarms, Android 14+ Full-Screen Intent permissions (`canUseFullScreenIntent`), dynamic NotificationChannel audio chime management, OEM task-killer survival (Transsion/Infinix/Tecno/Xiaomi/Samsung), AES-256 SQLCipher WAL performance & memory zeroing, Rust JNI (`libdawa_search.so`) contracts, MapLibre offline vector maps, Render `/api/v1` parity, APK size optimization, and Capacitor-to-Kotlin OTA APK upgrades.
---

# Dawa Lens — Android Clinical Systems & Offline Architecture Skill

Use this skill whenever modifying alarms, notifications, audio chimes, background services, SQLCipher Room persistence, Rust JNI calls, MapLibre maps, Render `/api/v1` endpoints, APK packaging, or GitHub Release OTA updates in `android-native/`.

---

## 1. Authoritative Medication Alarms & Android 14/15/16 Compliance

1. **Exact Alarm Scheduling (`NativeAlarmManager.kt`)**
   - Check `alarmManager.canScheduleExactAlarms()` on API 31+.
   - When permitted, schedule medication alarms via `AlarmManager.setAlarmClock(AlarmClockInfo(triggerMs, showIntent), pendingIntent)` so Android grants Doze exemption and displays lock-screen alarm status; fallback cleanly to `setAndAllowWhileIdle(RTC_WAKEUP, ...)` if exact alarm permission was revoked.
   - Schedule only the **single next occurrence** via `NativeRecurrenceEngine.computeNextOccurrence(...)`, then atomically schedule its successor inside `AlarmReceiver` and `NativeActionReceiver`.

2. **Direct Boot & Lock-Screen Safety (`AlarmReceiver.kt`, `BootReceiver.kt`, `NativeRecurrenceStore.kt`)**
   - Mirror minimal non-PII recurrence schedules into `context.createDeviceProtectedStorageContext()` (`NativeRecurrenceStore`) so `LOCKED_BOOT_COMPLETED` reschedules alarms before PIN unlock after a power outage or reboot.
   - Guard Room/SQLCipher reads inside `AlarmReceiver` behind `UserManager.isUserUnlocked`.

3. **Android 14+ Full-Screen Intent & Custom NotificationChannel Chimes**
   - On API 34+, check `notificationManager.canUseFullScreenIntent()` and pair `VISIBILITY_PRIVATE` notifications with a redacted `.setPublicVersion(...)`.
   - Encode the selected raw chime into the channel ID (`dawa_${category}_${soundRes}_v1`) and garbage-collect stale `dawa_${category}_*` channels whenever `SoundPrefsReader.ensureChannels(context)` runs.

4. **OEM Task-Killer Resilience (East African Device Landscape)**
   - Maintain the 3-layer defense for Transsion (`Tecno`, `Infinix`, `itel` XOS/HiOS), Xiaomi (`MIUI`/`HyperOS`), and Samsung: `setAlarmClock` + `AdherenceGuardianService` (`specialUse` foreground watchdog) + `MissedDoseWorker` (15m `WorkManager` safety net) + 1-tap `openAutostartSettings()`.

---

## 2. Render Backend (`/api/v1`) & Cross-Platform Firestore Parity

1. **Render API Endpoints (`DawaApiService.kt`, base `https://dawa-lens.onrender.com/api/v1/`)**
   - Warm Render free-tier instances non-blockingly on repository startup via `GET /api/health`.
   - **Optical Pill & Label Scan (`POST vision/pill-id`)**: Downscale JPEG to max `800px` @ `75%` quality and strip any `data:image/jpeg;base64,` prefix (send raw Base64 in `PillIdRequest.image`), with **1 automatic retry** on transient `IOException` / HTTP `408` / `5xx` cold-start timeouts, plus instant offline fallback via ML Kit OCR + Rust JNI fuzzy drug matching.
   - **FDA & RxNorm Intelligence**: Use `GET fda/drug-profile` (passing active patient `age`, `gender`, `conditions`, `allergies`), `POST fda/check-safety` for multi-drug cabinet watchdogs, and NLM RxNav (`approximateTerm.json`, `spellsuggest.json`, `interaction/list.json`) when online, falling back to Rust JNI offline.
   - **Clinical AI Endpoints**: Wire `POST ai/holistic-safety`, `POST ai/wellness-insight`, `POST ai/emotion-reflection`, `POST ai/meal-check`, `POST ai/nutritional-guidance`, `POST ai/travel`, and SSE streaming `POST ai/chat/stream` (falling back to `POST ai/chat` and offline `FoodDrugCsvEngine` / `draDatabase` rules when offline).

2. **Web <-> Kotlin Firestore Schema Compatibility (`DawaRepository.kt`)**
   - `wellnessLogs` documents must read and write the nested `data` map (`mood`, `energy`, `symptoms`, `aiReflection`, `meal`, `safety`) alongside root fields so reflections and meal logs created on Web or Android render identically on both platforms.

---

## 3. MapLibre Offline-Capable Vector Maps (`PharmacyFinderScreen.kt`, `WellnessTravelReportScreens.kt`)

- Use `org.maplibre.android:android-sdk:11.8.0` with **one** atomic `map.setStyle(Style.Builder().fromJson(styleJson)) { style -> ... }` call per map initialization and mutate data via `GeoJsonSource.setGeoJson(...)` (never call `setStyle` inside reactive `update` lambdas).
- Always attach a `LifecycleEventObserver` forwarding `onStart`/`onResume`/`onPause`/`onStop`/`onDestroy` to `MapView`.
- Bundle minified offline GeoJSON assets (`assets/maps/ugandaBoundary.json` + `nda_outlets_compact.json` for NDA Pharmacy Locator; `assets/maps/worldLand.json` for Travel Companion great-circle flight arcs) so maps render immediately even without tile network connectivity.

---

## 4. AES-256 SQLCipher, Shared Rust JNI & APK Size Discipline

1. **SQLCipher (`DawaDatabase.kt`)**: Wrap the 32-byte random passphrase with Android KeyStore `AES/GCM/NoPadding`, pass `clearPassphrase = true` to `SupportOpenHelperFactory`, keep a single WAL database instance, and index every `WHERE`/`ORDER BY` column.
2. **Rust JNI (`libdawa_search.so`)**: Keep `object NativeSearchPlugin` in package `com.dawainnovation.lens` and execute all JNI calls on `Dispatchers.Default` inside `DawaTelemetry.traceSync(...)`.
3. **APK Footprint Budget (`app/build.gradle.kts`)**:
   - Keep `packaging.jniLibs.useLegacyPackaging = true` so `.so` libraries (`libmaplibre.so`, `libsqlcipher.so`, `libmlkit_google_ocr_pipeline.so`, `librive-android.so`, `libdawa_search.so`) are deflated inside the APK rather than stored uncompressed.
   - Keep `androidResources.localeFilters += listOf("en")`, use `com.google.guava:listenablefuture:1.0` instead of full Guava, never add `compose-material-icons-extended`, and keep bundled JSON/GeoJSON assets minified.

---

## 5. Seamless Capacitor -> Kotlin Native OTA Upgrade (`NativeAppUpdater`)

- Maintain `applicationId = "com.dawainnovation.lens"`, monotonically higher `versionCode` (`>= 40`, above Capacitor's `35`) and `versionName` (`>= 2.0.0`, above Capacitor's `1.9.0`), identical release keystore, and ABI split filenames `dawa-lens-${versionName}-${abi}.apk` + `SHA256SUMS.txt` on `EmmahOwens/dawa-lens` GitHub Releases.
- Startup update checks run automatically via `AppShellViewModel` -> `StoreUpdateModal` (do not add manual updater cards in Settings), and `CapacitorUpgradeMigrator` migrates `CapacitorStorage` + `dawa_lens.db` into SQLCipher on first launch.
