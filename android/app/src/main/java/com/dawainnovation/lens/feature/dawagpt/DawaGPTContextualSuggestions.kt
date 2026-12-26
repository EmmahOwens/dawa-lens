package com.dawainnovation.lens.feature.dawagpt

import android.content.Context
import com.dawainnovation.lens.core.data.model.AIAction
import com.dawainnovation.lens.core.data.model.ChatMessage
import com.dawainnovation.lens.core.data.model.Medicine
import com.dawainnovation.lens.core.ota.OtaAssetStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

@Serializable
data class OtaSuggestionTopic(
    val regex: String,
    val suggestions: List<String>,
)

@Serializable
data class OtaSuggestionsPayload(
    val topics: List<OtaSuggestionTopic> = emptyList(),
)

/**
 * Conversation-aware prompt suggestion engine for DawaGPT (Android Kotlin).
 * Mirrors `server/src/utils/contextualSuggestions.js`:
 * - Extracts entities from the latest turn AND earlier messages (multi-turn carry-over)
 * - Filters generic boilerplate and exact/near-duplicate prompts already asked by the user
 * - Deprioritizes prompts already offered in earlier assistant turns so chips evolve every turn
 */
object DawaGPTContextualSuggestions {

    const val OTA_ASSET_PATH = "data/dawagpt_suggestions.json"

    private val otaJson = Json { ignoreUnknownKeys = true; isLenient = true }

    @Volatile
    private var otaTopics: List<TopicPattern> = emptyList()

    fun loadOtaOverrides(context: Context) {
        if (!OtaAssetStore.hasOtaOverride(context, OTA_ASSET_PATH)) {
            otaTopics = emptyList()
            return
        }
        runCatching {
            val raw = OtaAssetStore.readTextAsset(context, OTA_ASSET_PATH)
            val payload = otaJson.decodeFromString<OtaSuggestionsPayload>(raw)
            otaTopics = payload.topics.mapNotNull { t ->
                val re = runCatching { Regex(t.regex, RegexOption.IGNORE_CASE) }.getOrNull() ?: return@mapNotNull null
                val clean = t.suggestions.filter { it.isNotBlank() }
                if (clean.isEmpty()) null else TopicPattern(re, clean)
            }
        }.onFailure {
            OtaAssetStore.clearCorruptOverride(context, OTA_ASSET_PATH)
            otaTopics = emptyList()
        }
    }

    fun setOtaTopicsForTest(topics: List<OtaSuggestionTopic>) {
        otaTopics = topics.mapNotNull { t ->
            val re = runCatching { Regex(t.regex, RegexOption.IGNORE_CASE) }.getOrNull() ?: return@mapNotNull null
            val clean = t.suggestions.filter { it.isNotBlank() }
            if (clean.isEmpty()) null else TopicPattern(re, clean)
        }
    }

    fun invalidateOtaOverrides() {
        otaTopics = emptyList()
    }

    private val GENERIC_BOILERPLATE_PATTERNS = listOf(
        Regex("^check medications$", RegexOption.IGNORE_CASE),
        Regex("^view reminders$", RegexOption.IGNORE_CASE),
        Regex("^drug safety$", RegexOption.IGNORE_CASE),
        Regex("^try (again|asking again)$", RegexOption.IGNORE_CASE),
        Regex("^how is my pill stock\\??$", RegexOption.IGNORE_CASE),
        Regex("^open (my )?med vault$", RegexOption.IGNORE_CASE),
        Regex("^contact (support|nda)( for uganda)?$", RegexOption.IGNORE_CASE),
        Regex("^open settings$", RegexOption.IGNORE_CASE),
        Regex("^check drug interactions$", RegexOption.IGNORE_CASE),
        Regex("^check my medications$", RegexOption.IGNORE_CASE),
    )

    private val STOP_WORDS = setOf(
        "the", "and", "for", "with", "how", "can", "are", "does", "what", "when",
        "you", "your", "about", "that", "this", "from", "into", "have", "has",
        "any", "take", "taking", "will", "should", "could", "would", "there", "they",
        "them", "their", "too", "also", "more", "safe", "best", "tell", "give",
    )

    private data class TopicPattern(val regex: Regex, val suggestions: List<String>)

    private val SYMPTOM_PATTERNS = listOf(
        TopicPattern(
            Regex("""\b(headache|migraine|omutwe)\b""", RegexOption.IGNORE_CASE),
            listOf(
                "Safe home remedies for headache",
                "Which painkiller is safest for me?",
                "When should I see a doctor?",
                "Could dehydration trigger this headache?",
                "Can my medicines cause headaches?",
                "Safe sleep & rest tips for migraines",
            ),
        ),
        TopicPattern(
            Regex("""\b(fever|temperature|musujja|chills)\b""", RegexOption.IGNORE_CASE),
            listOf(
                "Safe ways to reduce fever",
                "Could this be malaria or infection?",
                "Warning signs that need urgent care",
                "How often can I safely take Paracetamol?",
                "Best hydration tips during a fever",
                "Should I get a malaria test today?",
            ),
        ),
        TopicPattern(
            Regex("""\b(malaria|coartem|artemether|lumefantrine)\b""", RegexOption.IGNORE_CASE),
            listOf(
                "What food to take with Coartem?",
                "What if I vomit my malaria dose?",
                "How long until I feel better?",
                "Common side effects of Coartem",
                "Does G-nut sauce help absorb Coartem?",
                "Warning signs of severe malaria",
            ),
        ),
        TopicPattern(
            Regex("""\b(stomach\s*ache|stomachache|nausea|nauseous|vomit(ing)?|gastritis|ulcer|olubuto)\b""", RegexOption.IGNORE_CASE),
            listOf(
                "Gentle foods that soothe nausea",
                "Which medicines irritate the stomach?",
                "What if I vomit shortly after a dose?",
                "Safe hydration when feeling nauseous",
                "When to consult a doctor for stomach pain",
                "Should I take my pills after eating?",
            ),
        ),
        TopicPattern(
            Regex("""\b(dizzy|dizziness|lightheaded|vertigo)\b""", RegexOption.IGNORE_CASE),
            listOf(
                "Could my medicine cause dizziness?",
                "What should I do right now?",
                "Check my blood pressure trends",
                "Could low fluids or skipped meals cause this?",
                "When is dizziness an urgent warning sign?",
                "Safe foods to steady energy levels",
            ),
        ),
        TopicPattern(
            Regex("""\b(cough|flu|cold|sore throat|congestion|catarrh)\b""", RegexOption.IGNORE_CASE),
            listOf(
                "Soothing drinks for cough and throat",
                "Do cold meds interact with my pills?",
                "How long does this usually last?",
                "Signs I should see a clinician",
                "Rest & steam tips for congestion",
                "Which pain reliever helps a sore throat?",
            ),
        ),
        TopicPattern(
            Regex("""\b(diarrhea|loose stool|dehydration|ors)\b""", RegexOption.IGNORE_CASE),
            listOf(
                "How to prepare ORS at home",
                "Safe foods to eat with diarrhea",
                "When is dehydration an emergency?",
                "Does diarrhea affect pill absorption?",
                "How much fluid should I sip hourly?",
                "Foods and drinks to avoid while recovering",
            ),
        ),
        TopicPattern(
            Regex("""\b(hypertension|high blood pressure|bp|amlodipine|lisinopril|losartan)\b""", RegexOption.IGNORE_CASE),
            listOf(
                "Foods that help manage blood pressure",
                "What if I forget my BP dose?",
                "Common side effects of BP meds",
                "How to track BP readings consistently",
                "Should I avoid high-salt local meals?",
                "Painkillers to be careful with on BP meds",
            ),
        ),
        TopicPattern(
            Regex("""\b(diabetes|blood sugar|metformin|glibenclamide|insulin)\b""", RegexOption.IGNORE_CASE),
            listOf(
                "Signs of low blood sugar (hypo)",
                "Best meal timing for Metformin",
                "Foods to moderate with diabetes",
                "What to do if I miss a diabetes dose?",
                "Safe exercise timing with blood sugar meds",
                "When to check ketones or see a doctor",
            ),
        ),
        TopicPattern(
            Regex("""\b(pregnant|pregnancy|expecting|breastfeeding|nursing)\b""", RegexOption.IGNORE_CASE),
            listOf(
                "Which medicines are safe in pregnancy?",
                "Safe remedies for morning sickness",
                "Consulting NDA pregnancy guidelines",
                "Nutrients to prioritize while expecting",
                "Medications to avoid during breastfeeding",
                "When to call a midwife or obstetrician",
            ),
        ),
        TopicPattern(
            Regex("""\b(allergy|allergic|rash|itching|hives)\b""", RegexOption.IGNORE_CASE),
            listOf(
                "Is this an allergic drug reaction?",
                "Signs of severe anaphylaxis",
                "Safe antihistamine options",
                "Should I pause the suspected medicine?",
                "How to document a drug allergy",
                "Soothing steps for mild skin itching",
            ),
        ),
    )

    private val DIET_PATTERNS = listOf(
        TopicPattern(
            Regex("""\b(alcohol|waragi|beer|wine|spirits|kasese|malwa)\b""", RegexOption.IGNORE_CASE),
            listOf(
                "How long after alcohol can I take meds?",
                "Why is alcohol dangerous with Flagyl?",
                "Check liver safety with Panadol",
                "What if I already had a drink before my dose?",
                "Best hydrating drinks after alcohol",
                "Which antibiotics strictly ban alcohol?",
            ),
        ),
        TopicPattern(
            Regex("""\b(milk|dairy|yogurt|mukene|calcium)\b""", RegexOption.IGNORE_CASE),
            listOf(
                "How many hours to space dairy?",
                "Does milk weaken antibiotics?",
                "Best non-dairy drinks with medicine",
                "Which pills absorb better with milk?",
                "Spacing calcium supplements from doses",
                "Can I take morning pills with tea?",
            ),
        ),
        TopicPattern(
            Regex("""\b(grapefruit|grapefruit juice)\b""", RegexOption.IGNORE_CASE),
            listOf(
                "Why does grapefruit block drug breakdown?",
                "Which medications does it affect?",
                "Safe alternative fruit juices",
                "How long does grapefruit interact?",
                "Are oranges or passion juice safer?",
            ),
        ),
        TopicPattern(
            Regex("""\b(matooke|posho|kalo|g-nut|bushera|food|meal|eat|swallow)\b""", RegexOption.IGNORE_CASE),
            listOf(
                "Should I take my pills before or after meals?",
                "Does G-nut sauce boost absorption?",
                "Best soft foods for swallowing pills",
                "What if I take medicine on an empty stomach?",
                "Tips if pills feel stuck in my throat",
                "Local meals to space from antibiotics",
            ),
        ),
    )

    private val COMMON_DRUGS = listOf(
        "Panadol", "Paracetamol", "Ibuprofen", "Amoxicillin", "Coartem", "Metronidazole",
        "Flagyl", "Metformin", "Ciprofloxacin", "Amlodipine", "Omeprazole", "Diclofenac",
        "Cetirizine", "Azithromycin", "Artemether", "Lumefantrine", "Warfarin", "Aspirin",
    )

    private fun normalizePrompt(value: String): String =
        value.lowercase(Locale.ROOT)
            .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun tokenizePrompt(value: String): Set<String> {
        val norm = normalizePrompt(value)
        if (norm.isEmpty()) return emptySet()
        val parts = norm.split(" ")
        val filtered = parts.filter { it.length >= 3 && it !in STOP_WORDS }.toSet()
        return filtered.ifEmpty { parts.filter { it.length >= 2 }.toSet() }
    }

    internal fun isSimilarPrompt(a: String, b: String, threshold: Double = 0.72): Boolean {
        val normA = normalizePrompt(a)
        val normB = normalizePrompt(b)
        if (normA.isEmpty() || normB.isEmpty()) return false
        if (normA == normB) return true
        if (normA.length >= 12 && normB.length >= 12 && (normA.contains(normB) || normB.contains(normA))) {
            return true
        }
        val setA = tokenizePrompt(normA)
        val setB = tokenizePrompt(normB)
        if (setA.isEmpty() || setB.isEmpty()) return false
        val intersection = setA.count { it in setB }
        val union = setA.size + setB.size - intersection
        return union > 0 && (intersection.toDouble() / union.toDouble()) >= threshold
    }

    private fun isSingleGeneric(suggestion: String): Boolean {
        val trimmed = suggestion.trim()
        if (trimmed.isEmpty()) return true
        return GENERIC_BOILERPLATE_PATTERNS.any { it.matches(trimmed) }
    }

    fun isGenericBoilerplate(suggestions: List<String>): Boolean {
        if (suggestions.isEmpty()) return true
        return suggestions.count { isSingleGeneric(it) } >= 2
    }

    private fun extractMatchedMeds(text: String, medicines: List<Medicine>): List<String> {
        val norm = text.lowercase(Locale.ROOT)
        val matched = mutableListOf<String>()
        for (med in medicines) {
            if (med.name.isNotBlank() && norm.contains(med.name.lowercase(Locale.ROOT))) {
                if (matched.none { it.equals(med.name, ignoreCase = true) }) {
                    matched += med.name
                }
            } else if (!med.genericName.isNullOrBlank() && norm.contains(med.genericName.lowercase(Locale.ROOT))) {
                if (matched.none { it.equals(med.genericName, ignoreCase = true) }) {
                    matched += med.genericName
                }
            }
        }
        for (drug in COMMON_DRUGS) {
            if (norm.contains(drug.lowercase(Locale.ROOT)) && matched.none { it.equals(drug, ignoreCase = true) }) {
                matched += drug
            }
        }
        return matched
    }

    private fun actionSuggestions(action: AIAction?, matchedMeds: List<String>): List<String> {
        val type = action?.type ?: return emptyList()
        val medName = action.payload?.get("medicineName")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: action.payload?.get("name")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: matchedMeds.firstOrNull()
            ?: "my medicine"
        return when (type) {
            "ADD_REMINDER" -> listOf(
                "Set an evening reminder",
                "What food to take with $medName?",
                "Does $medName have side effects?",
                "What if I miss a dose of $medName?",
                "How should I store $medName?",
            )
            "LOG_DOSE" -> listOf(
                "When is my next dose of $medName?",
                "How many doses left in vault?",
                "Side effects to watch after $medName",
                "Can I eat right after $medName?",
                "Log another dose",
            )
            "UPDATE_MEDICINE" -> listOf(
                "How many days supply is $medName?",
                "Set a reminder for $medName",
                "When will I need a refill?",
                "Find nearby NDA pharmacies",
                "Check interactions for $medName",
            )
            "LOG_WELLNESS" -> listOf(
                "Safe remedies to soothe symptoms",
                "When should I see a doctor?",
                "Can I take medication for this?",
                "Summarize my 7-day vitality",
                "Could my medicine be causing this?",
            )
            else -> emptyList()
        }
    }

    private fun queryIntentSuggestions(lastUserMsg: String, combinedNorm: String, matchedMeds: List<String>): List<String> {
        val out = mutableListOf<String>()
        if (Regex("""\b(remind|alarm|schedule)\b""", RegexOption.IGNORE_CASE).containsMatchIn(lastUserMsg)) {
            val med = matchedMeds.firstOrNull() ?: "this medicine"
            out += listOf(
                "What food to take with $med?",
                "What if I miss a dose of $med?",
                "How many days of supply do I have?",
                "Should I space $med from other pills?",
                "Set a refill alert for $med",
            )
        }
        if (Regex("""\b(refill|stock|vault|pill count|supply|doses left|days left)\b""", RegexOption.IGNORE_CASE).containsMatchIn(lastUserMsg)) {
            val med = matchedMeds.firstOrNull() ?: "my meds"
            out += listOf(
                "How many days of $med are left?",
                "Which medicines need restocking?",
                "Set reminder before stock runs out",
                "Find nearby NDA pharmacies",
                "How should I store $med at home?",
            )
        }
        if (matchedMeds.size >= 2 &&
            Regex("""\b(duplicat|same class|same task|taking both|together|interact|conflict)\b""", RegexOption.IGNORE_CASE)
                .containsMatchIn(combinedNorm)
        ) {
            out += listOf(
                "Which is safer: ${matchedMeds[0]} or ${matchedMeds[1]}?",
                "Can I alternate them safely?",
                "How many hours between doses?",
                "Side effects of combining ${matchedMeds[0]} and ${matchedMeds[1]}",
                "When should I check with a pharmacist?",
            )
        }
        return out
    }

    private fun medicationSuggestions(matchedMeds: List<String>, norm: String): List<String> {
        if (matchedMeds.isEmpty()) return emptyList()
        val primary = matchedMeds[0]
        val secondary = matchedMeds.getOrNull(1)
        val foodSet = listOf(
            "Can I take $primary with milk?",
            "What foods should I avoid with $primary?",
            "Should I take $primary with meals?",
            "Is $primary safe with alcohol?",
        )
        val safetySet = listOf(
            "Common side effects of $primary",
            "What if I feel dizzy after $primary?",
            "When to call a doctor for $primary",
            "Warning signs to stop $primary",
        )
        val generalSet = listOf(
            "What foods go well with $primary?",
            "What if I miss a dose of $primary?",
            "Does $primary interact with anything?",
            "Common side effects of $primary",
            "How should I store $primary?",
            "How long does $primary take to work?",
        )
        val out = mutableListOf<String>()
        when {
            Regex("""\b(food|eat|drink|milk|alcohol|matooke|meal)\b""", RegexOption.IGNORE_CASE).containsMatchIn(norm) -> {
                out += foodSet
                out += generalSet
            }
            Regex("""\b(side effect|reaction|danger|safe|harm|bad|dizzy|nausea|vomit)\b""", RegexOption.IGNORE_CASE).containsMatchIn(norm) -> {
                out += safetySet
                out += generalSet
            }
            else -> out += generalSet
        }
        if (secondary != null) {
            out += "Can I take $primary and $secondary together?"
            out += "How to space $primary from $secondary"
        }
        return out
    }

    private fun demographicSuggestions(userAge: Int?, norm: String): List<String> {
        if ((userAge != null && userAge < 12) ||
            Regex("""\b(child|baby|infant|toddler|pediatric)\b""", RegexOption.IGNORE_CASE).containsMatchIn(norm)
        ) {
            return listOf(
                "Chewable medication options",
                "Can I crush tablets in porridge?",
                "Safe drinks for children",
                "How to measure liquid doses accurately",
                "Warning signs in young children",
            )
        }
        if ((userAge != null && userAge >= 65) ||
            Regex("""\b(senior|elderly|grandma|grandpa)\b""", RegexOption.IGNORE_CASE).containsMatchIn(norm)
        ) {
            return listOf(
                "Swallowing tips for seniors",
                "Soothing foods to take with pills",
                "Checking drug interactions",
                "Tips to avoid dizziness when standing",
                "How to keep doses easy to remember",
            )
        }
        return emptyList()
    }

    private fun routeSuggestions(route: String, medicines: List<Medicine>): List<String> {
        val firstMed = medicines.firstOrNull()?.name
        return when {
            route.contains("medvault") -> listOf(
                if (firstMed != null) "How many days of $firstMed do I have left?" else "How many days of meds do I have left?",
                if (firstMed != null) "Refill my $firstMed stock to 30" else "Which medications are low on stock?",
                "Find nearby NDA pharmacies",
                "How to store medicines safely at home",
            )
            route.contains("interactions") -> listOf(
                if (medicines.size >= 2) "Do ${medicines[0].name} and ${medicines[1].name} interact?" else "Does Panadol interact with Ibuprofen?",
                "Is Matooke safe with my meds?",
                "Can I drink alcohol with antibiotics?",
                "Which foods block antibiotic absorption?",
            )
            route.contains("reminders") -> listOf(
                if (firstMed != null) "Add a reminder for $firstMed at 8:00 AM" else "Add a medicine reminder for 8:00 AM",
                "What are my scheduled doses today?",
                "Tips for taking missed doses safely",
                "Best routine for evening medications",
            )
            route.contains("wellness") -> listOf(
                "Log my mood as good and energy high",
                "Safe home remedies for headache",
                "Summarize my 7-day vitality",
                "Could my meds affect my sleep?",
            )
            route.contains("family") -> listOf(
                "Check family medication schedules",
                "Add a family profile",
                "Safe dosing tips for children",
                "Managing elderly parent reminders",
            )
            route.contains("travel") -> listOf(
                "Calculate travel medication supply",
                "Adjusting doses across time zones",
                "Carrying prescriptions through customs",
                "Packing heat-sensitive medicines",
            )
            else -> emptyList()
        }
    }

    fun generate(
        messages: List<ChatMessage> = emptyList(),
        userQuery: String = "",
        assistantText: String = "",
        medicines: List<Medicine> = emptyList(),
        userAge: Int? = null,
        currentRoute: String = "",
        action: AIAction? = null,
        existingSuggestions: List<String> = emptyList(),
    ): List<String> {
        val recent = messages.takeLast(8)
        val lastUserMsg = userQuery.ifBlank {
            recent.lastOrNull { it.role == "user" }?.text.orEmpty()
        }
        val lastAssistantMsg = assistantText.ifBlank {
            recent.lastOrNull { it.role == "assistant" }?.text.orEmpty()
        }

        val askedPrompts = buildList {
            if (userQuery.isNotBlank()) add(userQuery.trim())
            recent.filter { it.role == "user" }.forEach { m ->
                val t = m.text.trim()
                if (t.isNotEmpty()) add(t)
            }
        }

        val lastAssistantIdx = recent.indexOfLast { it.role == "assistant" }
        val previouslyOffered = buildList {
            recent.forEachIndexed { idx, m ->
                if (idx != lastAssistantIdx && m.role == "assistant") {
                    m.suggestions.forEach { s ->
                        if (s.isNotBlank()) add(s.trim())
                    }
                }
            }
        }

        val latestTurnText = "$lastUserMsg $lastAssistantMsg".trim()
        val earlierTurnText = buildList {
            recent.forEachIndexed { idx, m ->
                if (idx == lastAssistantIdx && assistantText.isBlank()) return@forEachIndexed
                val t = m.text.trim()
                if (t.isNotEmpty()) add(t)
            }
        }.joinToString(" ")

        val latestNorm = latestTurnText.lowercase(Locale.ROOT)
        val earlierNorm = earlierTurnText.lowercase(Locale.ROOT)
        val combinedNorm = "$latestNorm $earlierNorm".trim()

        val latestMeds = extractMatchedMeds(latestTurnText, medicines)
        val earlierMeds = extractMatchedMeds(earlierTurnText, medicines)
        val mergedMeds = (latestMeds + earlierMeds).distinctBy { it.lowercase(Locale.ROOT) }

        val pool = mutableListOf<String>()
        existingSuggestions.forEach { s ->
            val trimmed = s.trim()
            if (trimmed.isNotEmpty() && !isSingleGeneric(trimmed)) {
                pool += trimmed
            }
        }
        pool += actionSuggestions(action, mergedMeds)
        pool += queryIntentSuggestions(lastUserMsg, combinedNorm, mergedMeds)

        if (latestMeds.isNotEmpty()) {
            pool += medicationSuggestions(mergedMeds, latestNorm)
        }
        val activeSymptomPatterns = if (otaTopics.isEmpty()) SYMPTOM_PATTERNS else otaTopics + SYMPTOM_PATTERNS
        for (p in activeSymptomPatterns) {
            if (p.regex.containsMatchIn(latestNorm)) pool += p.suggestions
        }
        if (earlierMeds.isNotEmpty()) {
            pool += medicationSuggestions(earlierMeds, combinedNorm)
        }
        for (p in activeSymptomPatterns) {
            if (p.regex.containsMatchIn(earlierNorm)) pool += p.suggestions
        }
        for (p in DIET_PATTERNS) {
            if (p.regex.containsMatchIn(latestNorm)) pool += p.suggestions
        }
        for (p in DIET_PATTERNS) {
            if (p.regex.containsMatchIn(earlierNorm)) pool += p.suggestions
        }

        pool += demographicSuggestions(userAge, combinedNorm)
        pool += routeSuggestions(currentRoute, medicines)

        for (med in medicines.take(2)) {
            if (med.name.isNotBlank()) {
                pool += listOf(
                    "When should I take ${med.name}?",
                    "Does ${med.name} have side effects?",
                    "Is ${med.name} safe with local foods?",
                )
            }
        }

        pool += listOf(
            "Check drug & food safety",
            "What foods pair well with medicines?",
            "How to manage side effects",
            "What if I miss a scheduled dose?",
            "How to store medicines in warm weather",
        )

        val fresh = mutableListOf<String>()
        val recycled = mutableListOf<String>()

        for (raw in pool) {
            val candidate = raw.trim()
            if (candidate.isEmpty() || isSingleGeneric(candidate)) continue
            if (askedPrompts.any { isSimilarPrompt(candidate, it) }) continue
            if (fresh.any { isSimilarPrompt(candidate, it) }) continue
            if (recycled.any { isSimilarPrompt(candidate, it) }) continue

            if (previouslyOffered.any { isSimilarPrompt(candidate, it) }) {
                recycled += candidate
            } else {
                fresh += candidate
            }
            if (fresh.size >= 3) break
        }

        val finalList = fresh.toMutableList()
        for (candidate in recycled) {
            if (finalList.size >= 3) break
            if (finalList.none { isSimilarPrompt(candidate, it) }) {
                finalList += candidate
            }
        }
        return finalList.take(3).distinct()
    }
}
