package com.dawainnovation.lens.core.ota

import android.content.Context
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale

/**
 * Offline-first asset store overlaying verified OTA downloads in `filesDir/ota_assets`
 * on top of the APK's bundled `assets/`.
 */
object OtaAssetStore {
    private const val OTA_DIR_NAME = "ota_assets"
    private const val PREFS_NAME = "dawa_ota_assets_v1"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun rootDir(context: Context): File =
        File(context.applicationContext.filesDir, OTA_DIR_NAME).apply { mkdirs() }

    private fun resolveTargetFile(context: Context, relativePath: String): File? {
        if (!OtaPolicy.isSafeRelativePath(relativePath)) return null
        val root = rootDir(context).canonicalFile
        val target = File(root, relativePath).canonicalFile
        val prefix = root.path + File.separator
        if (!target.path.startsWith(prefix)) return null
        return target
    }

    private fun pathHashKey(relativePath: String) = "path_sha256:$relativePath"
    private fun keyHashKey(key: String) = "key_sha256:$key"
    private fun keyVersionKey(key: String) = "key_version:$key"
    private fun keyPathKey(key: String) = "key_path:$key"
    private fun keyUpdatedKey(key: String) = "key_updated_ms:$key"

    fun hasOtaOverride(context: Context, relativePath: String): Boolean {
        val target = resolveTargetFile(context, relativePath) ?: return false
        if (!target.isFile || target.length() <= 0L) return false
        val recordedHash = prefs(context).getString(pathHashKey(relativePath), null)
        return !recordedHash.isNullOrBlank() && OtaPolicy.isValidSha256Hex(recordedHash)
    }

    fun getInstalledSha256(context: Context, key: String): String? =
        prefs(context).getString(keyHashKey(key), null)

    /**
     * Opens the verified OTA copy if present; otherwise falls back to the APK's bundled asset.
     */
    fun openAsset(context: Context, relativePath: String): InputStream {
        if (hasOtaOverride(context, relativePath)) {
            val target = resolveTargetFile(context, relativePath)
            if (target != null && target.isFile) {
                runCatching { return FileInputStream(target) }
                    .onFailure { clearCorruptOverride(context, relativePath) }
            }
        }
        return context.assets.open(relativePath)
    }

    fun readTextAsset(context: Context, relativePath: String): String =
        openAsset(context, relativePath).bufferedReader().use { it.readText() }

    fun readBytesAsset(context: Context, relativePath: String): ByteArray =
        openAsset(context, relativePath).use { it.readBytes() }

    /**
     * Removes a corrupt/unparseable OTA override so subsequent reads cleanly fall back
     * to the bundled APK asset.
     */
    fun clearCorruptOverride(context: Context, relativePath: String) {
        runCatching {
            resolveTargetFile(context, relativePath)?.let { file ->
                if (file.exists()) file.delete()
            }
        }
        val sp = prefs(context)
        val editor = sp.edit().remove(pathHashKey(relativePath))
        sp.all.forEach { (prefKey, value) ->
            if (prefKey.startsWith("key_path:") && value == relativePath) {
                val assetKey = prefKey.removePrefix("key_path:")
                editor.remove(keyHashKey(assetKey))
                editor.remove(keyVersionKey(assetKey))
                editor.remove(keyPathKey(assetKey))
                editor.remove(keyUpdatedKey(assetKey))
            }
        }
        editor.apply()
    }

    /**
     * Streams an OTA download into a `.part` staging file, verifies SHA-256 and basic JSON framing,
     * then atomically commits it into `filesDir/ota_assets/<relativePath>`.
     */
    fun stageAndCommitAsset(
        context: Context,
        descriptor: OtaAssetDescriptor,
        inputStream: InputStream,
    ): Boolean {
        if (!OtaPolicy.isSafeRelativePath(descriptor.relativePath)) return false
        if (!OtaPolicy.isValidSha256Hex(descriptor.sha256)) return false

        val target = resolveTargetFile(context, descriptor.relativePath) ?: return false
        target.parentFile?.mkdirs()
        val partFile = File(target.parentFile, "${target.name}.part")

        var totalBytes = 0L
        val maxAllowedBytes = 64L * 1024L * 1024L // Hard 64 MB safety cap per OTA asset
        val expectedSize = descriptor.sizeBytes.takeIf { it > 0L }
        if (expectedSize != null && expectedSize > maxAllowedBytes) return false
        var firstNonWsByte: Int? = null
        val digest = MessageDigest.getInstance("SHA-256")
        val isJson = descriptor.relativePath.endsWith(".json", ignoreCase = true)

        return try {
            FileOutputStream(partFile).use { out ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val read = inputStream.read(buf)
                    if (read <= 0) break
                    if (isJson && firstNonWsByte == null) {
                        for (i in 0 until read) {
                            val b = buf[i].toInt() and 0xFF
                            if (b != 0x20 && b != 0x09 && b != 0x0A && b != 0x0D &&
                                !(totalBytes == 0L && (b == 0xEF || b == 0xBB || b == 0xBF))
                            ) {
                                firstNonWsByte = b
                                break
                            }
                        }
                    }
                    digest.update(buf, 0, read)
                    out.write(buf, 0, read)
                    totalBytes += read
                    if (totalBytes > maxAllowedBytes || (expectedSize != null && totalBytes > expectedSize)) {
                        partFile.delete()
                        return false
                    }
                }
                out.fd.sync()
            }

            if (totalBytes <= 0L || (expectedSize != null && totalBytes != expectedSize)) {
                partFile.delete()
                return false
            }

            if (isJson && firstNonWsByte != '{'.code && firstNonWsByte != '['.code) {
                partFile.delete()
                return false
            }

            val computedHex = digest.digest().joinToString("") { "%02x".format(Locale.US, it) }
            if (!computedHex.equals(descriptor.sha256.trim(), ignoreCase = true)) {
                partFile.delete()
                return false
            }

            val renamed = partFile.renameTo(target)
            if (!renamed) {
                if (target.exists()) target.delete()
                if (!partFile.renameTo(target)) {
                    partFile.copyTo(target, overwrite = true)
                    partFile.delete()
                }
            }

            prefs(context).edit()
                .putString(pathHashKey(descriptor.relativePath), computedHex)
                .putString(keyHashKey(descriptor.key), computedHex)
                .putString(keyVersionKey(descriptor.key), descriptor.version)
                .putString(keyPathKey(descriptor.key), descriptor.relativePath)
                .putLong(keyUpdatedKey(descriptor.key), System.currentTimeMillis())
                .apply()

            true
        } catch (_: Exception) {
            runCatching { partFile.delete() }
            false
        }
    }
}
