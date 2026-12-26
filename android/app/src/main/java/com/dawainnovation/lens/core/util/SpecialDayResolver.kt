package com.dawainnovation.lens.core.util

import android.content.Context
import com.dawainnovation.lens.core.data.model.Medicine
import com.dawainnovation.lens.core.data.model.Patient
import com.dawainnovation.lens.core.data.model.Reminder
import com.dawainnovation.lens.core.data.repository.ScheduleLogic
import com.dawainnovation.lens.core.ota.OtaAssetStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

@Serializable
data class OtaSpecialDayRule(
    val id: String,
    val month: Int,
    val day: Int,
    val year: Int? = null,
    val region: String = "GLOBAL",
    val title: String,
    val emoji: String = "🌟",
    val category: String = "HEALTH_AWARENESS",
    val tone: String = "SAPPHIRE",
    val shortGreeting: String,
    val bannerMessage: String,
    val notificationBody: String,
    val isPublicHolidayClosure: Boolean = false,
    val matchKeywordsRegex: String? = null,
)

@Serializable
data class OtaSpecialDaysPayload(
    val events: List<OtaSpecialDayRule> = emptyList(),
)

enum class SpecialDayCategory(val priority: Int) {
    USER_BIRTHDAY(100),
    FAMILY_BIRTHDAY(90),
    MAJOR_HOLIDAY(80),
    NATIONAL_HOLIDAY(70),
    CULTURAL_OBSERVANCE(65),
    CALENDAR_EVENT(60),
    HEALTH_AWARENESS(50),
}

enum class SpecialDayTone {
    GOLD,
    CRIMSON,
    SAPPHIRE,
    EMERALD,
    AMBER,
}

enum class SpecialDayAction {
    NONE,
    REFILL_CHECK,
    INTERACTION_CHECK,
    TRAVEL_CHECK,
    ANNUAL_CHECKIN,
    FAMILY_BIRTHDAY,
}

enum class SpecialDayRegion(val code: String, val label: String) {
    AUTO("AUTO", "Auto"),
    UG("UG", "Uganda"),
    US("US", "United States"),
    UK("UK", "United Kingdom"),
    GLOBAL("GLOBAL", "Global"),
    ;

    companion object {
        fun fromCode(code: String?): SpecialDayRegion =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: AUTO
    }
}

data class FamilyBirthdayInput(
    val id: String,
    val name: String,
    val dateOfBirth: String?,
)

data class DeviceCalendarEvent(
    val title: String,
    val startMillis: Long,
    val isAllDay: Boolean = true,
)

data class SpecialDayEvent(
    val id: String,
    val title: String,
    val emoji: String,
    val category: SpecialDayCategory,
    val tone: SpecialDayTone,
    val shortGreeting: String,
    val bannerMessage: String,
    val notificationBody: String,
    val isPublicHolidayClosure: Boolean = false,
    val action: SpecialDayAction = SpecialDayAction.NONE,
    val actionLabel: String? = null,
    val actionPrompt: String? = null,
    val secondaryTag: String? = null,
    val relatedPatientId: String? = null,
    val ageTurning: Int? = null,
)

data class HolidayRefillAdvisory(
    val holidayTitle: String,
    val holidayEmoji: String,
    val daysUntilHoliday: Int,
    val affectedMedicines: List<String>,
)

/**
 * Offline-first resolver for fixed holidays, algorithmic movable holidays (Easter, Thanksgiving),
 * regional national holidays, lunar observances (2025-2030), user/family birthdays, condition-matched
 * health awareness days, and opt-in device calendar events.
 */
object SpecialDayResolver {

    const val OTA_ASSET_PATH = "data/special_days_extra.json"

    private val otaJson = Json { ignoreUnknownKeys = true; isLenient = true }

    @Volatile
    private var otaRules: List<OtaSpecialDayRule> = emptyList()

    fun loadOtaOverrides(context: Context) {
        if (!OtaAssetStore.hasOtaOverride(context, OTA_ASSET_PATH)) {
            otaRules = emptyList()
            return
        }
        runCatching {
            val raw = OtaAssetStore.readTextAsset(context, OTA_ASSET_PATH)
            val payload = otaJson.decodeFromString<OtaSpecialDaysPayload>(raw)
            otaRules = payload.events.filter { it.id.isNotBlank() && it.month in 1..12 && it.day in 1..31 }
        }.onFailure {
            OtaAssetStore.clearCorruptOverride(context, OTA_ASSET_PATH)
            otaRules = emptyList()
        }
    }

    fun setOtaRulesForTest(rules: List<OtaSpecialDayRule>) {
        otaRules = rules
    }

    fun invalidateOtaOverrides() {
        otaRules = emptyList()
    }

    private data class LunarDate(val year: Int, val month: Int, val day: Int)

    private val RAMADAN_START = listOf(
        LunarDate(2025, 2, 28),
        LunarDate(2026, 2, 18),
        LunarDate(2027, 2, 8),
        LunarDate(2028, 1, 28),
        LunarDate(2029, 1, 16),
        LunarDate(2030, 1, 5),
    )

    private val EID_AL_FITR = listOf(
        LunarDate(2025, 3, 30),
        LunarDate(2026, 3, 20),
        LunarDate(2027, 3, 9),
        LunarDate(2028, 2, 26),
        LunarDate(2029, 2, 14),
        LunarDate(2030, 2, 4),
    )

    private val EID_AL_ADHA = listOf(
        LunarDate(2025, 6, 6),
        LunarDate(2026, 5, 27),
        LunarDate(2027, 5, 16),
        LunarDate(2028, 5, 5),
        LunarDate(2029, 4, 24),
        LunarDate(2030, 4, 13),
    )

    fun resolveEffectiveRegion(
        region: SpecialDayRegion,
        timeZoneId: String = TimeZone.getDefault().id,
        localeCountry: String = Locale.getDefault().country,
    ): SpecialDayRegion {
        if (region != SpecialDayRegion.AUTO) return region
        val tz = timeZoneId.lowercase(Locale.ROOT)
        val country = localeCountry.uppercase(Locale.ROOT)
        return when {
            tz.contains("kampala") || country == "UG" -> SpecialDayRegion.UG
            country == "US" -> SpecialDayRegion.US
            country == "GB" || tz.contains("london") -> SpecialDayRegion.UK
            else -> SpecialDayRegion.GLOBAL
        }
    }

    /** Anonymous Gregorian Computus returning (month 1..12, day 1..31). */
    fun computeEasterSunday(year: Int): Pair<Int, Int> {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = ((h + l - 7 * m + 114) % 31) + 1
        return month to day
    }

    private fun nthWeekdayOfMonth(year: Int, month1Based: Int, dayOfWeek: Int, nth: Int): Int {
        val cal = Calendar.getInstance().apply {
            clear()
            set(year, month1Based - 1, 1)
        }
        val firstDow = cal.get(Calendar.DAY_OF_WEEK)
        val delta = (dayOfWeek - firstDow + 7) % 7
        return 1 + delta + (nth - 1) * 7
    }

    private fun lastWeekdayOfMonth(year: Int, month1Based: Int, dayOfWeek: Int): Int {
        val cal = Calendar.getInstance().apply {
            clear()
            set(year, month1Based - 1, 1)
        }
        val lastDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        cal.set(Calendar.DAY_OF_MONTH, lastDay)
        val delta = (cal.get(Calendar.DAY_OF_WEEK) - dayOfWeek + 7) % 7
        return lastDay - delta
    }

    private fun isLeapYear(year: Int): Boolean =
        (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)

    /** Parses `yyyy-MM-dd` or ISO date prefixes into (birthYear?, month 1..12, day 1..31). */
    fun parseBirthDate(raw: String?): Triple<Int?, Int, Int>? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val datePart = trimmed.take(10)
        val match = Regex("""^(\d{4})-(\d{1,2})-(\d{1,2})""").find(datePart) ?: return null
        val year = match.groupValues[1].toIntOrNull()
        val month = match.groupValues[2].toIntOrNull() ?: return null
        val day = match.groupValues[3].toIntOrNull() ?: return null
        if (month !in 1..12 || day !in 1..31) return null
        return Triple(year, month, day)
    }

    private fun birthdayMatches(parsed: Triple<Int?, Int, Int>, year: Int, month: Int, day: Int): Boolean {
        val (_, bMonth, bDay) = parsed
        if (bMonth == 2 && bDay == 29 && !isLeapYear(year)) {
            return month == 2 && day == 28
        }
        return bMonth == month && bDay == day
    }

    private fun computeAgeTurning(birthYear: Int?, currentYear: Int): Int? {
        if (birthYear == null || birthYear < 1900 || birthYear >= currentYear) return null
        return currentYear - birthYear
    }

    fun isBirthdayToday(
        dateOfBirth: String?,
        dateMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        val parsed = parseBirthDate(dateOfBirth) ?: return false
        val cal = Calendar.getInstance().apply { timeInMillis = dateMillis }
        return birthdayMatches(
            parsed = parsed,
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH) + 1,
            day = cal.get(Calendar.DAY_OF_MONTH),
        )
    }

    fun resolveForDate(
        dateMillis: Long,
        userFirstName: String? = null,
        userDateOfBirth: String? = null,
        familyMembers: List<FamilyBirthdayInput> = emptyList(),
        conditions: List<String> = emptyList(),
        medicineNames: List<String> = emptyList(),
        region: SpecialDayRegion = SpecialDayRegion.AUTO,
        calendarEvents: List<DeviceCalendarEvent> = emptyList(),
        timeZoneId: String = TimeZone.getDefault().id,
        localeCountry: String = Locale.getDefault().country,
    ): SpecialDayEvent? {
        val events = collectAllEventsForDate(
            dateMillis = dateMillis,
            userFirstName = userFirstName,
            userDateOfBirth = userDateOfBirth,
            familyMembers = familyMembers,
            conditions = conditions,
            medicineNames = medicineNames,
            region = region,
            calendarEvents = calendarEvents,
            timeZoneId = timeZoneId,
            localeCountry = localeCountry,
        )
        if (events.isEmpty()) return null
        val sorted = events.sortedByDescending { it.category.priority }
        val primary = sorted.first()
        val secondaryHoliday = sorted.drop(1).firstOrNull {
            it.category == SpecialDayCategory.MAJOR_HOLIDAY || it.category == SpecialDayCategory.NATIONAL_HOLIDAY
        }
        return if (
            secondaryHoliday != null &&
            (primary.category == SpecialDayCategory.USER_BIRTHDAY || primary.category == SpecialDayCategory.FAMILY_BIRTHDAY)
        ) {
            primary.copy(
                shortGreeting = "${primary.shortGreeting} & ${secondaryHoliday.shortGreeting}",
                secondaryTag = "${secondaryHoliday.emoji} ${secondaryHoliday.title}",
                isPublicHolidayClosure = primary.isPublicHolidayClosure || secondaryHoliday.isPublicHolidayClosure,
            )
        } else {
            primary
        }
    }

    fun resolveForDate(
        dateMillis: Long,
        userFirstName: String?,
        userDateOfBirth: String?,
        patients: List<Patient>,
        conditions: List<String>,
        medicines: List<Medicine>,
        region: SpecialDayRegion,
        calendarEvents: List<DeviceCalendarEvent>,
    ): SpecialDayEvent? = resolveForDate(
        dateMillis = dateMillis,
        userFirstName = userFirstName,
        userDateOfBirth = userDateOfBirth,
        familyMembers = patients.map { FamilyBirthdayInput(it.id, it.name, it.dateOfBirth) },
        conditions = conditions,
        medicineNames = medicines.map { listOfNotNull(it.name, it.genericName).joinToString(" ") },
        region = region,
        calendarEvents = calendarEvents,
    )

    fun collectAllEventsForDate(
        dateMillis: Long,
        userFirstName: String? = null,
        userDateOfBirth: String? = null,
        familyMembers: List<FamilyBirthdayInput> = emptyList(),
        conditions: List<String> = emptyList(),
        medicineNames: List<String> = emptyList(),
        region: SpecialDayRegion = SpecialDayRegion.AUTO,
        calendarEvents: List<DeviceCalendarEvent> = emptyList(),
        timeZoneId: String = TimeZone.getDefault().id,
        localeCountry: String = Locale.getDefault().country,
    ): List<SpecialDayEvent> {
        val cal = Calendar.getInstance().apply { timeInMillis = dateMillis }
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1 // 1..12
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val effectiveRegion = resolveEffectiveRegion(region, timeZoneId, localeCountry)
        val safeFirst = userFirstName?.trim()?.split(" ")?.firstOrNull()?.takeIf { it.isNotBlank() }

        val events = mutableListOf<SpecialDayEvent>()

        // 1. User Birthday
        parseBirthDate(userDateOfBirth)?.let { parsed ->
            if (birthdayMatches(parsed, year, month, day)) {
                val age = computeAgeTurning(parsed.first, year)
                val greeting = if (safeFirst != null) "Happy Birthday, $safeFirst" else "Happy Birthday"
                val ageLine = if (age != null) "Wishing you a healthy, joyful year $age." else "Wishing you a bright, healthy year ahead."
                events += SpecialDayEvent(
                    id = "user_birthday_$year",
                    title = "Your Birthday",
                    emoji = "🎂",
                    category = SpecialDayCategory.USER_BIRTHDAY,
                    tone = SpecialDayTone.GOLD,
                    shortGreeting = greeting,
                    bannerMessage = "$ageLine Your birthday is a calm moment to confirm your profile and medicines stay up to date.",
                    notificationBody = "$ageLine Take a minute today to celebrate — and review your health profile whenever you're ready.",
                    action = SpecialDayAction.ANNUAL_CHECKIN,
                    actionLabel = "Annual Health Check-In",
                )
            }
        }

        // 2. Family Hub Birthdays
        familyMembers.forEach { member ->
            val parsed = parseBirthDate(member.dateOfBirth) ?: return@forEach
            if (birthdayMatches(parsed, year, month, day)) {
                val memberFirst = member.name.trim().split(" ").firstOrNull()?.ifBlank { "your loved one" } ?: "your loved one"
                val age = computeAgeTurning(parsed.first, year)
                val pediatricHint = if (age != null && age < 18) " Consider updating $memberFirst's weight for accurate dosing context." else ""
                events += SpecialDayEvent(
                    id = "family_birthday_${member.id}_$year",
                    title = "$memberFirst's Birthday",
                    emoji = "🎉",
                    category = SpecialDayCategory.FAMILY_BIRTHDAY,
                    tone = SpecialDayTone.GOLD,
                    shortGreeting = "$memberFirst's Birthday",
                    bannerMessage = "Happy Birthday to $memberFirst!$pediatricHint",
                    notificationBody = "It's $memberFirst's birthday today!$pediatricHint",
                    action = SpecialDayAction.FAMILY_BIRTHDAY,
                    actionLabel = "Open Family Hub",
                    relatedPatientId = member.id,
                    ageTurning = age,
                )
            }
        }

        // 3. Fixed Global Holidays
        when {
            month == 1 && day == 1 -> events += SpecialDayEvent(
                id = "new_years_day_$year",
                title = "New Year's Day",
                emoji = "✨",
                category = SpecialDayCategory.MAJOR_HOLIDAY,
                tone = SpecialDayTone.SAPPHIRE,
                shortGreeting = "Happy New Year",
                bannerMessage = "Wishing you steady health and calm routines in $year. Note that pharmacies may run reduced hours today.",
                notificationBody = "Happy New Year $year! Start the year strong with steady hydration and on-time doses.",
                isPublicHolidayClosure = true,
                action = SpecialDayAction.INTERACTION_CHECK,
                actionLabel = "Check Interactions",
                actionPrompt = "I'm celebrating New Year's Day. Do any of my current medications have alcohol, meal, or late-night timing precautions?",
            )
            month == 2 && day == 14 -> events += SpecialDayEvent(
                id = "valentines_day_$year",
                title = "Valentine's Day",
                emoji = "❤️",
                category = SpecialDayCategory.CULTURAL_OBSERVANCE,
                tone = SpecialDayTone.CRIMSON,
                shortGreeting = "Happy Valentine's Day",
                bannerMessage = "Caring for your heart and staying consistent with your health is a gift to everyone who loves you.",
                notificationBody = "Happy Valentine's Day! Take a moment for your heart health and check in on someone you care about.",
            )
            month == 3 && day == 8 -> events += SpecialDayEvent(
                id = "womens_day_$year",
                title = "International Women's Day",
                emoji = "💐",
                category = SpecialDayCategory.CULTURAL_OBSERVANCE,
                tone = SpecialDayTone.EMERALD,
                shortGreeting = "International Women's Day",
                bannerMessage = "Celebrating women's health, resilience, and care leadership everywhere today.",
                notificationBody = "Happy International Women's Day! Prioritize your wellness and regular check-ins today.",
            )
            month == 12 && day == 24 -> events += SpecialDayEvent(
                id = "christmas_eve_$year",
                title = "Christmas Eve",
                emoji = "🎄",
                category = SpecialDayCategory.MAJOR_HOLIDAY,
                tone = SpecialDayTone.EMERALD,
                shortGreeting = "Happy Christmas Eve",
                bannerMessage = "Celebrating tonight? Keep medicines on schedule and tap below to review any food or alcohol precautions.",
                notificationBody = "Warm wishes this Christmas Eve! Remember to keep regular dose times steady amid holiday celebrations.",
                action = SpecialDayAction.INTERACTION_CHECK,
                actionLabel = "Holiday Precautions",
                actionPrompt = "It's Christmas Eve and I may eat rich meals or drink alcohol. Do any of my current medications have precautions?",
            )
            month == 12 && day == 25 -> events += SpecialDayEvent(
                id = "christmas_day_$year",
                title = "Christmas Day",
                emoji = "🎄",
                category = SpecialDayCategory.MAJOR_HOLIDAY,
                tone = SpecialDayTone.CRIMSON,
                shortGreeting = "Merry Christmas",
                bannerMessage = "Wishing you peace, warmth, and good health this Christmas. Enjoy the day while keeping essential doses on track.",
                notificationBody = "Merry Christmas${if (safeFirst != null) ", $safeFirst" else ""}! Wishing you warmth, rest, and steady health today.",
                isPublicHolidayClosure = true,
                action = SpecialDayAction.INTERACTION_CHECK,
                actionLabel = "Meal & Timing Tips",
                actionPrompt = "It's Christmas Day. Are there any heavy meal, alcohol, or schedule precautions for my current medications?",
            )
            month == 12 && day == 26 -> events += SpecialDayEvent(
                id = "boxing_day_$year",
                title = "Boxing Day",
                emoji = "🎁",
                category = SpecialDayCategory.MAJOR_HOLIDAY,
                tone = SpecialDayTone.EMERALD,
                shortGreeting = "Happy Boxing Day",
                bannerMessage = "Enjoy a restful Boxing Day. Some clinics and pharmacies may operate on holiday hours today.",
                notificationBody = "Happy Boxing Day! Take time to rest, hydrate, and stay steady with your routine.",
                isPublicHolidayClosure = true,
            )
            month == 12 && day == 31 -> events += SpecialDayEvent(
                id = "new_years_eve_$year",
                title = "New Year's Eve",
                emoji = "🥂",
                category = SpecialDayCategory.MAJOR_HOLIDAY,
                tone = SpecialDayTone.GOLD,
                shortGreeting = "Happy New Year's Eve",
                bannerMessage = "Heading into a late night? Check if any of your medications interact with alcohol or shifted sleep schedules.",
                notificationBody = "Happy New Year's Eve! Celebrate safely and double-check any medication precautions before tonight.",
                action = SpecialDayAction.INTERACTION_CHECK,
                actionLabel = "Safety Check",
                actionPrompt = "It's New Year's Eve and I may stay up late or drink alcohol. Please check precautions for my current medicines.",
            )
        }

        // 4. Movable Global Holidays (Easter, Good Friday, Thanksgiving, Mother's/Father's Day)
        val (easterMonth, easterDay) = computeEasterSunday(year)
        val goodFridayCal = Calendar.getInstance().apply {
            clear()
            set(year, easterMonth - 1, easterDay)
            add(Calendar.DAY_OF_YEAR, -2)
        }
        val gfMonth = goodFridayCal.get(Calendar.MONTH) + 1
        val gfDay = goodFridayCal.get(Calendar.DAY_OF_MONTH)
        if (month == gfMonth && day == gfDay) {
            events += SpecialDayEvent(
                id = "good_friday_$year",
                title = "Good Friday",
                emoji = "🌿",
                category = SpecialDayCategory.MAJOR_HOLIDAY,
                tone = SpecialDayTone.SAPPHIRE,
                shortGreeting = "Good Friday",
                bannerMessage = "Traveling for the long weekend? Double-check your medication travel kit and refill supply.",
                notificationBody = "Good Friday. Clinics and pharmacies may close early today — stay stocked and on schedule.",
                isPublicHolidayClosure = true,
                action = SpecialDayAction.TRAVEL_CHECK,
                actionLabel = "Travel Checklist",
            )
        }
        if (month == easterMonth && day == easterDay) {
            events += SpecialDayEvent(
                id = "easter_sunday_$year",
                title = "Easter Sunday",
                emoji = "🌸",
                category = SpecialDayCategory.MAJOR_HOLIDAY,
                tone = SpecialDayTone.EMERALD,
                shortGreeting = "Happy Easter",
                bannerMessage = "Wishing you renewal, joy, and lasting health this Easter Sunday.",
                notificationBody = "Happy Easter${if (safeFirst != null) ", $safeFirst" else ""}! Enjoy the celebration and keep your daily care steady.",
                isPublicHolidayClosure = true,
                action = SpecialDayAction.TRAVEL_CHECK,
                actionLabel = "Travel Checklist",
            )
        }

        val thanksgivingDay = nthWeekdayOfMonth(year, 11, Calendar.THURSDAY, 4)
        if (month == 11 && day == thanksgivingDay &&
            (effectiveRegion == SpecialDayRegion.US || effectiveRegion == SpecialDayRegion.GLOBAL)
        ) {
            events += SpecialDayEvent(
                id = "thanksgiving_$year",
                title = "Thanksgiving",
                emoji = "🍂",
                category = SpecialDayCategory.MAJOR_HOLIDAY,
                tone = SpecialDayTone.AMBER,
                shortGreeting = "Happy Thanksgiving",
                bannerMessage = "Wishing you gratitude and good health today. Check meal-timing precautions for your medications if feasting.",
                notificationBody = "Happy Thanksgiving! Enjoy the meal and keep medication timing comfortable and steady.",
                isPublicHolidayClosure = true,
                action = SpecialDayAction.INTERACTION_CHECK,
                actionLabel = "Meal Precautions",
                actionPrompt = "I'm having a large Thanksgiving meal. Do any of my medications need special timing with food or alcohol?",
            )
        }

        val mothersDay = nthWeekdayOfMonth(year, 5, Calendar.SUNDAY, 2)
        if (month == 5 && day == mothersDay) {
            events += SpecialDayEvent(
                id = "mothers_day_$year",
                title = "Mother's Day",
                emoji = "🌷",
                category = SpecialDayCategory.CULTURAL_OBSERVANCE,
                tone = SpecialDayTone.CRIMSON,
                shortGreeting = "Happy Mother's Day",
                bannerMessage = "Honoring the mothers and caregivers who keep families healthy every day.",
                notificationBody = "Happy Mother's Day! Celebrate the caregivers in your life today.",
            )
        }

        val fathersDay = nthWeekdayOfMonth(year, 6, Calendar.SUNDAY, 3)
        if (month == 6 && day == fathersDay) {
            events += SpecialDayEvent(
                id = "fathers_day_$year",
                title = "Father's Day",
                emoji = "👔",
                category = SpecialDayCategory.CULTURAL_OBSERVANCE,
                tone = SpecialDayTone.SAPPHIRE,
                shortGreeting = "Happy Father's Day",
                bannerMessage = "Honoring fathers and mentors today — and encouraging steady preventive care.",
                notificationBody = "Happy Father's Day! Wishing strength, balance, and lasting health today.",
            )
        }

        // 5. Regional National Holidays
        when (effectiveRegion) {
            SpecialDayRegion.UG -> {
                val ugHolidays = listOf(
                    Triple(1, 26, "Liberation Day"),
                    Triple(2, 16, "Janani Luwum Day"),
                    Triple(5, 1, "Labour Day"),
                    Triple(6, 3, "Martyrs' Day"),
                    Triple(6, 9, "Heroes' Day"),
                    Triple(10, 9, "Independence Day"),
                )
                ugHolidays.firstOrNull { it.first == month && it.second == day }?.let { (_, _, title) ->
                    events += SpecialDayEvent(
                        id = "ug_${title.lowercase(Locale.ROOT).replace(Regex("[^a-z]+"), "_")}_$year",
                        title = title,
                        emoji = if (title.contains("Independence")) "🇺🇬" else "✨",
                        category = SpecialDayCategory.NATIONAL_HOLIDAY,
                        tone = if (title.contains("Independence")) SpecialDayTone.GOLD else SpecialDayTone.AMBER,
                        shortGreeting = "Happy $title",
                        bannerMessage = "Wishing you a safe and restful $title. Local pharmacies may run reduced hours today.",
                        notificationBody = "Happy $title! Stay hydrated and keep your scheduled doses steady during the holiday.",
                        isPublicHolidayClosure = true,
                        action = if (title.contains("Independence")) SpecialDayAction.TRAVEL_CHECK else SpecialDayAction.NONE,
                        actionLabel = if (title.contains("Independence")) "Travel Checklist" else null,
                    )
                }
            }
            SpecialDayRegion.US -> {
                val mlkDay = nthWeekdayOfMonth(year, 1, Calendar.MONDAY, 3)
                if (month == 1 && day == mlkDay) {
                    events += SpecialDayEvent(
                        id = "us_mlk_$year",
                        title = "MLK Jr. Day",
                        emoji = "🕊️",
                        category = SpecialDayCategory.NATIONAL_HOLIDAY,
                        tone = SpecialDayTone.SAPPHIRE,
                        shortGreeting = "MLK Jr. Day",
                        bannerMessage = "A day of service and reflection. Many pharmacies operate on modified hours today.",
                        notificationBody = "Honoring Dr. Martin Luther King Jr. today. Stay well and on schedule.",
                        isPublicHolidayClosure = true,
                    )
                }
                if (month == 7 && day == 4) {
                    events += SpecialDayEvent(
                        id = "us_independence_$year",
                        title = "Independence Day",
                        emoji = "🎆",
                        category = SpecialDayCategory.NATIONAL_HOLIDAY,
                        tone = SpecialDayTone.SAPPHIRE,
                        shortGreeting = "Happy 4th of July",
                        bannerMessage = "Celebrating safely today? Keep medications out of heat and review alcohol precautions if celebrating.",
                        notificationBody = "Happy Independence Day! Stay hydrated in the heat and keep essential doses on time.",
                        isPublicHolidayClosure = true,
                        action = SpecialDayAction.TRAVEL_CHECK,
                        actionLabel = "Travel Checklist",
                    )
                }
            }
            SpecialDayRegion.UK -> {
                val springBank = lastWeekdayOfMonth(year, 5, Calendar.MONDAY)
                if (month == 5 && day == springBank) {
                    events += SpecialDayEvent(
                        id = "uk_spring_bank_$year",
                        title = "Spring Bank Holiday",
                        emoji = "🌼",
                        category = SpecialDayCategory.NATIONAL_HOLIDAY,
                        tone = SpecialDayTone.EMERALD,
                        shortGreeting = "Spring Bank Holiday",
                        bannerMessage = "Enjoy the bank holiday. Remember some UK pharmacies may run holiday opening hours.",
                        notificationBody = "Happy Spring Bank Holiday! Rest well and keep your medications on track.",
                        isPublicHolidayClosure = true,
                    )
                }
            }
            else -> Unit
        }

        // 6. Lunar Observances (2025-2030 lookup)
        if (RAMADAN_START.any { it.year == year && it.month == month && it.day == day }) {
            events += SpecialDayEvent(
                id = "ramadan_start_$year",
                title = "Ramadan Begins",
                emoji = "🌙",
                category = SpecialDayCategory.CULTURAL_OBSERVANCE,
                tone = SpecialDayTone.EMERALD,
                shortGreeting = "Ramadan Mubarak",
                bannerMessage = "Fasting this month? Ask DawaGPT how to discuss safe dose-timing adjustments with your clinician.",
                notificationBody = "Ramadan Mubarak! If fasting, review medication timing with your doctor or pharmacist.",
                action = SpecialDayAction.INTERACTION_CHECK,
                actionLabel = "Fasting Timing Guide",
                actionPrompt = "Ramadan is beginning and I may fast from dawn to sunset. How should I discuss adjusting my medication schedule with my clinician?",
            )
        }
        if (EID_AL_FITR.any { it.year == year && it.month == month && it.day == day }) {
            events += SpecialDayEvent(
                id = "eid_fitr_$year",
                title = "Eid al-Fitr",
                emoji = "🌙",
                category = SpecialDayCategory.MAJOR_HOLIDAY,
                tone = SpecialDayTone.GOLD,
                shortGreeting = "Eid Mubarak",
                bannerMessage = "Wishing you peace, joy, and good health this Eid al-Fitr. Some pharmacies may observe holiday hours.",
                notificationBody = "Eid Mubarak! Wishing you warmth, celebration, and steady health today.",
                isPublicHolidayClosure = true,
            )
        }
        if (EID_AL_ADHA.any { it.year == year && it.month == month && it.day == day }) {
            events += SpecialDayEvent(
                id = "eid_adha_$year",
                title = "Eid al-Adha",
                emoji = "🌙",
                category = SpecialDayCategory.MAJOR_HOLIDAY,
                tone = SpecialDayTone.GOLD,
                shortGreeting = "Eid al-Adha Mubarak",
                bannerMessage = "Wishing you blessings and lasting wellness this Eid al-Adha.",
                notificationBody = "Eid Mubarak! Enjoy time with loved ones while keeping essential doses on track.",
                isPublicHolidayClosure = true,
            )
        }

        // 7. Condition-Matched Health Awareness Days (quiet, personal only)
        val haystack = (conditions + medicineNames).joinToString(" ").lowercase(Locale.ROOT)
        if (month == 4 && day == 25 && Regex("""malaria|artemether|lumefantrine|coartem|quinine|artesunate""").containsMatchIn(haystack)) {
            events += SpecialDayEvent(
                id = "world_malaria_day_$year",
                title = "World Malaria Day",
                emoji = "🦟",
                category = SpecialDayCategory.HEALTH_AWARENESS,
                tone = SpecialDayTone.EMERALD,
                shortGreeting = "World Malaria Day",
                bannerMessage = "Always complete full antimalarial courses and sleep under a treated net to protect your household.",
                notificationBody = "World Malaria Day: finishing full prescribed courses helps protect you and your community.",
            )
        }
        if (month == 5 && day == 17 && Regex("""hypertension|blood pressure|amlodipine|losartan|lisinopril|atenolol|nifedipine|hydrochlorothiazide""").containsMatchIn(haystack)) {
            events += SpecialDayEvent(
                id = "world_hypertension_day_$year",
                title = "World Hypertension Day",
                emoji = "💓",
                category = SpecialDayCategory.HEALTH_AWARENESS,
                tone = SpecialDayTone.CRIMSON,
                shortGreeting = "World Hypertension Day",
                bannerMessage = "A gentle reminder to check your blood pressure trend and keep daily doses evenly spaced.",
                notificationBody = "World Hypertension Day: consistent daily dosing protects long-term heart and kidney health.",
            )
        }
        if (month == 10 && day == 10 && Regex("""anxiety|depression|mental|sleep|insomnia|sertraline|fluoxetine|escitalopram|amitriptyline""").containsMatchIn(haystack)) {
            events += SpecialDayEvent(
                id = "world_mental_health_day_$year",
                title = "World Mental Health Day",
                emoji = "🧠",
                category = SpecialDayCategory.HEALTH_AWARENESS,
                tone = SpecialDayTone.SAPPHIRE,
                shortGreeting = "World Mental Health Day",
                bannerMessage = "Pause for three slow breaths today — steady rest, hydration, and medication consistency all support calm.",
                notificationBody = "World Mental Health Day: be kind to yourself and check in on your mood today.",
            )
        }
        if (month == 11 && day == 14 && Regex("""diabetes|insulin|metformin|glimepiride|gliclazide|empagliflozin|sitagliptin|glucose""").containsMatchIn(haystack)) {
            events += SpecialDayEvent(
                id = "world_diabetes_day_$year",
                title = "World Diabetes Day",
                emoji = "💙",
                category = SpecialDayCategory.HEALTH_AWARENESS,
                tone = SpecialDayTone.SAPPHIRE,
                shortGreeting = "World Diabetes Day",
                bannerMessage = "Consistent meal and medication timing helps keep blood glucose steadier through the day.",
                notificationBody = "World Diabetes Day: small daily habits make a big difference for glucose balance.",
            )
        }

        // 7b. OTA-delivered movable holidays, regional observances, and health campaigns
        for (rule in otaRules) {
            if (rule.month != month || rule.day != day) continue
            if (rule.year != null && rule.year != year) continue
            val regionMatches = rule.region.equals("GLOBAL", ignoreCase = true) ||
                region == SpecialDayRegion.AUTO ||
                rule.region.equals(region.code, ignoreCase = true)
            if (!regionMatches) continue
            val kw = rule.matchKeywordsRegex?.trim()
            if (!kw.isNullOrEmpty()) {
                val matched = runCatching { Regex(kw, RegexOption.IGNORE_CASE).containsMatchIn(haystack) }
                    .getOrDefault(false)
                if (!matched) continue
            }
            val cat = runCatching { SpecialDayCategory.valueOf(rule.category.trim().uppercase(Locale.ROOT)) }
                .getOrDefault(SpecialDayCategory.HEALTH_AWARENESS)
            val tone = runCatching { SpecialDayTone.valueOf(rule.tone.trim().uppercase(Locale.ROOT)) }
                .getOrDefault(SpecialDayTone.SAPPHIRE)
            events += SpecialDayEvent(
                id = "${rule.id}_$year",
                title = rule.title,
                emoji = rule.emoji,
                category = cat,
                tone = tone,
                shortGreeting = rule.shortGreeting,
                bannerMessage = rule.bannerMessage,
                notificationBody = rule.notificationBody,
                isPublicHolidayClosure = rule.isPublicHolidayClosure,
            )
        }

        // 8. Opt-in Device Calendar Events (local on-device only)
        calendarEvents.forEachIndexed { idx, calEv ->
            val evCal = Calendar.getInstance().apply { timeInMillis = calEv.startMillis }
            if (evCal.get(Calendar.YEAR) == year &&
                evCal.get(Calendar.MONTH) + 1 == month &&
                evCal.get(Calendar.DAY_OF_MONTH) == day
            ) {
                val cleanTitle = calEv.title.trim()
                if (cleanTitle.isNotEmpty()) {
                    events += SpecialDayEvent(
                        id = "cal_${idx}_${year}_${month}_$day",
                        title = cleanTitle,
                        emoji = if (cleanTitle.contains("birthday", ignoreCase = true)) "🎂" else "📅",
                        category = SpecialDayCategory.CALENDAR_EVENT,
                        tone = SpecialDayTone.AMBER,
                        shortGreeting = cleanTitle,
                        bannerMessage = "From your local calendar: $cleanTitle. Stay steady with your care routine today.",
                        notificationBody = "Reminder from your calendar: $cleanTitle.",
                        isPublicHolidayClosure = cleanTitle.contains("holiday", ignoreCase = true),
                    )
                }
            }
        }

        return events
    }

    /**
     * Looks ahead 1..5 days for the nearest public holiday closure and checks if any active
     * medication's remaining supply could run out before or shortly after the holiday.
     */
    fun computeHolidayRefillAdvisory(
        nowMillis: Long,
        medicines: List<Medicine>,
        reminders: List<Reminder>,
        region: SpecialDayRegion = SpecialDayRegion.AUTO,
        calendarEvents: List<DeviceCalendarEvent> = emptyList(),
        lookaheadDays: Int = 5,
    ): HolidayRefillAdvisory? {
        if (medicines.isEmpty()) return null
        val base = Calendar.getInstance().apply { timeInMillis = nowMillis }
        var upcomingHoliday: Pair<Int, SpecialDayEvent>? = null

        for (offset in 1..lookaheadDays) {
            val probe = (base.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
            val dayEvents = collectAllEventsForDate(
                dateMillis = probe.timeInMillis,
                region = region,
                calendarEvents = calendarEvents,
            )
            val closure = dayEvents.firstOrNull { it.isPublicHolidayClosure }
            if (closure != null) {
                upcomingHoliday = offset to closure
                break
            }
        }

        val (daysUntil, holiday) = upcomingHoliday ?: return null
        val threshold = daysUntil + 2
        val affected = medicines.mapNotNull { med ->
            val status = ScheduleLogic.calculateRefillStatus(med, reminders) ?: return@mapNotNull null
            if (status.daysRemaining <= threshold) med.name else null
        }.distinct()

        if (affected.isEmpty()) return null
        return HolidayRefillAdvisory(
            holidayTitle = holiday.title,
            holidayEmoji = holiday.emoji,
            daysUntilHoliday = daysUntil,
            affectedMedicines = affected,
        )
    }
}
