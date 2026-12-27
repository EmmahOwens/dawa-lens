package com.dawainnovation.lens.core.ml

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import com.dawainnovation.lens.core.ota.OtaAssetStore
import com.dawainnovation.lens.core.ota.RemoteConfigStore
import com.dawainnovation.lens.core.search.NativeSearchEngine
import com.dawainnovation.lens.core.telemetry.DawaTelemetry
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

@Serializable
data class EdgeHtrMetadata(
    val alphabet: String = CtcBeamDecoder.DEFAULT_ALPHABET,
    val blank_idx: Int = 0,
    val img_height: Int = 64,
    val img_width: Int = 256,
)

data class EdgeHtrResult(
    val rawText: String,
    val resolvedText: String,
    val matchedDrug: String?,
    val matchScore: Double,
    val rxcui: String?,
    val confidence: Double,
    val latencyMs: Double,
    val parsedSchedule: ParsedScheduleHint,
)

/**
 * On-Device Handwritten Prescription Recognition Engine powered by ONNX Runtime Android.
 *
 * Runs the custom-trained `dawa_htr_int8.onnx` (MobileNetV3-Small + 2-Layer BiLSTM + CTC)
 * 100% offline, then resolves drug names through the compiled Rust JNI EMLU matcher
 * (`libdawa_search.so`) and parses East African dosing shorthand (`2x3`, `3x1`, `5/7`, `BD`, `TDS`).
 */
@Singleton
class EdgeHtrEngine @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val searchEngine: NativeSearchEngine,
    private val json: Json,
    private val remoteConfigStore: RemoteConfigStore,
) {
    private val sessionMutex = Mutex()
    @Volatile private var ortEnv: OrtEnvironment? = null
    @Volatile private var ortSession: OrtSession? = null
    @Volatile private var inputName: String = "image"
    @Volatile private var meta: EdgeHtrMetadata = EdgeHtrMetadata()

    private companion object {
        const val MODEL_ASSET_PATH = "models/dawa_htr_int8.onnx"
        const val META_ASSET_PATH = "models/dawa_htr_meta.json"
        const val EMLU_SNAP_THRESHOLD = 0.78
        val STRIP_DOSAGE_STRENGTH = Regex("""\b\d+(?:\.\d+)?\s*(?:mg|mcg|g|ml|iu)\b""", RegexOption.IGNORE_CASE)
        val STRIP_DOSAGE_AXB = Regex("""\b(?:1/2|\d+)\s*[xX*]\s*\d+\b""")
        val STRIP_DOSAGE_ABBR = Regex(
            """\b(?:x?\d{1,2}/(?:7|52|12)|OD|BD|BID|TDS|TID|QID|QDS|STAT|PRN|NOCTE|MANE)\b""",
            RegexOption.IGNORE_CASE,
        )
    }

    suspend fun invalidateSession() {
        sessionMutex.withLock {
            runCatching { ortSession?.close() }
            ortSession = null
            ortEnv = null
        }
    }

    private suspend fun ensureSession(): Pair<OrtEnvironment, OrtSession>? = withContext(Dispatchers.Default) {
        val existingEnv = ortEnv
        val existingSession = ortSession
        if (existingEnv != null && existingSession != null) {
            return@withContext existingEnv to existingSession
        }

        sessionMutex.withLock {
            val env2 = ortEnv
            val sess2 = ortSession
            if (env2 != null && sess2 != null) return@withLock env2 to sess2

            fun loadSession(useOtaOverlay: Boolean): Pair<OrtEnvironment, OrtSession> {
                runCatching {
                    val metaJson = if (useOtaOverlay) {
                        OtaAssetStore.openAsset(appContext, META_ASSET_PATH).bufferedReader().use { it.readText() }
                    } else {
                        appContext.assets.open(META_ASSET_PATH).bufferedReader().use { it.readText() }
                    }
                    meta = json.decodeFromString<EdgeHtrMetadata>(metaJson)
                }

                val modelBytes = if (useOtaOverlay) {
                    OtaAssetStore.openAsset(appContext, MODEL_ASSET_PATH).use { it.readBytes() }
                } else {
                    appContext.assets.open(MODEL_ASSET_PATH).use { it.readBytes() }
                }
                val env = OrtEnvironment.getEnvironment()
                val session = OrtSession.SessionOptions().use { opts ->
                    opts.setIntraOpNumThreads(1)
                    opts.setInterOpNumThreads(1)
                    opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
                    env.createSession(modelBytes, opts)
                }
                inputName = session.inputNames.firstOrNull() ?: "image"
                ortEnv = env
                ortSession = session
                return env to session
            }

            val hadOtaOverride = OtaAssetStore.hasOtaOverride(appContext, MODEL_ASSET_PATH) ||
                OtaAssetStore.hasOtaOverride(appContext, META_ASSET_PATH)

            runCatching {
                loadSession(useOtaOverlay = true)
            }.recoverCatching { firstErr ->
                if (!hadOtaOverride) throw firstErr
                DawaTelemetry.recordNonFatal("edge_htr_ota_fallback", firstErr)
                OtaAssetStore.clearCorruptOverride(appContext, META_ASSET_PATH)
                OtaAssetStore.clearCorruptOverride(appContext, MODEL_ASSET_PATH)
                loadSession(useOtaOverlay = false)
            }.onFailure { err ->
                DawaTelemetry.recordNonFatal("edge_htr_init", err)
            }.getOrNull()
        }
    }

    /**
     * Non-fatal background warmup so the first camera capture has minimal cold-start latency.
     */
    suspend fun preload() {
        runCatching { ensureSession() }
    }

    /**
     * Executes offline INT8 ONNX inference + Rust EMLU fuzzy snapping + East African dosage parsing.
     * Returns `null` if the ONNX runtime or model asset fails to initialize.
     */
    suspend fun recognize(bitmap: Bitmap): EdgeHtrResult? = withContext(Dispatchers.Default) {
        DawaTelemetry.traceSync("edge_htr_int8_onnx") { trace ->
            runCatching {
                val t0 = System.nanoTime()
                val (env, session) = ensureSession() ?: return@runCatching null
                val cfg = meta

                val width = bitmap.width
                val height = bitmap.height
                if (width <= 0 || height <= 0) return@runCatching null

                val argb = IntArray(width * height)
                bitmap.getPixels(argb, 0, width, 0, 0, width, height)
                val gray = ByteArray(width * height)
                for (i in argb.indices) {
                    val px = argb[i]
                    val r = (px shr 16) and 0xFF
                    val g = (px shr 8) and 0xFF
                    val b = px and 0xFF
                    gray[i] = (0.299f * r + 0.587f * g + 0.114f * b).roundToInt().coerceIn(0, 255).toByte()
                }

                val normalized = CtcBeamDecoder.normalizeGrayscaleToHtrTensor(
                    gray = gray,
                    srcW = width,
                    srcH = height,
                    targetH = cfg.img_height,
                    targetW = cfg.img_width,
                )

                val floatBuffer = ByteBuffer.allocateDirect(normalized.size * 4)
                    .order(ByteOrder.nativeOrder())
                    .asFloatBuffer()
                    .apply {
                        put(normalized)
                        rewind()
                    }

                val shape = longArrayOf(1L, 1L, cfg.img_height.toLong(), cfg.img_width.toLong())
                // Synchronize inference with invalidateSession() so OTA updates cannot close the session mid-run.
                val (rawText, confidence) = sessionMutex.withLock {
                    OnnxTensor.createTensor(env, floatBuffer, shape).use { inputTensor ->
                        session.run(mapOf(inputName to inputTensor)).use { result ->
                            val rawOutput = result[0].value
                            @Suppress("UNCHECKED_CAST")
                            val batched = rawOutput as Array<Array<FloatArray>>
                            val frameLogits = batched[0]
                            val timesteps = frameLogits.size
                            val numClasses = if (timesteps > 0) frameLogits[0].size else 0
                            val flat = FloatArray(timesteps * numClasses)
                            for (t in 0 until timesteps) {
                                System.arraycopy(frameLogits[t], 0, flat, t * numClasses, numClasses)
                            }
                            CtcBeamDecoder.decodePrefixBeamSearch(
                                logits = flat,
                                timesteps = timesteps,
                                numClasses = numClasses,
                                alphabet = cfg.alphabet,
                                blankIdx = cfg.blank_idx,
                                beamWidth = 5,
                            )
                        }
                    }
                }

                val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
                trace?.putMetric("latency_ms", elapsedMs.toLong())

                val cleaned = rawText.trim()
                val parsedSchedule = EastAfricanDosageParser.parse(cleaned)

                var matchedDrug: String? = null
                var matchScore = 0.0
                var rxcui: String? = null

                if (cleaned.length >= 3) {
                    val drugQuery = cleaned
                        .replace(STRIP_DOSAGE_STRENGTH, "")
                        .replace(STRIP_DOSAGE_AXB, "")
                        .replace(STRIP_DOSAGE_ABBR, "")
                        .trim()

                    if (drugQuery.length >= 3) {
                        val snapThreshold = remoteConfigStore.current.tunables.emluSnapThreshold
                            .takeIf { it.isFinite() }
                            ?.coerceIn(0.5, 0.99)
                            ?: EMLU_SNAP_THRESHOLD
                        val top = searchEngine.fuzzySearch(drugQuery, limit = 3).firstOrNull()
                        if (top != null && top.score >= snapThreshold) {
                            matchedDrug = top.name
                            matchScore = (top.score * 1000.0).roundToInt() / 1000.0
                            rxcui = top.rxcui
                        }
                    }
                }

                val resolvedText = if (matchedDrug != null) {
                    buildList {
                        add(matchedDrug)
                        parsedSchedule.strength?.let { add(it) }
                        parsedSchedule.shorthandCode?.let { add(it) }
                        parsedSchedule.durationDays?.let { add("$it/7") }
                    }.joinToString(" ")
                } else {
                    cleaned
                }

                EdgeHtrResult(
                    rawText = cleaned,
                    resolvedText = resolvedText,
                    matchedDrug = matchedDrug,
                    matchScore = matchScore,
                    rxcui = rxcui,
                    confidence = confidence,
                    latencyMs = (elapsedMs * 10.0).roundToInt() / 10.0,
                    parsedSchedule = parsedSchedule,
                )
            }.getOrNull()
        }
    }
}
