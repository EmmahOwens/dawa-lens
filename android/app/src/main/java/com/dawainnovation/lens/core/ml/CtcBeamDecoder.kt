package com.dawainnovation.lens.core.ml

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure Kotlin CTC decoders and grayscale tensor normalizer for Dawa Lens Edge HTR.
 * Zero Android framework imports so unit tests run directly on the JVM.
 */
object CtcBeamDecoder {

    const val DEFAULT_ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789 -./+%()"

    private fun logAdd(a: Double, b: Double): Double {
        if (a == Double.NEGATIVE_INFINITY) return b
        if (b == Double.NEGATIVE_INFINITY) return a
        return if (a > b) {
            a + ln(1.0 + exp(b - a))
        } else {
            b + ln(1.0 + exp(a - b))
        }
    }

    /**
     * Greedy CTC decoder over flattened [timesteps * numClasses] logits.
     */
    fun decodeGreedy(
        logits: FloatArray,
        timesteps: Int,
        numClasses: Int,
        alphabet: String = DEFAULT_ALPHABET,
        blankIdx: Int = 0,
    ): String {
        val sb = StringBuilder()
        var prev = blankIdx
        for (t in 0 until timesteps) {
            val offset = t * numClasses
            var bestIdx = 0
            var bestVal = logits[offset]
            for (c in 1 until numClasses) {
                val v = logits[offset + c]
                if (v > bestVal) {
                    bestVal = v
                    bestIdx = c
                }
            }
            if (bestIdx != blankIdx && bestIdx != prev) {
                val charIdx = bestIdx - 1
                if (charIdx in alphabet.indices) {
                    sb.append(alphabet[charIdx])
                }
            }
            prev = bestIdx
        }
        return sb.toString().trim()
    }

    /**
     * CTC prefix beam search decoder matching `ml/src/alphabet.py` and `edgeHtrService.ts`.
     */
    fun decodePrefixBeamSearch(
        logits: FloatArray,
        timesteps: Int,
        numClasses: Int,
        alphabet: String = DEFAULT_ALPHABET,
        blankIdx: Int = 0,
        beamWidth: Int = 5,
    ): Pair<String, Double> {
        var beams: Map<String, DoubleArray> = mapOf("" to doubleArrayOf(0.0, Double.NEGATIVE_INFINITY))
        val topK = min(numClasses, max(beamWidth * 2, 10))
        val ranked = ArrayList<Pair<Int, Double>>(numClasses)

        for (t in 0 until timesteps) {
            val offset = t * numClasses
            var maxLogit = Float.NEGATIVE_INFINITY
            for (c in 0 until numClasses) {
                val v = logits[offset + c]
                if (v > maxLogit) maxLogit = v
            }
            var sumExp = 0.0
            for (c in 0 until numClasses) {
                sumExp += exp((logits[offset + c] - maxLogit).toDouble())
            }
            val logNorm = maxLogit.toDouble() + ln(sumExp)

            ranked.clear()
            for (c in 0 until numClasses) {
                ranked.add(c to (logits[offset + c].toDouble() - logNorm))
            }
            ranked.sortByDescending { it.second }
            val candidates = ranked.subList(0, topK)

            val nextBeams = HashMap<String, DoubleArray>()
            fun updateBeam(key: String, pbAdd: Double, pnbAdd: Double) {
                val cur = nextBeams[key]
                if (cur == null) {
                    nextBeams[key] = doubleArrayOf(pbAdd, pnbAdd)
                } else {
                    cur[0] = logAdd(cur[0], pbAdd)
                    cur[1] = logAdd(cur[1], pnbAdd)
                }
            }

            for ((prefix, probs) in beams) {
                val pB = probs[0]
                val pNB = probs[1]
                val pTotal = logAdd(pB, pNB)
                val lastTok = if (prefix.isNotEmpty()) {
                    prefix.substring(prefix.lastIndexOf(',') + 1).toInt()
                } else {
                    -1
                }

                for ((c, p) in candidates) {
                    if (c == blankIdx) {
                        updateBeam(prefix, pTotal + p, Double.NEGATIVE_INFINITY)
                    } else {
                        val newPrefix = if (prefix.isNotEmpty()) "$prefix,$c" else "$c"
                        if (c == lastTok) {
                            updateBeam(prefix, Double.NEGATIVE_INFINITY, pNB + p)
                            updateBeam(newPrefix, Double.NEGATIVE_INFINITY, pB + p)
                        } else {
                            updateBeam(newPrefix, Double.NEGATIVE_INFINITY, pTotal + p)
                        }
                    }
                }
            }

            beams = nextBeams.entries
                .sortedByDescending { logAdd(it.value[0], it.value[1]) }
                .take(beamWidth)
                .associate { it.key to it.value }
        }

        var bestKey = ""
        var bestLogProb = Double.NEGATIVE_INFINITY
        for ((key, probs) in beams) {
            val score = logAdd(probs[0], probs[1])
            if (score > bestLogProb) {
                bestLogProb = score
                bestKey = key
            }
        }

        if (bestKey.isEmpty()) return "" to 0.0

        val tokenIds = bestKey.split(',').mapNotNull { it.toIntOrNull() }
        val text = buildString {
            for (id in tokenIds) {
                val idx = id - 1
                if (idx in alphabet.indices) append(alphabet[idx])
            }
        }.trim()

        val rawConf = exp(bestLogProb / max(1, tokenIds.size)).coerceIn(0.0, 1.0)
        val roundedConf = (rawConf * 1000.0).roundToInt() / 1000.0
        return text to roundedConf
    }

    /**
     * Converts unsigned grayscale pixel bytes into a [targetH * targetW] FloatArray in [-1f, 1f].
     * Applies 1%–99% percentile contrast stretch, median border right-padding, and aspect-preserving resize.
     */
    fun normalizeGrayscaleToHtrTensor(
        gray: ByteArray,
        srcW: Int,
        srcH: Int,
        targetH: Int = 64,
        targetW: Int = 256,
    ): FloatArray {
        val out = FloatArray(targetH * targetW)
        val total = srcW * srcH
        if (srcW <= 0 || srcH <= 0 || gray.size < total) {
            out.fill(1.0f)
            return out
        }

        // 1. Percentile contrast stretch (1%..99%) to normalize uneven phone lighting
        val hist = IntArray(256)
        for (i in 0 until total) {
            hist[gray[i].toInt() and 0xFF]++
        }

        val loCut = (total * 0.01).toInt()
        val hiCut = kotlin.math.ceil(total * 0.99).toInt()
        var lo = 0
        var hi = 255
        var acc = 0
        for (v in 0..255) {
            acc += hist[v]
            if (acc >= loCut) {
                lo = v
                break
            }
        }
        acc = 0
        for (v in 0..255) {
            acc += hist[v]
            if (acc >= hiCut) {
                hi = v
                break
            }
        }
        val span = max(1, hi - lo).toFloat()

        // 2. Median border tone for paper-matched right padding
        val borderSamples = IntArray(srcW * 2 + srcH * 2)
        var bIdx = 0
        for (x in 0 until srcW) {
            borderSamples[bIdx++] = gray[x].toInt() and 0xFF
            borderSamples[bIdx++] = gray[(srcH - 1) * srcW + x].toInt() and 0xFF
        }
        for (y in 0 until srcH) {
            borderSamples[bIdx++] = gray[y * srcW].toInt() and 0xFF
            borderSamples[bIdx++] = gray[y * srcW + (srcW - 1)].toInt() and 0xFF
        }
        borderSamples.sort()
        val rawPad = if (borderSamples.isNotEmpty()) borderSamples[borderSamples.size / 2] else 240
        val normPad = (((rawPad - lo) * 255f) / span).coerceIn(0f, 255f)
        out.fill(normPad / 127.5f - 1.0f)

        // 3. Aspect-preserving resize with bilinear interpolation into [0..newW) x [0..targetH)
        // (preserves thin handwritten strokes far better than nearest-neighbor subsampling).
        val scale = targetH.toFloat() / srcH.toFloat()
        val newW = (srcW * scale).roundToInt().coerceIn(1, targetW)
        val xRatio = if (newW > 1) (srcW - 1).toFloat() / (newW - 1).toFloat() else 0f
        val yRatio = if (targetH > 1) (srcH - 1).toFloat() / (targetH - 1).toFloat() else 0f

        for (y in 0 until targetH) {
            val fy = y * yRatio
            val y0 = fy.toInt().coerceIn(0, srcH - 1)
            val y1 = min(srcH - 1, y0 + 1)
            val dy = fy - y0
            val dstRow = y * targetW
            val row0 = y0 * srcW
            val row1 = y1 * srcW
            for (x in 0 until newW) {
                val fx = x * xRatio
                val x0 = fx.toInt().coerceIn(0, srcW - 1)
                val x1 = min(srcW - 1, x0 + 1)
                val dx = fx - x0
                val p00 = gray[row0 + x0].toInt() and 0xFF
                val p10 = gray[row0 + x1].toInt() and 0xFF
                val p01 = gray[row1 + x0].toInt() and 0xFF
                val p11 = gray[row1 + x1].toInt() and 0xFF
                val top = p00 + (p10 - p00) * dx
                val bottom = p01 + (p11 - p01) * dx
                val raw = top + (bottom - top) * dy
                val stretched = (((raw - lo) * 255f) / span).coerceIn(0f, 255f)
                out[dstRow + x] = stretched / 127.5f - 1.0f
            }
        }

        return out
    }
}
