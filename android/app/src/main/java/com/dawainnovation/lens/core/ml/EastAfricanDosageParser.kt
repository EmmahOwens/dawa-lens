package com.dawainnovation.lens.core.ml

import android.content.Context
import com.dawainnovation.lens.core.ota.OtaAssetStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class OtaShorthandRule(
    val code: String,
    val timesPerDay: Int? = null,
    val intervalHours: Int? = null,
    val slots: List<String> = emptyList(),
    val label: String,
)

@Serializable
data class OtaDosageShorthandPayload(
    val rules: List<OtaShorthandRule> = emptyList(),
)

/**
 * East African / Ugandan Prescription Shorthand & Schedule Parser.
 *
 * Deterministically parses local handwritten/OCR dosing patterns offline:
 *   - AxB tablet x frequency: `2x3` (2 tablets, 3x/day), `3x1`, `1x2`, `1/2x2`
 *   - Morning+Afternoon+Evening slots: `1+0+1`, `1+1+1`, `2+0+2`
 *   - Clinical abbreviations: `OD`, `BD`, `BID`, `TDS`, `TID`, `QID`, `QDS`, `STAT`, `PRN`, `NOCTE`, `MANE`
 *   - Commonwealth duration fractions: `5/7`, `x5/7` (5 days), `2/52` (14 days), `1/12` (30 days)
 *   - Strengths & volumes: `500mg`, `250 mg`, `1g`, `5ml`, `100mcg`
 *
 * CLINICAL SAFETY GUARDRAIL:
 * Always returns `requiresConfirmation = true` with a plain-language `confirmationPrompt`
 * so patients explicitly verify or edit parsed dosing before alarms are scheduled.
 */
data class ParsedScheduleHint(
    val strength: String? = null,
    val shorthandCode: String? = null,
    val doseQty: Double? = null,
    val timesPerDay: Int? = null,
    val intervalHours: Int? = null,
    val durationDays: Int? = null,
    val slots: List<String> = emptyList(),
    val frequencyLabel: String? = null,
    val confirmationPrompt: String? = null,
    val requiresConfirmation: Boolean = true,
)

object EastAfricanDosageParser {

    const val OTA_ASSET_PATH = "data/dosage_shorthand_extra.json"

    private val otaJson = Json { ignoreUnknownKeys = true; isLenient = true }

    private data class ShorthandSpec(
        val timesPerDay: Int?,
        val intervalHours: Int?,
        val slots: List<String>,
        val label: String,
    )

    @Volatile
    private var otaSpecs: Map<String, ShorthandSpec> = emptyMap()

    fun loadOtaOverrides(context: Context) {
        if (!OtaAssetStore.hasOtaOverride(context, OTA_ASSET_PATH)) {
            otaSpecs = emptyMap()
            return
        }
        runCatching {
            val raw = OtaAssetStore.readTextAsset(context, OTA_ASSET_PATH)
            val payload = otaJson.decodeFromString<OtaDosageShorthandPayload>(raw)
            otaSpecs = payload.rules
                .filter { it.code.isNotBlank() && it.label.isNotBlank() }
                .associate { r ->
                    r.code.trim().uppercase() to ShorthandSpec(
                        timesPerDay = r.timesPerDay,
                        intervalHours = r.intervalHours,
                        slots = r.slots,
                        label = r.label.trim(),
                    )
                }
        }.onFailure {
            OtaAssetStore.clearCorruptOverride(context, OTA_ASSET_PATH)
            otaSpecs = emptyMap()
        }
    }

    fun setOtaRulesForTest(rules: List<OtaShorthandRule>) {
        otaSpecs = rules
            .filter { it.code.isNotBlank() && it.label.isNotBlank() }
            .associate { r ->
                r.code.trim().uppercase() to ShorthandSpec(
                    timesPerDay = r.timesPerDay,
                    intervalHours = r.intervalHours,
                    slots = r.slots,
                    label = r.label.trim(),
                )
            }
    }

    fun invalidateOtaOverrides() {
        otaSpecs = emptyMap()
    }

    private val SHORTHAND_SPECS: Map<String, ShorthandSpec> = mapOf(
        "OD" to ShorthandSpec(1, 24, listOf("morning"), "once daily"),
        "BD" to ShorthandSpec(2, 12, listOf("morning", "evening"), "twice daily"),
        "BID" to ShorthandSpec(2, 12, listOf("morning", "evening"), "twice daily"),
        "TDS" to ShorthandSpec(3, 8, listOf("morning", "afternoon", "night"), "3 times daily"),
        "TID" to ShorthandSpec(3, 8, listOf("morning", "afternoon", "night"), "3 times daily"),
        "QID" to ShorthandSpec(4, 6, listOf("morning", "noon", "evening", "night"), "4 times daily"),
        "QDS" to ShorthandSpec(4, 6, listOf("morning", "noon", "evening", "night"), "4 times daily"),
        "STAT" to ShorthandSpec(1, null, listOf("now"), "immediately (single dose)"),
        "PRN" to ShorthandSpec(null, null, emptyList(), "as needed"),
        "NOCTE" to ShorthandSpec(1, 24, listOf("night"), "once daily at night"),
        "MANE" to ShorthandSpec(1, 24, listOf("morning"), "once daily in the morning"),
    )

    private val STRENGTH_REGEX = Regex("""\b(\d+(?:\.\d+)?)\s*(mg|mcg|g|ml|iu)\b""", RegexOption.IGNORE_CASE)
    private val DURATION_FRAC_REGEX = Regex("""(?:^|[\s,xX*])(\d{1,2})\s*/\s*(7|52|12)\b""")
    private val DURATION_WORD_REGEX = Regex("""\b(\d{1,2})\s*(days?|weeks?|wks?)\b""", RegexOption.IGNORE_CASE)
    private val PLUS_REGEX = Regex("""\b(\d+)\s*\+\s*(\d+)\s*\+\s*(\d+)\b""")
    private val AXB_REGEX = Regex("""\b(1/2|\d+(?:\.\d+)?)\s*[xX*]\s*([1-6])(?!\s*/)""")
    private val ABBR_REGEX = Regex("""\b(OD|BD|BID|TDS|TID|QID|QDS|STAT|PRN|NOCTE|MANE)\b""", RegexOption.IGNORE_CASE)

    private fun defaultSlotsForFreq(timesPerDay: Int?): List<String> = when (timesPerDay) {
        1 -> listOf("morning")
        2 -> listOf("morning", "evening")
        3 -> listOf("morning", "afternoon", "night")
        4 -> listOf("morning", "noon", "evening", "night")
        else -> emptyList()
    }

    private fun formatQty(qty: Double): String = when {
        qty == 0.5 -> "half a tablet"
        qty == 1.0 -> "1 tablet"
        qty % 1.0 == 0.0 -> "${qty.toInt()} tablets"
        else -> "$qty tablets"
    }

    fun parse(text: String): ParsedScheduleHint {
        val input = text.trim()
        if (input.isEmpty()) {
            return ParsedScheduleHint(requiresConfirmation = true)
        }

        val strengthMatch = STRENGTH_REGEX.find(input)
        val strength = strengthMatch?.let {
            "${it.groupValues[1]}${it.groupValues[2].lowercase()}"
        }

        var durationDays: Int? = null
        val durFrac = DURATION_FRAC_REGEX.find(input)
        val durWord = DURATION_WORD_REGEX.find(input)
        if (durFrac != null) {
            val num = durFrac.groupValues[1].toIntOrNull()
            val unit = durFrac.groupValues[2].toIntOrNull()
            if (num != null && unit != null) {
                durationDays = when (unit) {
                    7 -> num
                    52 -> num * 7
                    12 -> num * 30
                    else -> null
                }
            }
        } else if (durWord != null) {
            val num = durWord.groupValues[1].toIntOrNull()
            if (num != null) {
                durationDays = if (durWord.groupValues[2].lowercase().startsWith("w")) num * 7 else num
            }
        }

        var doseQty: Double? = null
        var timesPerDay: Int? = null
        var intervalHours: Int? = null
        var slots: List<String> = emptyList()
        var frequencyLabel: String? = null
        var shorthandCode: String? = null

        val plusMatch = PLUS_REGEX.find(input)
        val axbMatch = AXB_REGEX.find(input)
        val abbrMatch = ABBR_REGEX.find(input)

        when {
            plusMatch != null -> {
                val mVal = plusMatch.groupValues[1].toInt()
                val aVal = plusMatch.groupValues[2].toInt()
                val eVal = plusMatch.groupValues[3].toInt()
                val active = listOf(
                    "morning" to mVal,
                    "afternoon" to aVal,
                    "evening" to eVal,
                ).filter { it.second > 0 }

                slots = active.map { it.first }
                timesPerDay = active.size
                doseQty = active.firstOrNull()?.second?.toDouble()
                intervalHours = if (timesPerDay > 0) 24 / timesPerDay else null
                shorthandCode = "$mVal+$aVal+$eVal"
                if (timesPerDay > 0 && doseQty != null) {
                    frequencyLabel = "${formatQty(doseQty)}, ${timesPerDay}x daily (${slots.joinToString(", ")})"
                }
            }

            axbMatch != null -> {
                val rawQty = axbMatch.groupValues[1]
                doseQty = if (rawQty == "1/2") 0.5 else rawQty.toDoubleOrNull()
                timesPerDay = axbMatch.groupValues[2].toIntOrNull()
                if (timesPerDay != null && doseQty != null) {
                    intervalHours = (24 / timesPerDay).coerceAtLeast(1)
                    slots = defaultSlotsForFreq(timesPerDay)
                    shorthandCode = "${rawQty}x$timesPerDay"
                    val freqWords = when (timesPerDay) {
                        1 -> "once daily"
                        2 -> "twice daily"
                        else -> "$timesPerDay times daily"
                    }
                    frequencyLabel = "${formatQty(doseQty)}, $freqWords (every ${intervalHours}h)"
                }
            }

            abbrMatch != null -> {
                val code = abbrMatch.groupValues[1].uppercase()
                val spec = SHORTHAND_SPECS[code]
                if (spec != null) {
                    timesPerDay = spec.timesPerDay
                    intervalHours = spec.intervalHours
                    slots = spec.slots
                    shorthandCode = code
                    frequencyLabel = "$code (${spec.label})"
                }
            }

            otaSpecs.isNotEmpty() -> {
                val matchedEntry = otaSpecs.entries.firstOrNull { (code, _) ->
                    Regex("""\b${Regex.escape(code)}\b""", RegexOption.IGNORE_CASE).containsMatchIn(input)
                }
                if (matchedEntry != null) {
                    val (code, spec) = matchedEntry
                    timesPerDay = spec.timesPerDay
                    intervalHours = spec.intervalHours
                    slots = spec.slots
                    shorthandCode = code
                    frequencyLabel = "$code (${spec.label})"
                }
            }
        }

        val parts = buildList {
            if (!strength.isNullOrBlank()) add(strength)
            if (!frequencyLabel.isNullOrBlank()) add(frequencyLabel)
            if (durationDays != null) add("for $durationDays days")
        }

        return ParsedScheduleHint(
            strength = strength,
            shorthandCode = shorthandCode,
            doseQty = doseQty,
            timesPerDay = timesPerDay,
            intervalHours = intervalHours,
            durationDays = durationDays,
            slots = slots,
            frequencyLabel = frequencyLabel,
            confirmationPrompt = if (parts.isNotEmpty()) parts.joinToString(" — ") else null,
            requiresConfirmation = true,
        )
    }
}
