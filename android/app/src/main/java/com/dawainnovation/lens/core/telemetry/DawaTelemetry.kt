package com.dawainnovation.lens.core.telemetry

import android.os.Build
import com.dawainnovation.lens.BuildConfig
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.perf.FirebasePerformance
import com.google.firebase.perf.metrics.Trace
import java.security.MessageDigest

/**
 * Centralized Firebase Crashlytics (JVM + Rust NDK) & Firebase Performance Monitoring
 * telemetry helper for Dawa Lens Native.
 *
 * Privacy guarantee: Never logs medication names, symptoms, emails, or raw PII to Crashlytics
 * or Performance Monitoring attributes. User IDs are SHA-256 hashed before attachment.
 */
object DawaTelemetry {

    fun initialize() {
        runCatching {
            val crashlytics = FirebaseCrashlytics.getInstance()
            crashlytics.isCrashlyticsCollectionEnabled = true
            crashlytics.setCustomKey("app_architecture", "kotlin_compose_native")
            crashlytics.setCustomKey("app_version_name", BuildConfig.VERSION_NAME)
            crashlytics.setCustomKey("app_version_code", BuildConfig.VERSION_CODE)
            crashlytics.setCustomKey("primary_abi", Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown")
            crashlytics.setCustomKey("oem_manufacturer", "${Build.MANUFACTURER} (${Build.BRAND})")
            crashlytics.setCustomKey("sqlcipher_encrypted", true)
        }

        runCatching {
            FirebasePerformance.getInstance().isPerformanceCollectionEnabled = true
        }
    }

    fun updateUserSession(rawUid: String?, storageMode: String) {
        runCatching {
            val crashlytics = FirebaseCrashlytics.getInstance()
            val anonId = if (!rawUid.isNullOrBlank()) sha256Short(rawUid) else "local_anonymous"
            crashlytics.setUserId(anonId)
            crashlytics.setCustomKey("storage_mode", storageMode)
        }
    }

    fun logNavigationBreadcrumb(route: String) {
        runCatching {
            val crashlytics = FirebaseCrashlytics.getInstance()
            crashlytics.setCustomKey("active_route", route)
            crashlytics.log("Navigate -> $route")
        }
    }

    fun logBreadcrumb(message: String) {
        runCatching {
            FirebaseCrashlytics.getInstance().log(message)
        }
    }

    fun recordNonFatal(contextTag: String, throwable: Throwable) {
        runCatching {
            val crashlytics = FirebaseCrashlytics.getInstance()
            crashlytics.log("NonFatal[$contextTag]: ${throwable::class.simpleName}")
            crashlytics.recordException(throwable)
        }
    }

    inline fun <T> traceSync(
        traceName: String,
        attributes: Map<String, String> = emptyMap(),
        block: (Trace?) -> T,
    ): T {
        val trace = runCatching {
            FirebasePerformance.getInstance().newTrace(traceName).apply {
                attributes.forEach { (k, v) -> putAttribute(k.take(40), v.take(100)) }
                start()
            }
        }.getOrNull()

        return try {
            block(trace)
        } catch (t: Throwable) {
            runCatching { trace?.putAttribute("status", "error") }
            throw t
        } finally {
            runCatching { trace?.stop() }
        }
    }

    suspend inline fun <T> traceSuspend(
        traceName: String,
        attributes: Map<String, String> = emptyMap(),
        crossinline block: suspend (Trace?) -> T,
    ): T {
        val trace = runCatching {
            FirebasePerformance.getInstance().newTrace(traceName).apply {
                attributes.forEach { (k, v) -> putAttribute(k.take(40), v.take(100)) }
                start()
            }
        }.getOrNull()

        return try {
            val result = block(trace)
            runCatching { trace?.putAttribute("status", "ok") }
            result
        } catch (t: Throwable) {
            runCatching { trace?.putAttribute("status", "error") }
            throw t
        } finally {
            runCatching { trace?.stop() }
        }
    }

    fun sendTestNonFatalEvent() {
        recordNonFatal(
            "diagnostics_verification",
            IllegalStateException("Dawa Lens Crashlytics Non-Fatal Verification Ping (${BuildConfig.VERSION_NAME})"),
        )
    }

    private fun sha256Short(input: String): String = runCatching {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        bytes.take(8).joinToString("") { "%02x".format(it) }
    }.getOrDefault("anon")
}
