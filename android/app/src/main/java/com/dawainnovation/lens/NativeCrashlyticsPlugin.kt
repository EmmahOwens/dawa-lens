package com.dawainnovation.lens

import android.os.Handler
import android.os.Looper
import android.util.Log
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.CapacitorPlugin
import com.google.firebase.crashlytics.FirebaseCrashlytics

/**
 * Lightweight Capacitor bridge for Firebase Crashlytics.
 *
 * Native Kotlin/Java and Rust JNI (NDK) crashes are captured automatically by
 * the Firebase Crashlytics SDK. This plugin additionally allows the React/WebView
 * layer to record non-fatal JS exceptions, breadcrumbs, custom keys, and
 * trigger an on-demand test crash during setup verification.
 */
@CapacitorPlugin(name = "NativeCrashlytics")
class NativeCrashlyticsPlugin : Plugin() {

    private val crashlytics: FirebaseCrashlytics
        get() = FirebaseCrashlytics.getInstance()

    @PluginMethod
    fun log(call: PluginCall) {
        val message = call.getString("message")?.trim()
        if (message.isNullOrEmpty()) {
            call.reject("Missing 'message' parameter")
            return
        }
        try {
            crashlytics.log(message.take(1024))
            call.resolve()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to log message to Crashlytics", e)
            call.resolve()
        }
    }

    @PluginMethod
    fun setCustomKey(call: PluginCall) {
        val key = call.getString("key")?.trim()
        if (key.isNullOrEmpty()) {
            call.reject("Missing 'key' parameter")
            return
        }
        try {
            val rawValue = call.data.opt("value")
            when (rawValue) {
                is Boolean -> crashlytics.setCustomKey(key, rawValue)
                is Int -> crashlytics.setCustomKey(key, rawValue)
                is Long -> crashlytics.setCustomKey(key, rawValue)
                is Double -> crashlytics.setCustomKey(key, rawValue)
                is Float -> crashlytics.setCustomKey(key, rawValue)
                null -> crashlytics.setCustomKey(key, "")
                else -> crashlytics.setCustomKey(key, rawValue.toString().take(1024))
            }
            call.resolve()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to set custom key in Crashlytics", e)
            call.resolve()
        }
    }

    @PluginMethod
    fun setUserId(call: PluginCall) {
        val userId = call.getString("userId") ?: ""
        try {
            crashlytics.setUserId(userId)
            call.resolve()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to set userId in Crashlytics", e)
            call.resolve()
        }
    }

    @PluginMethod
    fun recordException(call: PluginCall) {
        val message = call.getString("message")?.take(1024) ?: "Unknown WebView error"
        val name = call.getString("name")?.take(128) ?: "JavaScriptError"
        val stack = call.getString("stack")
        val source = call.getString("source")

        try {
            if (!source.isNullOrBlank()) {
                crashlytics.setCustomKey("js_error_source", source.take(128))
            }
            if (!stack.isNullOrBlank()) {
                crashlytics.log("JS Stack ($name): ${stack.take(2048)}")
            }
            val exception = WebViewNonFatalException("$name: $message").apply {
                if (!stack.isNullOrBlank()) {
                    stackTrace = parseJsStackTrace(stack)
                }
            }
            crashlytics.recordException(exception)
            call.resolve()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to record non-fatal exception in Crashlytics", e)
            call.resolve()
        }
    }

    @PluginMethod
    fun setCrashlyticsCollectionEnabled(call: PluginCall) {
        val enabled = call.getBoolean("enabled", true) ?: true
        try {
            crashlytics.setCrashlyticsCollectionEnabled(enabled)
            call.resolve()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to toggle Crashlytics collection", e)
            call.resolve()
        }
    }

    @PluginMethod
    fun forceTestCrash(call: PluginCall) {
        val delayMs = (call.getInt("delayMs") ?: 250).coerceIn(0, 10_000).toLong()
        call.resolve()
        Handler(Looper.getMainLooper()).postDelayed({
            throw RuntimeException("Test Crash")
        }, delayMs)
    }

    private fun parseJsStackTrace(stack: String): Array<StackTraceElement> {
        val frames = stack.lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("at ") }
            .take(25)
            .mapNotNull { line ->
                // Matches "at fnName (file:line:col)" or "at file:line:col"
                val clean = line.removePrefix("at ").trim()
                val parenIdx = clean.lastIndexOf('(')
                val fnName: String
                val location: String
                if (parenIdx >= 0 && clean.endsWith(")")) {
                    fnName = clean.substring(0, parenIdx).trim().ifEmpty { "anonymous" }
                    location = clean.substring(parenIdx + 1, clean.length - 1)
                } else {
                    fnName = "anonymous"
                    location = clean
                }
                val parts = location.split(":")
                val lineNumber = parts.getOrNull(parts.size - 2)?.toIntOrNull() ?: -1
                val fileName = parts.dropLast(2).joinToString(":").substringAfterLast('/').ifEmpty { "WebView" }
                StackTraceElement("WebView", fnName, fileName, lineNumber)
            }
            .toList()

        return if (frames.isNotEmpty()) frames.toTypedArray()
        else arrayOf(StackTraceElement("WebView", "unknown", "index.html", -1))
    }

    private class WebViewNonFatalException(message: String) : Exception(message)

    companion object {
        private const val TAG = "NativeCrashlytics"
    }
}

