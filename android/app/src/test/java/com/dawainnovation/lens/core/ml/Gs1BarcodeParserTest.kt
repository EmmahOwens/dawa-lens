package com.dawainnovation.lens.core.ml

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class Gs1BarcodeParserTest {

    @Test
    fun validatesGtin14CheckDigit() {
        assertTrue(Gs1BarcodeParser.validateGtin14CheckDigit("03453120000011"))
        assertFalse(Gs1BarcodeParser.validateGtin14CheckDigit("03453120000012"))
        assertFalse(Gs1BarcodeParser.validateGtin14CheckDigit("12345"))
    }

    @Test
    fun parsesFullDataMatrixPayload() {
        val raw = "]d201034531200000111728123110BATCH42\u001D21SN998877"
        val parsed = Gs1BarcodeParser.parse(raw)
        assertNotNull(parsed)
        assertTrue(parsed!!.isGs1)
        assertEquals("03453120000011", parsed.gtin)
        assertEquals(true, parsed.gtinCheckDigitValid)
        assertEquals("2028-12-31", parsed.expiryDate)
        assertEquals("BATCH42", parsed.batchNumber)
        assertEquals("SN998877", parsed.serialNumber)
    }

    @Test
    fun resolvesMonthEndWhenDayIsZero() {
        val parsed = Gs1BarcodeParser.parse("01034531200000111728020010LOT99")
        assertEquals("2028-02-29", parsed?.expiryDate)
        assertEquals("LOT99", parsed?.batchNumber)
    }

    @Test
    fun evaluatesExpiryStatusBuckets() {
        val ref = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(2026, Calendar.DECEMBER, 27, 12, 0, 0)
        }.timeInMillis
        assertEquals(ExpiryStatus.EXPIRED, Gs1BarcodeParser.evaluateExpiryStatus("2026-12-20", ref).status)
        assertEquals(ExpiryStatus.EXPIRING_SOON, Gs1BarcodeParser.evaluateExpiryStatus("2027-01-10", ref).status)
        assertEquals(ExpiryStatus.VALID, Gs1BarcodeParser.evaluateExpiryStatus("2028-06-30", ref).status)
        assertEquals(ExpiryStatus.UNKNOWN, Gs1BarcodeParser.evaluateExpiryStatus(null, ref).status)
    }

    @Test
    fun bilinearNormalizerOutputsExpectedShapeAndRange() {
        val gray = ByteArray(16 * 8) { idx -> ((idx * 17) % 255).toByte() }
        val tensor = CtcBeamDecoder.normalizeGrayscaleToHtrTensor(gray, 16, 8, targetH = 64, targetW = 256)
        assertEquals(64 * 256, tensor.size)
        assertTrue(tensor.all { it >= -1.001f && it <= 1.001f })
    }
}
