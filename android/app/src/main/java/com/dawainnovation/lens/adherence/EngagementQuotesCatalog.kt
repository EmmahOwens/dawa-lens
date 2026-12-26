package com.dawainnovation.lens.adherence

import android.content.Context
import com.dawainnovation.lens.core.ota.OtaAssetStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Calendar
import java.util.TimeZone
import kotlin.random.Random

@Serializable
data class EngagementQuotesOtaPayload(
    val daily: List<String>? = null,
    val hydration: List<String>? = null,
    val movement: List<String>? = null,
    val outdoorReset: List<String>? = null,
    val nutrition: List<String>? = null,
    val eyeRest: List<String>? = null,
    val mindfulness: List<String>? = null,
    val windDown: List<String>? = null,
    val eveningCheckIn: List<String>? = null,
    val weeklySummary: List<String>? = null,
    val encouragement: List<String>? = null,
    val skipEncouragement: List<String>? = null,
)

/**
 * Deterministic calendar-day quote & engagement message rotation engine matching
 * `src/services/quotesService.ts`, `src/data/engagementQuotes.ts`, and `src/data/quotesData.ts`.
 * Anchored to Jan 1, 2026 UTC so quotes advance smoothly without repeating or drifting.
 */
object EngagementQuotesCatalog {

    private val ANCHOR_UTC_MS: Long = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        set(2026, Calendar.JANUARY, 1, 0, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private const val DAY_MS = 86_400_000L

    private fun dayOffset(dateMillis: Long): Long {
        val local = Calendar.getInstance().apply { timeInMillis = dateMillis }
        val utcDay = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        return (utcDay - ANCHOR_UTC_MS) / DAY_MS
    }

    private fun pickByOffset(list: List<String>, offset: Long): String {
        if (list.isEmpty()) return ""
        val idx = (((offset % list.size) + list.size) % list.size).toInt()
        return list[idx]
    }

    private val DAILY_HEALTH_QUOTES = listOf(
        "💊 Consistency turns small daily doses into lasting health.",
        "🌟 Taking your medication on time protects both today's energy and tomorrow's recovery.",
        "💪 Every completed dose strengthens your treatment's effectiveness and resilience.",
        "🥗 Pairing medication with clean water and balanced meals supports gentler absorption.",
        "🛡️ Completing full antibiotic and antimalarial courses protects you and your community.",
        "🌅 A steady morning routine removes the mental weight of remembering your care.",
        "❤️ Caring for your daily health is one of the kindest investments you can make.",
        "🧠 Clear schedules help calm stress and let your body focus on healing.",
        "✨ Progress in health is built on patient, repeatable habits—one dose at a time.",
        "💧 Clean water, steady rest, and timely treatment work together every day.",
        "🌿 Listen to your body today: note how your energy, sleep, and mood respond.",
        "⏳ Timing matters—spacing doses evenly keeps medicine levels safe and effective.",
        "🌟 Your future self will thank you for the discipline you practice today.",
        "🩺 Small daily check-ins help your doctor tailor care more accurately to you.",
        "☀️ Start today with gratitude for every step your body takes toward balance.",
        "💎 Protecting your adherence streak protects your long-term vitality.",
        "🚶 Gentle movement after meals supports circulation and healthy digestion.",
        "🧘 Slow, steady breathing helps lower tension and stabilize your resting rhythm.",
        "📚 Understanding why you take each medicine makes staying on track easier.",
        "🤝 Healing flourishes when you feel supported—check in on a loved one today too.",
        "🌙 Quality sleep is when your body repairs tissue and restores immune strength.",
        "💊 Keep medicines in a cool, dry place away from direct sunlight and humidity.",
        "🌟 Every on-time check-in builds reliable data for healthier clinical decisions.",
        "🎯 Focus on today's scheduled doses—steady consistency always beats perfection.",
        "❤️ Your health journey is unique; honor your pace while staying consistent.",
        "🥤 Always swallow tablets upright with plenty of plain water unless directed otherwise.",
        "🌿 Balanced nutrition fuels recovery alongside your prescribed treatment plan.",
        "✨ Celebrating small milestones keeps healthy routines joyful and sustainable.",
        "🛡️ Double-check refills early so you never face an unexpected gap in treatment.",
        "🌞 Fresh air and natural daylight help anchor your circadian clock and sleep cycle.",
    )

    private val HYDRATION_MESSAGES = listOf(
        "💧 Water break! Hydration keeps your kidneys happy and your energy high.",
        "🚰 Give your kidneys a helping hand — a refreshing glass of water keeps waste filtration smooth.",
        "💧 Sip some water! It helps your medication dissolve and absorb better into your system.",
        "🌊 Stay ahead of dehydration! Your kidneys rely on steady fluid balance to protect your body.",
        "💊 Pairing water with your medication protects your stomach lining and speeds absorption.",
        "⚡ Feeling tired? Before reaching for sugar or caffeine, rehydrate your cells with pure water.",
        "💧 Quick water break! Your brain and body both need fluid to stay sharp and alert.",
        "🧠 Your brain is over 70% water. Feed it hydration for focus and clear thinking.",
        "💧 Hydration cushions your joints and keeps spinal cartilage flexible and comfortable.",
        "🌅 Good morning! Rehydrate your system with water to kickstart your metabolism for the day.",
        "☀️ Midday hydration check: take a calm pause and enjoy a tall glass of clean water.",
        "🌤️ Afternoon hydration reminder: recharge your focus with fresh water instead of extra caffeine.",
        "🌇 Evening water pause: sip lightly to stay hydrated without disturbing restful sleep.",
        "💧 Headache creeping in? Drink a full glass of water first — dehydration is a common trigger.",
        "❤️ Drinking water helps maintain healthy blood volume, easing the workload on your heart.",
        "💧 Water keeps natural filtration pathways in your kidneys and liver flowing freely.",
        "🥤 Water ensures pills travel smoothly without irritating sensitive throat tissue.",
        "✨ Brain fog? A cool glass of water often restores clarity faster than a screen break.",
        "💧 Even mild dehydration affects energy, attention span, and mood—drink up!",
        "🌿 Water supports digestion, circulation, and smooth nutrient absorption after meals.",
        "💧 Help your medication do its best work by giving your cells steady fluid balance.",
        "🚰 Drink a crisp glass of water! Gentle hydration prevents strain throughout your day.",
        "💧 Hydration pause: take three slow deep breaths, drink a glass of water, and return refreshed.",
        "🍋 Tip: add a slice of lemon, lime, or cucumber to keep daily hydration refreshing.",
        "💧 Prevent sluggish digestion by sipping clean, room-temperature water steadily.",
        "🏃 Hydrated muscles contract efficiently and recover faster after daily movement.",
        "💧 Flush out metabolic waste naturally with a refreshing glass of clean water.",
        "✨ Steady water intake helps keep skin supple and supports natural temperature balance.",
        "💊 A full glass of water with doses optimizes how your body processes medication.",
        "🌊 Keep your fluid levels steady—your kidneys, heart, and focus will all thank you.",
    )

    private val MOVEMENT_MESSAGES = listOf(
        "🚶 Time to move! Stand up, stretch your shoulders, and get your blood circulating.",
        "🧘 Roll your shoulders back, uncross your legs, and lengthen your spine for 60 seconds.",
        "🚶 A brief 2-minute walk improves circulation and eases lower back stiffness.",
        "💪 Shake out your wrists, stretch your neck gently, and reset your seated posture.",
        "🌿 Movement helps regulate blood sugar and lifts midday energy naturally.",
        "🚶 Stand up right now—take 20 gentle steps to wake up your leg muscles.",
        "🧘 Open your chest with a gentle doorway stretch to undo screen hunching.",
        "💪 Light calf raises boost venous return and keep tired legs feeling fresh.",
        "🚶 Consistent micro-breaks protect your spine better than one long evening stretch.",
        "✨ Gentle movement releases endorphins that brighten mood and lower tension.",
        "🌿 Walk to grab a glass of water—combine hydration with a posture reset.",
        "💪 Gently tilt your ear toward each shoulder for 15 seconds to ease neck strain.",
        "🚶 Keep joints lubricated with a quick round of ankle circles and shoulder rolls.",
        "🧘 Notice your posture: feet flat, jaw relaxed, shoulders soft and low.",
        "☀️ Step around for 90 seconds to recharge circulation and mental clarity.",
        "💪 Strong daily habits are built one small movement break at a time.",
        "🚶 Take a slow stretch break away from your chair to refresh focus.",
        "🌿 Gentle torso twists loosen spinal tension after extended sitting.",
        "✨ Give your hips a break by standing tall and shifting weight smoothly.",
        "🚶 Motion is lotion for joints—enjoy a calm two-minute walk right now.",
        "💪 Unclench your hands, roll your wrists, and relax your upper back.",
        "🧘 Drop your shoulders away from your ears and take a tall, confident stance.",
        "🚶 Steady light activity supports cardiovascular health alongside your care plan.",
        "🌿 A quick posture reset eases fatigue and helps you breathe more deeply.",
    )

    private val OUTDOOR_RESET_MESSAGES = listOf(
        "☀️ Daylight pause: step outside or by a window for fresh air and natural sunlight.",
        "🌤️ Five minutes of morning daylight helps lock in healthy sleep hormones tonight.",
        "🌿 Fresh outdoor air clears mental fog and gently refreshes your mood.",
        "☀️ Look out toward the horizon or sky to rest tired indoor focus.",
        "🍃 Open a window briefly to circulate clean air and brighten your workspace.",
        "🌤️ Natural light signals your circadian clock to stay alert now and sleepy later.",
        "🌿 Pause outside for a slow breath—notice the warmth, breeze, and open space.",
        "☀️ A quick sunlight break supports natural mood balance and alertness.",
        "🍃 Give your lungs a deeper breath of crisp outdoor air right now.",
        "🌤️ Stepping away from artificial lighting restores calm visual energy.",
        "🌿 Nature cues reduce stress hormones quickly—glance at trees or sky for a minute.",
        "☀️ Natural daytime light makes falling asleep at night noticeably easier.",
        "🍃 Take three slow breaths near an open window to reset midday tension.",
        "🌤️ Fresh air and brief daylight lift fatigue better than scrolling your phone.",
        "🌿 Reconnect with the rhythm of the day—feel the light and stretch gently.",
        "☀️ A brief outdoor check-in supports steady energy through the afternoon.",
        "🍃 Let cool air brush your face for a quick, natural mental refresh.",
        "🌤️ Balance indoor focus with a calm two-minute horizon and daylight break.",
        "🌿 Step near greenery or sunlight and notice one relaxing detail around you.",
        "☀️ Bright morning skies help set steady energy and focus all day long.",
        "🍃 Refresh your senses outside for just sixty seconds before continuing.",
        "🌤️ Daylight reminders keep your body clock aligned with healthy rest.",
        "🌿 Brief fresh-air breaks protect calm energy and keep tension from building.",
        "☀️ Take in a moment of sunlight and recharge for the next part of your day.",
    )

    private val NUTRITION_MESSAGES = listOf(
        "🥗 Fuel your body: nourish your cells with wholesome, colorful foods today.",
        "🍲 Pair midday medications with balanced food if your label advises taking with meals.",
        "🥗 Include leafy greens, beans, or fresh fruit to support steady micronutrient levels.",
        "🍚 Whole grains and fiber help keep blood sugar steady and afternoon energy smooth.",
        "🥑 Healthy fats aid absorption of fat-soluble medicines and vitamins.",
        "🥗 Remember to check food-drug timing—space dairy or iron from sensitive antibiotics.",
        "🍲 Eating slowly supports gentle digestion and reduces stomach irritation.",
        "🍌 Potassium-rich staples like matooke or bananas support healthy muscle function.",
        "🥗 Balanced protein at lunch helps prevent the late-afternoon energy crash.",
        "💧 Sip clean water with your meal to stay hydrated and aid digestion.",
        "🍲 Warm, nourishing meals help protect your stomach lining during treatment.",
        "🥗 Keep colorful vegetables on half your plate for natural antioxidants.",
        "🥜 Groundnuts, beans, and silverfish add lasting strength to everyday meals.",
        "🥗 Avoid skipping meals when taking medications that require food for comfort.",
        "🍵 Check herbal teas or citrus juices against your active meds in Interactions Guard.",
        "🍲 A calm, mindful lunch lowers stress and improves how well you digest food.",
        "🥗 Mindful portions keep afternoon focus crisp and prevent sluggishness.",
        "🥬 Consistent daily greens matter especially if you take blood-thinning medications.",
        "🥗 Choose fresh whole foods over heavily salted snacks to support blood pressure.",
        "🍲 Nourishing your body well helps every prescribed treatment work at its best.",
        "🥗 Log today's meal in Wellness Hub to track how food connects with how you feel.",
        "🍌 Fresh fruit makes a gentle, hydrating afternoon bridge between meals.",
        "🍲 Listen to hunger and fullness cues—fuel steadily for lasting stamina.",
        "🥗 Clean water and balanced local staples are powerful everyday medicine.",
    )

    private val EYE_REST_MESSAGES = listOf(
        "👁️ 20-20-20 Eye break: look 20 feet away for 20 seconds to ease digital eye strain.",
        "👀 Blink slowly ten times to refresh the natural tear film across your eyes.",
        "👁️ Soften your gaze toward a distant wall or window—give focusing muscles a rest.",
        "😌 Close your eyes gently for 20 seconds and let light pressure fade away.",
        "👁️ Check your screen brightness so it matches the surrounding room light.",
        "👀 Drop your jaw, soften your brow, and look far across the room for 20 seconds.",
        "👁️ Screens cut blink rate in half—take a mindful blink reset right now.",
        "😌 Cup warm palms lightly over closed eyes for 15 seconds to soothe tension.",
        "👁️ Shift focus from near to far to prevent tired headaches this afternoon.",
        "👀 Keep your phone or monitor roughly arm's length away for easier viewing.",
        "👁️ Relax your eyes—look at the farthest point visible for twenty calm seconds.",
        "😌 Rest your optic nerves now so your eyes stay comfortable into the evening.",
        "👁️ Clear vision starts with regular tiny pauses throughout busy screen hours.",
        "👀 Blink deliberately and relax your eyelids while taking one deep exhale.",
        "👁️ Twenty seconds of distant gazing eases eye fatigue quickly and naturally.",
        "😌 Unfurrow your forehead and let your eyes soften away from bright pixels.",
        "👁️ Pair your 20-20-20 break with a sip of water for a full focus reset.",
        "👀 Look left, right, up, and down gently with eyes relaxed to stretch eye muscles.",
        "👁️ Small visual breaks protect evening sleep quality and reduce tension headaches.",
        "😌 Rest your eyes from close-up reading and admire something calm in the distance.",
        "👁️ Give tired ciliary muscles 20 seconds off duty—they work hard all day.",
        "👀 Adjust text size upward if you notice squinting—your eyes deserve ease.",
        "👁️ A calm eye break clears mental fatigue along with visual dryness.",
        "😌 Pause screens for 20 seconds, breathe out slowly, and return refreshed.",
    )

    private val MINDFULNESS_MESSAGES = listOf(
        "🧘 Mindful pause: close your eyes, drop your shoulders, and take three deep breaths.",
        "🌿 Try 4-7-8 breathing: inhale 4s, hold 7s, exhale slowly for 8s to calm your nerves.",
        "🧘 Release tension in your jaw, neck, and hands—you are safe to soften for a moment.",
        "✨ Box breath reset: inhale 4s, hold 4s, exhale 4s, pause 4s for steady clarity.",
        "🌿 Notice one thing you are grateful for today—calm gratitude lowers stress.",
        "🧘 Slow exhales signal your nervous system to relax and steady your heart rate.",
        "✨ Check in gently: how are your mood and energy feeling right now?",
        "🌿 Let go of rushing for sixty seconds—unhurried presence restores focus.",
        "🧘 Rest one hand on your belly and feel it gently rise as you breathe in.",
        "✨ Forgive any small slip today and return calmly to the present moment.",
        "🌿 A quiet pause helps steady blood pressure and protects emotional resilience.",
        "🧘 Uncross your shoulders and take one long, audible sigh of relief.",
        "✨ Calm minds remember routines better and navigate health challenges steadily.",
        "🌿 Give yourself credit for every thoughtful choice you have made today.",
        "🧘 Three mindful breaths take less than a minute and shift your entire afternoon.",
        "✨ Soften your shoulders and let the noise of the day settle for a brief moment.",
        "🌿 Steady breathing helps reduce headaches, restlessness, and afternoon tension.",
        "🧘 You are doing well—pause, breathe deeply, and move forward with calm energy.",
        "✨ Quiet attention to how you feel helps you spot symptoms and progress early.",
        "🌿 Release tight posture, exhale completely, and welcome a clearer headspace.",
        "🧘 Let your next exhale be two counts longer than your inhale.",
        "✨ A minute of stillness can recharge patience for the rest of your evening.",
        "🌿 Stay grounded in what you can care for today—one calm step at a time.",
        "🧘 Breathe in steady calm, breathe out leftover stress from the morning.",
    )

    private val WIND_DOWN_MESSAGES = listOf(
        "🌙 Wind-down time: dim bright screens, relax your muscles, and prepare for restful sleep.",
        "😴 Lower screen brightness tonight so your body can release natural sleep melatonin.",
        "🌙 Check that evening doses are logged before heading off to rest.",
        "✨ A calm 30-minute wind-down helps your body repair cells overnight.",
        "🌙 Keep a glass of water by your bed for gentle morning hydration.",
        "😴 Release tomorrow's to-do list onto paper so your mind can rest peacefully.",
        "🌙 Slow down your breathing tonight—let your shoulders sink into stillness.",
        "✨ Consistent bedtimes support immune strength, mood stability, and sharper focus.",
        "🌙 Avoid heavy caffeine or harsh overhead lighting during this quiet hour.",
        "😴 You cared for yourself today—allow your body the deep sleep it deserves.",
        "🌙 Log how you felt today in Wellness Hub so your health trends stay rich.",
        "✨ Quiet, cool, and dimly lit spaces guide the brain smoothly into deep sleep.",
        "🌙 Stretch your neck and calves lightly to release lingering tension from the day.",
        "😴 Restorative sleep amplifies every healthy habit you practiced today.",
        "🌙 Put devices aside soon and enjoy a peaceful, screen-free bedtime ritual.",
        "✨ Check your next morning alarm is set so you can sleep without worrying.",
        "🌙 Tomorrow is a fresh page—rest calmly knowing today's care is handled.",
        "😴 Deep rest rebuilds energy, steady mood, and mental clarity for tomorrow.",
        "🌙 Let soft darkness and calm breathing signal that today is complete.",
        "✨ Keep your bedside uncluttered and peaceful for deeper overnight rest.",
        "🌙 Thank your body for carrying you through today—good night and sleep well.",
        "😴 Gentle evening routines make waking up refreshed noticeably easier.",
        "🌙 Dim the lights, relax your jaw, and invite peaceful, restorative sleep.",
        "✨ Take three slow breaths before closing your eyes—you earned this rest.",
    )

    private val EVENING_CHECKIN_MESSAGES = listOf(
        "🌙 Have you logged all your medications today? A quick check keeps your streak intact.",
        "✨ Evening check-in: confirm any remaining scheduled doses before winding down.",
        "🌙 Taking a moment now to verify your daily log keeps your Care Report accurate.",
        "💊 Double-check tonight's doses so your overnight treatment stays steady.",
        "🌙 How did today's routine feel? Log a quick check-in before you sleep.",
        "✨ Confirming completed doses tonight brings peace of mind for tomorrow.",
        "🌙 Evening reminder: check your pill stock if any medicine is running low.",
        "💊 Finished today's schedule? Celebrate another step toward lasting health!",
        "🌙 Quick pause: review any skipped or delayed doses and stay gently consistent.",
        "✨ Evening check-in keeps your 7-day adherence insight accurate and helpful.",
        "🌙 Before bedtime, make sure all evening medications are safely logged.",
        "💊 A peaceful night starts with knowing your care routine is complete.",
        "🌙 Check in for family profiles too if you help care for someone tonight.",
        "✨ Consistent evening reviews turn health tracking into an effortless habit.",
        "🌙 Log any symptoms or side effects noticed today inside Wellness Hub.",
        "💊 Keep tomorrow morning's medicines ready in a cool, visible spot.",
        "🌙 Another day of caring for your health—take ten seconds to confirm your log.",
        "✨ Checking off tonight's doses helps protect your hard-earned adherence streak.",
        "🌙 Reflect briefly on what helped your routine flow smoothly today.",
        "💊 Almost done for the day—verify your evening reminder status right now.",
        "🌙 Accurate logs empower your doctor with clear, reliable trends at visits.",
        "✨ Evening check-in: steady follow-through is the quiet heart of great care.",
        "🌙 Take a calm breath, confirm tonight's meds, and prepare for restful sleep.",
        "💊 Great work today! Tap to check off any remaining doses before bedtime.",
    )

    private val WEEKLY_SUMMARY_MESSAGES = listOf(
        "📊 Your weekly adherence summary is ready! Tap to review your 7-day progress.",
        "📈 See how your mood, energy, and dose consistency aligned this past week.",
        "📊 Sunday health review: check your adherence score and celebrate your wins!",
        "🌟 Another week in the books—tap to inspect your Care Report and insights.",
        "📊 Review any missed slots from this week to fine-tune next week's timings.",
        "📈 Fresh 7-day trends are ready to share with your doctor or caregiver.",
        "📊 Stay ahead of refills—review your weekly stock & adherence summary now.",
        "🌟 Consistency adds up fast! Tap to see your weekly medication momentum.",
        "📊 Compare this week's vitality trends with your daily medication habits.",
        "📈 Weekly check-in: export a doctor-ready Care Report whenever you need it.",
        "📊 Small tweaks today make next week smoother—view your 7-day recap.",
        "🌟 Celebrate every dose taken on time this week inside your History & Report.",
    )

    private val ENCOURAGEMENT_QUOTES = listOf(
        "💊 Dose logged! Consistency is your superpower.",
        "🌟 Great job staying on track with your treatment today!",
        "💪 Every on-time dose strengthens your body's recovery.",
        "✨ Well done! Your future self appreciates this steady care.",
        "❤️ Nice work taking care of your health right on schedule.",
        "🏆 Logged! One more solid step toward lasting wellness.",
        "🌿 Smoothly done—don't forget a refreshing sip of clean water.",
        "🎯 Right on track! Small daily wins build big health outcomes.",
        "💎 Consistency beats perfection—proud of your follow-through!",
        "☀️ Great rhythm! Keep caring for your energy one dose at a time.",
        "🚀 Logged and counted toward your adherence streak!",
        "🛡️ Timely care keeps your treatment working safely and steadily.",
    )

    private val SKIP_ENCOURAGEMENT_QUOTES = listOf(
        "💛 Dose marked skipped. Avoid doubling your next dose unless your doctor advises it—pick right back up at the next scheduled window.",
        "🌿 Thanks for logging honestly. One skipped dose doesn't undo your progress; stay steady for your next reminder.",
        "🩺 Logged as skipped. Never take two doses together to make up for a missed one unless your clinician tells you to.",
        "✨ Keeping an accurate log matters. Take a breath, stay hydrated, and we'll check in for your next scheduled dose.",
        "💙 No judgment here—consistency is built over time. Resume your normal schedule at the next dose time.",
        "📋 Skipped dose recorded for your care history. If side effects or timing made this dose hard, mention it at your next clinic visit.",
        "🌤️ One pause doesn't break your routine. Keep your next dose time in sight and avoid doubling up.",
        "🤝 Honesty helps you and your care team. Stick to your regular schedule for the upcoming dose.",
        "🧭 Noted as skipped. Check your medication leaflet or pharmacist if you're unsure about timing before the next dose.",
        "💧 Logged. Drink a glass of water, rest gently, and we'll remind you at your next scheduled time.",
        "🌱 Progress isn't all-or-nothing. Returning calmly to your next dose is what keeps care on track.",
        "🛡️ Dose skipped and tracked safely. Do not double the next dose unless specifically instructed by a healthcare provider.",
        "⏱️ Recorded! If you skip doses often, consider adjusting your reminder time in Reminders so it fits your day better.",
        "💚 Thanks for keeping your log accurate—your health report is stronger when every dose decision is captured.",
        "🌟 Reset gently. Tomorrow and your next scheduled window are fresh opportunities to keep your rhythm steady.",
        "📌 Skipped dose saved. Stay attentive to how you feel today and reach out to a pharmacist if you have any concerns.",
    )

    const val OTA_ASSET_PATH = "data/engagement_quotes.json"

    private val otaJson = Json { ignoreUnknownKeys = true; isLenient = true }

    @Volatile
    private var otaOverride: EngagementQuotesOtaPayload? = null

    fun loadOtaOverrides(context: Context) {
        if (!OtaAssetStore.hasOtaOverride(context, OTA_ASSET_PATH)) {
            otaOverride = null
            return
        }
        runCatching {
            val raw = OtaAssetStore.readTextAsset(context, OTA_ASSET_PATH)
            otaOverride = otaJson.decodeFromString<EngagementQuotesOtaPayload>(raw)
        }.onFailure {
            OtaAssetStore.clearCorruptOverride(context, OTA_ASSET_PATH)
            otaOverride = null
        }
    }

    fun invalidateOtaOverrides() {
        otaOverride = null
    }

    private fun resolveList(override: List<String>?, fallback: List<String>): List<String> =
        override?.takeIf { it.isNotEmpty() } ?: fallback

    private var lastSkipIdx = -1

    fun getDailyQuote(dateMillis: Long = System.currentTimeMillis()): String =
        pickByOffset(resolveList(otaOverride?.daily, DAILY_HEALTH_QUOTES), dayOffset(dateMillis))

    fun getHydrationQuote(dateMillis: Long = System.currentTimeMillis(), slotIndex: Int = 0): String =
        pickByOffset(resolveList(otaOverride?.hydration, HYDRATION_MESSAGES), dayOffset(dateMillis) * 6L + slotIndex)

    fun getMovementQuote(dateMillis: Long = System.currentTimeMillis()): String =
        pickByOffset(resolveList(otaOverride?.movement, MOVEMENT_MESSAGES), dayOffset(dateMillis))

    fun getOutdoorResetQuote(dateMillis: Long = System.currentTimeMillis()): String =
        pickByOffset(resolveList(otaOverride?.outdoorReset, OUTDOOR_RESET_MESSAGES), dayOffset(dateMillis))

    fun getNutritionQuote(dateMillis: Long = System.currentTimeMillis()): String =
        pickByOffset(resolveList(otaOverride?.nutrition, NUTRITION_MESSAGES), dayOffset(dateMillis))

    fun getEyeRestQuote(dateMillis: Long = System.currentTimeMillis()): String =
        pickByOffset(resolveList(otaOverride?.eyeRest, EYE_REST_MESSAGES), dayOffset(dateMillis))

    fun getMindfulnessQuote(dateMillis: Long = System.currentTimeMillis()): String =
        pickByOffset(resolveList(otaOverride?.mindfulness, MINDFULNESS_MESSAGES), dayOffset(dateMillis))

    fun getWindDownQuote(dateMillis: Long = System.currentTimeMillis()): String =
        pickByOffset(resolveList(otaOverride?.windDown, WIND_DOWN_MESSAGES), dayOffset(dateMillis))

    fun getEveningCheckInQuote(dateMillis: Long = System.currentTimeMillis()): String =
        pickByOffset(resolveList(otaOverride?.eveningCheckIn, EVENING_CHECKIN_MESSAGES), dayOffset(dateMillis))

    fun getWeeklySummaryQuote(dateMillis: Long = System.currentTimeMillis()): String =
        pickByOffset(resolveList(otaOverride?.weeklySummary, WEEKLY_SUMMARY_MESSAGES), dayOffset(dateMillis) / 7L)

    fun getEncouragementQuote(): String {
        val list = resolveList(otaOverride?.encouragement, ENCOURAGEMENT_QUOTES)
        return list[Random.nextInt(list.size)]
    }

    fun getSkipEncouragementQuote(): String {
        val list = resolveList(otaOverride?.skipEncouragement, SKIP_ENCOURAGEMENT_QUOTES)
        if (list.size <= 1) return list.first()
        var idx = Random.nextInt(list.size)
        var attempts = 0
        while (idx == lastSkipIdx && attempts < 8) {
            idx = Random.nextInt(list.size)
            attempts++
        }
        lastSkipIdx = idx
        return list[idx]
    }
}
