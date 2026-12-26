package com.dawainnovation.lens.feature.dashboard

import android.content.Context
import com.dawainnovation.lens.core.data.model.DoseLog
import com.dawainnovation.lens.core.data.repository.ScheduleLogic
import com.dawainnovation.lens.core.ota.OtaAssetStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Calendar
import kotlin.math.roundToInt

internal const val WELLNESS_PULSE_PREFS_NAME = "dawa_wellness_pulse"
internal const val WELLNESS_PULSE_STORAGE_KEY = "dawa_wellness_pulse_index"
internal const val WELLNESS_PULSE_OTA_ASSET_PATH = "data/wellness_pulse_quotes.json"

@Serializable
internal data class WellnessPulseOtaPayload(
    val quotes: List<String> = emptyList(),
)

internal val WELLNESS_PULSE_QUOTES: List<String> = listOf(
    "Consistency is your greatest superpower, {name}.",
    "Every small step toward your health counts today, {name}.",
    "Your future self will thank you for taking care of yourself today, {name}.",
    "Wellness is a daily journey of small, positive habits, {name}.",
    "Prioritizing your health is the highest form of self-care, {name}.",
    "Small daily improvements over time lead to remarkable results, {name}.",
    "You are doing an incredible job taking care of your health, {name}.",
    "Stay mindful, stay consistent, and keep nourishing your life, {name}.",
    "Health is not a destination, it is a daily commitment, {name}.",
    "Every dose and every log brings you closer to optimal vitality, {name}.",
    "Take a breath and celebrate every step of your wellness journey, {name}.",
    "Building healthy habits is an investment in your best tomorrow, {name}.",
    "Listen to your body, honour your routine, and keep shining, {name}.",
    "Great achievements are built on small, consistent choices, {name}.",
    "Your dedication to your well-being inspires everyone around you, {name}.",
    "Nurture your mind and body with patience and positivity today, {name}.",
    "Progress over perfection: every healthy choice matters, {name}.",
    "You are stronger, healthier, and more resilient every single day, {name}.",
    "Self-care is never selfish—it is your foundation, {name}.",
    "Keep up the momentum, {name}, your health journey is worth every effort.",
    "Rest, recover, and keep moving forward with confidence, {name}.",
    "A healthy routine today is the best gift for your future, {name}.",
    "Honour your health journey with gentleness and purpose today, {name}.",
    "Each healthy choice you make is an act of self-respect, {name}.",
    "True vitality begins with the small commitments you keep to yourself, {name}.",
    "Trust the process, {name}: consistent habits create enduring strength.",
    "Celebrate your progress today, no matter how small it may seem, {name}.",
    "Your body hears everything your mind says—treat it with kindness, {name}.",
    "Take pride in prioritizing your health every single morning, {name}.",
    "One day at a time, one habit at a time, you are thriving, {name}.",
    "Your wellness is your greatest wealth; cherish it today, {name}.",
    "Patience and persistence are the true keystones of vitality, {name}.",
    "Every healthy choice brings peace of mind and lasting energy, {name}.",
    "Show up for yourself today just as you would for someone you love, {name}.",
    "A calm mind and a steady routine nourish your body's healing, {name}.",
    "Every small action you take today creates a brighter tomorrow, {name}.",
    "Strength does not come from what you can do, but overcoming what you once thought you could not, {name}.",
    "Feed your body good habits, feed your mind calm thoughts, {name}.",
    "Your health is an ongoing story of resilience and care, {name}.",
    "Remember why you started, and keep walking this path with pride, {name}.",
    "Good health is built in the quiet moments of daily dedication, {name}.",
    "Breathe deeply, drink water, and acknowledge your steady progress, {name}.",
    "Your commitment to your wellness routine is truly inspiring, {name}.",
    "Balance is not something you find, it is something you create, {name}.",
    "Be patient with yourself; lasting healing takes steady time, {name}.",
    "Each morning offers a fresh opportunity to nourish your well-being, {name}.",
    "Your body is capable of amazing healing when supported with care, {name}.",
    "Step by step, habit by habit, you are cultivating vibrant health, {name}.",
    "Kindness toward yourself is the root of all true healing, {name}.",
    "Keep your habits steady, your spirit light, and your head held high, {name}.",
    "Today is another victory in your lifelong journey of health, {name}.",
    "Taking your medications as scheduled is a pledge to your future, {name}.",
    "Radiate health and positivity from within, {name}.",
    "Give your body the care, nourishment, and respect it deserves today, {name}.",
    "Small, daily steps beat occasional giant leaps every single time, {name}.",
    "Stay focused on your wellness goals; you are closer than you think, {name}.",
    "Every positive routine you maintain protects your peace and strength, {name}.",
    "Your health journey is uniquely yours—embrace every milestone, {name}.",
    "Consistency today builds the vitality you will enjoy for years, {name}.",
    "Pause, breathe, and appreciate how far you have already come, {name}.",
    "Caring for your body is an investment that always pays dividends, {name}.",
    "Let your daily routine be your anchor and your source of calm, {name}.",
    "You possess the inner resilience to meet whatever today brings, {name}.",
    "Every healthy habit you build forms an unbreakable shield of vitality, {name}.",
    "Cherish the vitality of today and nurture the energy of tomorrow, {name}.",
    "A mindful routine turns ordinary days into extraordinary health, {name}.",
    "Be proud of the discipline and love you pour into your well-being, {name}.",
    "Healing is not linear, but consistent care always moves you forward, {name}.",
    "Your health is your foundation; keep building it with care, {name}.",
    "Stand tall, {name}: your dedication to your health is making a real difference.",
    "Every log and every dose is a vote for the person you want to become, {name}.",
    "Gentle progress is still progress; keep moving ahead with grace, {name}.",
    "Anchor your day with healthy choices, and vitality will follow, {name}.",
    "Your well-being matters, your life matters, and you are doing great, {name}.",
    "A vibrant life is woven from the threads of daily self-care, {name}.",
)

internal fun formatWellnessPulseQuote(template: String, name: String?): String {
    val cleanName = name?.trim()?.takeIf { it.isNotEmpty() } ?: "friend"
    return template.replace("{name}", cleanName)
}

internal object WellnessPulseQuoteStore {
    private val otaJson = Json { ignoreUnknownKeys = true; isLenient = true }

    @Volatile
    private var otaQuotes: List<String>? = null

    @Volatile
    private var sessionIndex: Int? = null

    fun loadOtaOverrides(context: Context) {
        if (!OtaAssetStore.hasOtaOverride(context, WELLNESS_PULSE_OTA_ASSET_PATH)) {
            otaQuotes = null
            return
        }
        runCatching {
            val raw = OtaAssetStore.readTextAsset(context, WELLNESS_PULSE_OTA_ASSET_PATH)
            val parsed = otaJson.decodeFromString<WellnessPulseOtaPayload>(raw)
            otaQuotes = parsed.quotes.filter { it.isNotBlank() }.takeIf { it.isNotEmpty() }
        }.onFailure {
            OtaAssetStore.clearCorruptOverride(context, WELLNESS_PULSE_OTA_ASSET_PATH)
            otaQuotes = null
        }
    }

    fun invalidateOtaOverrides() {
        otaQuotes = null
        sessionIndex = null
    }

    fun getSessionQuote(context: Context, userName: String?): String {
        val activeQuotes = otaQuotes?.takeIf { it.isNotEmpty() } ?: WELLNESS_PULSE_QUOTES
        val total = activeQuotes.size
        if (total == 0) {
            return "Wellness is a daily journey of small, positive habits."
        }

        val activeIndex = sessionIndex
        if (activeIndex != null && activeIndex in 0 until total) {
            return formatWellnessPulseQuote(activeQuotes[activeIndex], userName)
        }

        return runCatching {
            val prefs = context.getSharedPreferences(WELLNESS_PULSE_PREFS_NAME, Context.MODE_PRIVATE)
            val stored = prefs.getInt(WELLNESS_PULSE_STORAGE_KEY, 0)
            val currentIndex = if (stored in 0 until total) stored else 0
            val nextIndex = (currentIndex + 1) % total
            prefs.edit().putInt(WELLNESS_PULSE_STORAGE_KEY, nextIndex).apply()
            sessionIndex = currentIndex
            formatWellnessPulseQuote(activeQuotes[currentIndex], userName)
        }.getOrElse {
            formatWellnessPulseQuote(activeQuotes[0], userName)
        }
    }

    fun advanceQuote(context: Context, userName: String?): String {
        sessionIndex = null
        return getSessionQuote(context, userName)
    }
}

private fun isSameLocalDay(aMillis: Long, bMillis: Long): Boolean {
    val calA = Calendar.getInstance().apply { timeInMillis = aMillis }
    val calB = Calendar.getInstance().apply { timeInMillis = bMillis }
    return calA.get(Calendar.YEAR) == calB.get(Calendar.YEAR) &&
        calA.get(Calendar.DAY_OF_YEAR) == calB.get(Calendar.DAY_OF_YEAR)
}

private fun startOfLocalDay(millis: Long): Long {
    return Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

internal fun calculateSevenDayConsistency(
    doseLogs: List<DoseLog>,
    nowMillis: Long = System.currentTimeMillis(),
): Int {
    val baseCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    var sum = 0.0
    for (i in 0 until 7) {
        val dayMillis = (baseCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -i)
        }.timeInMillis
        val dayLogs = doseLogs.filter { log ->
            val ts = ScheduleLogic.parseIsoToDate(log.actionTime)?.time ?: return@filter false
            isSameLocalDay(ts, dayMillis)
        }
        val dayScore = if (dayLogs.isNotEmpty()) {
            val taken = dayLogs.count { it.action == "taken" }
            (taken * 100.0) / dayLogs.size
        } else {
            100.0
        }
        sum += dayScore
    }
    return (sum / 7.0).roundToInt().coerceIn(0, 100)
}

internal fun calculateSuccessStreak(
    doseLogs: List<DoseLog>,
    nowMillis: Long = System.currentTimeMillis(),
): Int {
    if (doseLogs.isEmpty()) return 0

    val oldestMillis = doseLogs.mapNotNull {
        ScheduleLogic.parseIsoToDate(it.actionTime)?.time
    }.minOrNull() ?: return 0
    val oldestDayStart = startOfLocalDay(oldestMillis)

    val baseCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    var streak = 0

    for (i in 0 until 100) {
        val dayMillis = (baseCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -i)
        }.timeInMillis
        val comparisonStart = startOfLocalDay(dayMillis)
        if (comparisonStart < oldestDayStart) break

        val dayLogs = doseLogs.filter { log ->
            val raw = log.scheduledTime.ifBlank { log.actionTime }
            val ts = ScheduleLogic.parseIsoToDate(raw)?.time ?: return@filter false
            isSameLocalDay(ts, dayMillis)
        }

        if (dayLogs.isEmpty()) {
            streak++
            continue
        }

        val failed = dayLogs.count { it.action == "missed" || it.action == "skipped" }
        if (failed > 0) break

        val taken = dayLogs.count { it.action == "taken" }
        if (taken == dayLogs.size) {
            streak++
        } else if (i == 0) {
            streak++
        } else {
            break
        }
    }

    return streak
}
