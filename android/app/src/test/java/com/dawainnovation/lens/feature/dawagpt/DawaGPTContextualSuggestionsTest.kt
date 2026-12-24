package com.dawainnovation.lens.feature.dawagpt

import com.dawainnovation.lens.core.data.model.ChatMessage
import com.dawainnovation.lens.core.data.model.Medicine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DawaGPTContextualSuggestionsTest {

    @Test
    fun `carries over earlier medication context when latest message asks about symptom`() {
        val messages = listOf(
            ChatMessage(id = "1", role = "user", text = "I started Coartem for malaria this morning"),
            ChatMessage(
                id = "2",
                role = "assistant",
                text = "Take Coartem with a meal containing healthy fats.",
                suggestions = listOf(
                    "What foods go well with Coartem?",
                    "What if I miss a dose of Coartem?",
                    "Does Coartem interact with anything?",
                ),
            ),
            ChatMessage(id = "3", role = "user", text = "What if I feel nauseous?"),
            ChatMessage(id = "4", role = "assistant", text = "Try sipping water and eating light food."),
        )

        val result = DawaGPTContextualSuggestions.generate(messages = messages, currentRoute = "dashboard")
        assertEquals(3, result.size)
        assertTrue(result.any { it.contains("Coartem", ignoreCase = true) || it.contains("nausea", ignoreCase = true) || it.contains("vomit", ignoreCase = true) })
    }

    @Test
    fun `never repeats already asked user prompt even if present in existingSuggestions`() {
        val messages = listOf(
            ChatMessage(id = "1", role = "user", text = "Common side effects of Amoxicillin"),
            ChatMessage(id = "2", role = "assistant", text = "Amoxicillin can cause mild stomach upset."),
        )

        val result = DawaGPTContextualSuggestions.generate(
            messages = messages,
            userQuery = "Common side effects of Amoxicillin",
            existingSuggestions = listOf(
                "Common side effects of Amoxicillin",
                "What foods go well with Amoxicillin?",
                "What if I miss a dose of Amoxicillin?",
            ),
        )

        assertFalse(result.contains("Common side effects of Amoxicillin"))
        assertEquals(3, result.size)
    }

    @Test
    fun `evolves suggestions across turns instead of repeating earlier chips`() {
        val turn1 = DawaGPTContextualSuggestions.generate(
            messages = listOf(
                ChatMessage(id = "1", role = "user", text = "Tell me about Metformin"),
                ChatMessage(id = "2", role = "assistant", text = "Metformin helps manage blood sugar."),
            ),
        )
        val turn2 = DawaGPTContextualSuggestions.generate(
            messages = listOf(
                ChatMessage(id = "1", role = "user", text = "Tell me about Metformin"),
                ChatMessage(id = "2", role = "assistant", text = "Metformin helps manage blood sugar.", suggestions = turn1),
                ChatMessage(id = "3", role = "user", text = turn1.first()),
                ChatMessage(id = "4", role = "assistant", text = "Here is more guidance about Metformin."),
            ),
        )

        assertEquals(3, turn2.size)
        assertFalse(turn2.contains(turn1.first()))
        assertTrue(turn2.count { it in turn1 } < 3)
    }

    @Test
    fun `filters generic boilerplate suggestions`() {
        assertTrue(DawaGPTContextualSuggestions.isGenericBoilerplate(listOf("Check medications", "View reminders")))
        val result = DawaGPTContextualSuggestions.generate(
            existingSuggestions = listOf("Check medications", "View reminders", "Drug safety"),
            medicines = listOf(Medicine(id = "m1", name = "Coartem", dosage = "20/120mg")),
        )
        assertFalse(result.contains("Check medications"))
        assertFalse(result.contains("View reminders"))
        assertEquals(3, result.size)
    }
}
