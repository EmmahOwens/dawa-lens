package com.dawainnovation.lens.core.ml

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

enum class ExpiryStatus { EXPIRED, EXPIRING_SOON, VALID, UNKNOWN }

data class Gs1PackData(
    val raw: String,
    val gtin: String? = null,
    val gtinCheckDigitValid: Boolean? = null,
    val expiryDate: String? = null, // ISO YYYY-MM-DD
    val batchNumber: String? = null,
    val serialNumber: String? = null,
    val isGs1: Boolean = false,
)

data class ExpiryStatusResult(
    val status: ExpiryStatus,
    val daysUntilExpiry: Int?,
    val label: String,
)

/**
 * GS1 Pharmaceutical DataMatrix & Barcode Parser.
 * Parses AI 01 (GTIN-14 + Modulo-10 check digit), AI 17 (Expiry YYMMDD, DD=00 -> month end),
 * AI 10 (Batch/Lot, variable length), and AI 21 (Serial, variable length), plus EAN-13/UPC-A/EAN-8.
 */
object Gs1BarcodeParser {

    private const val FNC1 = '\u001D'

    fun validateGtin14CheckDigit(gtin: String): Boolean {
        if (gtin.length != 14 || !gtin.all { it.isDigit() }) return false
        var sum = 0
        for (i in 0 until 13) {
            val digit = gtin[i] - '0'
            sum += if (i % 2 == 0) digit * 3 else digit
        }
        val expected = (10 - (sum % 10)) % 10
        return expected == (gtin[13] - '0')
    }

    private fun parseGs1ExpiryToIso(yymmdd: String): String? {
        if (yymmdd.length != 6 || !yymmdd.all { it.isDigit() }) return null
        val yy = yymmdd.substring(0, 2).toIntOrNull() ?: return null
        val mm = yymmdd.substring(2, 4).toIntOrNull() ?: return null
        val ddRaw = yymmdd.substring(4, 6).toIntOrNull() ?: return null
        if (mm !in 1..12) return null

        val year = if (yy <= 79) 2000 + yy else 1900 + yy
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, mm - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val lastDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val day = if (ddRaw == 0) lastDay else ddRaw
        if (day !in 1..lastDay) return null

        return "%04d-%02d-%02d".format(year, mm, day)
    }

    fun parse(rawInput: String?): Gs1PackData? {
        val raw = rawInput?.trim().orEmpty()
        if (raw.isEmpty()) return null

        var payload = raw.replace(Regex("^\\](?:d2|C1|Q3|E0)", RegexOption.IGNORE_CASE), "")
        if (Regex("^\\(\\d{2}\\)").containsMatchIn(payload)) {
            payload = payload.replace(Regex("\\((01|17|10|21)\\)")) { "$FNC1${it.groupValues[1]}" }
                .trimStart(FNC1)
        }
        payload = payload.replace('\u001E', FNC1).replace('\u001F', FNC1).trimStart(FNC1)

        if (payload.all { it.isDigit() } && payload.length in setOf(8, 12, 13)) {
            val padded = payload.padStart(14, '0')
            return Gs1PackData(
                raw = raw,
                gtin = padded,
                gtinCheckDigitValid = validateGtin14CheckDigit(padded),
                isGs1 = false,
            )
        }

        var gtin: String? = null
        var gtinValid: Boolean? = null
        var expiry: String? = null
        var batch: String? = null
        var serial: String? = null
        var matchedAny = false

        var i = 0
        while (i < payload.length) {
            if (payload[i] == FNC1) {
                i++
                continue
            }
            if (payload.startsWith("01", i) && i + 16 <= payload.length &&
                payload.substring(i + 2, i + 16).all { it.isDigit() }
            ) {
                val g = payload.substring(i + 2, i + 16)
                gtin = g
                gtinValid = validateGtin14CheckDigit(g)
                matchedAny = true
                i += 16
                continue
            }
            if (payload.startsWith("17", i) && i + 8 <= payload.length &&
                payload.substring(i + 2, i + 8).all { it.isDigit() }
            ) {
                val parsed = parseGs1ExpiryToIso(payload.substring(i + 2, i + 8))
                if (parsed != null) {
                    expiry = parsed
                    matchedAny = true
                }
                i += 8
                continue
            }
            if (payload.startsWith("10", i)) {
                val start = i + 2
                val sep = payload.indexOf(FNC1, start)
                val end = if (sep == -1) (start + 20).coerceAtMost(payload.length) else sep.coerceAtMost(start + 20)
                val value = payload.substring(start, end).trim()
                if (value.isNotEmpty()) {
                    batch = value
                    matchedAny = true
                }
                i = if (sep == -1) end else sep + 1
                continue
            }
            if (payload.startsWith("21", i)) {
                val start = i + 2
                val sep = payload.indexOf(FNC1, start)
                val end = if (sep == -1) (start + 20).coerceAtMost(payload.length) else sep.coerceAtMost(start + 20)
                val value = payload.substring(start, end).trim()
                if (value.isNotEmpty()) {
                    serial = value
                    matchedAny = true
                }
                i = if (sep == -1) end else sep + 1
                continue
            }
            val nextSep = payload.indexOf(FNC1, i)
            if (nextSep != -1) i = nextSep + 1 else break
        }

        if (!matchedAny) return null
        return Gs1PackData(
            raw = raw,
            gtin = gtin,
            gtinCheckDigitValid = gtinValid,
            expiryDate = expiry,
            batchNumber = batch,
            serialNumber = serial,
            isGs1 = true,
        )
    }

    fun evaluateExpiryStatus(
        expiryDateIso: String?,
        referenceMillis: Long = System.currentTimeMillis(),
    ): ExpiryStatusResult {
        val raw = expiryDateIso?.trim().orEmpty()
        val match = Regex("^(\\d{4})-(\\d{2})-(\\d{2})").find(raw)
            ?: return ExpiryStatusResult(ExpiryStatus.UNKNOWN, null, "No expiry set")
        val y = match.groupValues[1].toInt()
        val m = match.groupValues[2].toInt()
        val d = match.groupValues[3].toInt()

        val expCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(y, m - 1, d, 0, 0, 0)
        }
        val refLocal = Calendar.getInstance().apply { timeInMillis = referenceMillis }
        val todayUtc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(
                refLocal.get(Calendar.YEAR),
                refLocal.get(Calendar.MONTH),
                refLocal.get(Calendar.DAY_OF_MONTH),
                0, 0, 0,
            )
        }
        val days = ((expCal.timeInMillis - todayUtc.timeInMillis) / 86_400_000.0).roundToInt()

        return when {
            days < 0 -> ExpiryStatusResult(
                status = ExpiryStatus.EXPIRED,
                daysUntilExpiry = days,
                label = if (days == -1) "Expired yesterday" else "Expired ${abs(days)}d ago",
            )
            days <= 30 -> ExpiryStatusResult(
                status = ExpiryStatus.EXPIRING_SOON,
                daysUntilExpiry = days,
                label = if (days == 0) "Expires today" else "Expires in ${days}d",
            )
            else -> ExpiryStatusResult(
                status = ExpiryStatus.VALID,
                daysUntilExpiry = days,
                label = "Exp ${match.groupValues[1]}-${match.groupValues[2]}-${match.groupValues[3]}",
            )
        }
    }
}
