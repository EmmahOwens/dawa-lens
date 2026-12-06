---
name: dawa-android-clinical-systems
description: Project-tailored Android 14/15/16 (API 34-36) systems engineering skill for Dawa Lens Native (`android-native/`). Covers authoritative Direct-Boot medication alarms, Android 14+ Full-Screen Intent permissions (`canUseFullScreenIntent`), dynamic NotificationChannel audio chime management, OEM task-killer survival (Transsion/Infinix/Tecno/Xiaomi/Samsung), AES-256 SQLCipher WAL performance & memory zeroing, Rust JNI (`libdawa_search.so`) contracts, Crashlytics NDK + Firebase Performance traces, and Capacitor-to-Kotlin OTA APK upgrades.
---

# Dawa Lens — Android Clinical Systems & Offline Architecture Skill

Use this skill whenever modifying alarms, notifications, audio chimes, background services, SQLCipher Room persistence, Rust JNI calls, Firebase observability, or GitHub Release OTA updates in `android-native/`.

---

## 1. Authoritative Medication Alarms & Android 14/15/16 Compliance

1. **Exact Alarm Scheduling (`NativeAlarmManager.kt`)**
   - Check `alarmManager.canScheduleExactAlarms()` on API 31+.
   - When permitted, schedule medication alarms via `AlarmManager.setAlarmClock(AlarmClockInfo(triggerMs, showIntent), pendingIntent)` so Android grants Doze exemption and displays lock-screen alarm status; fallback cleanly to `setAndAllowWhileIdle(RTC_WAKEUP, ...)` if exact alarm permission was revoked.
   - Never schedule multi-day cascades per reminder: schedule only the **single next occurrence** via `NativeRecurrenceEngine.computeNextOccurrence(...)`, then atomically schedule its successor inside `AlarmReceiver` and `NativeActionReceiver`.

2. **Direct Boot & Lock-Screen Safety (`AlarmReceiver.kt`, `BootReceiver.kt`, `NativeRecurrenceStore.kt`)**
   - Mirror minimal non-PII recurrence schedules into `context.createDeviceProtectedStorageContext()` (`NativeRecurrenceStore`) so `LOCKED_BOOT_COMPLETED` can reschedule alarms before the user enters their PIN after a power outage or reboot.
   - Guard Room/SQLCipher reads inside `AlarmReceiver` behind `UserManager.isUserUnlocked` (credential-encrypted storage is unavailable during Direct Boot).

3. **Android 14+ Full-Screen Intent (`USE_FULL_SCREEN_INTENT`)**
   - On API 34+ (`Build.VERSION_CODES.UPSIDE_DOWN_CAKE`), check `notificationManager.canUseFullScreenIntent()` before expecting lock-screen full-screen wakeups, and expose `Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT` in Reliability Diagnostics when revoked.
   - Pair `VISIBILITY_PRIVATE` notifications with a redacted `.setPublicVersion(...)` so sensitive medication names are protected on shared lock screens while still waking the user.

4. **Dynamic Custom Notification Channel Sounds (`SoundPrefsReader.kt` & `AlarmReceiver.kt`)**
   - Android `NotificationChannel` sound URIs are **immutable once created**. Encode the selected raw resource name into the channel ID (`dawa_${category}_${soundRes}_v1`).
   - Whenever `ensureChannels(context)` runs after a sound change, **garbage-collect stale `dawa_${category}_*` channels** via `nm.notificationChannels` -> `nm.deleteNotificationChannel(old.id)` so Android's system notification settings stay clean and uncluttered.
   - Use `AudioAttributes.USAGE_ALARM` + `CONTENT_TYPE_SONIFICATION` on `medication` and `missed` channels, and `USAGE_NOTIFICATION` on `hydration`, `quotes`, `taken`, and `refill`.

5. **OEM Task-Killer Resilience (East African Device Landscape)**
   - Transsion (`Tecno`, `Infinix`, `itel` — XOS/HiOS Phone Master), Xiaomi (`MIUI`/`HyperOS`), and Samsung (`Device Care`) aggressively kill background receivers.
   - Maintain the 3-layer defense: `setAlarmClock` + `AdherenceGuardianService` (`foregroundServiceType="specialUse"` with 60s overdue watchdog) + `MissedDoseWorker` (15m `WorkManager` safety net) + 1-tap `openAutostartSettings()` deep links.

---

## 2. AES-256 SQLCipher & Offline-First Persistence (`DawaDatabase.kt`)

1. **Key Wrapping & Heap Hygiene**
   - Wrap the 32-byte random SQLCipher passphrase with a hardware-backed Android KeyStore `AES/GCM/NoPadding` 256-bit `SecretKey` (`DawaLensSqlCipherWrapKey`).
   - Pass `clearPassphrase = true` to `SupportOpenHelperFactory(passphrase, hook, true)` so raw key bytes are zeroed in memory immediately after opening the database.
   - Keep a single process-wide `DawaDatabase` singleton in `JournalMode.WRITE_AHEAD_LOGGING` (PBKDF2 key derivation is intentionally ~50–120ms; never re-open per query).

2. **Encrypted Page Scan Prevention**
   - Every column used in `WHERE` or `ORDER BY` (`userId`, `patientId`, `reminderId`, `actionTime`, `timestamp`, `enabled`) **must** be indexed via `@Entity(indices = [...])` so SQLCipher never decrypts full tables on read.

---

## 3. Shared Rust Engine Boundary (`rust/` -> `libdawa_search.so`)

- Never duplicate fuzzy drug matching, drug-drug interaction rules, Haversine distance, NDA pharmacy spatial queries, 7-day vitality math, or SHA-256 audit chain hashing in Kotlin.
- Keep `object NativeSearchPlugin` in package `com.dawainnovation.lens` so prebuilt JNI symbols (`Java_com_dawainnovation_lens_NativeSearchPlugin_*`) bind directly, and run all JNI calls on `Dispatchers.Default` wrapped in `DawaTelemetry.traceSync(...)`.

---

## 4. Seamless Capacitor -> Kotlin Native OTA Upgrade (`NativeAppUpdater`)

- Maintain `applicationId = "com.dawainnovation.lens"`, monotonically increasing `versionCode` (`>= 40`, above Capacitor's `35`) and `versionName` (`>= 2.0.0`, above Capacitor's `1.9.0`), identical signing certificate, and ABI split filenames `dawa-lens-${versionName}-${abi}.apk` + `SHA256SUMS.txt` targeting `https://api.github.com/repos/EmmahOwens/dawa-lens/releases/latest`.
- Keep `CapacitorUpgradeMigrator` active so users upgrading in-place from Capacitor `1.9.0` have their `CapacitorStorage` preferences and `dawa_lens.db` records migrated into encrypted SQLCipher automatically on first boot.
