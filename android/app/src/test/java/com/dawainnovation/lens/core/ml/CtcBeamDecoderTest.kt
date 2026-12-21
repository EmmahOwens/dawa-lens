package com.dawainnovation.lens.core.ml

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CtcBeamDecoderTest {

    @Test
    fun decodesGreedyAndPrefixBeamSearchOnSharpLogits() {
        val alphabet = CtcBeamDecoder.DEFAULT_ALPHABET
        val target = "Napa"
        val numClasses = alphabet.length + 1
        val timesteps = 12
        val logits = FloatArray(timesteps * numClasses) { -10.0f }
        for (t in 0 until timesteps) {
            logits[t * numClasses] = 5.0f // blank dominant
        }

        val positions = intArrayOf(1, 3, 6, 9)
        for (i in target.indices) {
            val tokId = alphabet.indexOf(target[i]) + 1
            val t = positions[i]
            logits[t * numClasses] = -10.0f
            logits[t * numClasses + tokId] = 8.0f
        }

        assertEquals(
            target,
            CtcBeamDecoder.decodeGreedy(logits, timesteps, numClasses, alphabet, 0),
        )
        val (decoded, conf) = CtcBeamDecoder.decodePrefixBeamSearch(
            logits, timesteps, numClasses, alphabet, 0, beamWidth = 5,
        )
        assertEquals(target, decoded)
        assertTrue("Expected confidence > 0.9, got $conf", conf > 0.9)
    }

    @Test
    fun normalizesGrayscaleBytesIntoExpectedShapeAndRange() {
        val srcW = 120
        val srcH = 40
        val gray = ByteArray(srcW * srcH) { 230.toByte() }
        // Draw dark stroke band (tests unsigned masking of values > 127)
        for (i in 400 until 600) {
            gray[i] = 20.toByte()
        }

        val tensor = CtcBeamDecoder.normalizeGrayscaleToHtrTensor(gray, srcW, srcH, 64, 256)
        assertEquals(64 * 256, tensor.size)
        var minV = Float.POSITIVE_INFINITY
        var maxV = Float.NEGATIVE_INFINITY
        for (v in tensor) {
            if (v < minV) minV = v
            if (v > maxV) maxV = v
        }
        assertTrue("Expected min >= -1.001, got $minV", minV >= -1.001f)
        assertTrue("Expected max <= 1.001, got $maxV", maxV <= 1.001f)
        assertTrue("Expected contrast between stroke and paper", maxV - minV > 1.0f)
    }
}
