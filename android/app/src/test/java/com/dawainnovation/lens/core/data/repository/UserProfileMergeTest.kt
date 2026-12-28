package com.dawainnovation.lens.core.data.repository

import com.dawainnovation.lens.core.data.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UserProfileMergeTest {

    @Test
    fun `merges and deduplicates conditions and allergies while preserving existing fields`() {
        val current = UserProfile(
            id = "u1",
            name = "Grace",
            dateOfBirth = "1994-05-12",
            gender = "female",
            conditions = listOf("Asthma"),
            allergies = listOf("Penicillin"),
        )

        val updated = mergeUserProfileUpdates(
            current,
            mapOf(
                "conditions" to listOf("Asthma", "  asthma ", "Hypertension", ""),
                "allergies" to listOf("Penicillin", "Sulfa drugs"),
            ),
        )

        assertEquals("Grace", updated.name)
        assertEquals("1994-05-12", updated.dateOfBirth)
        assertEquals("female", updated.gender)
        assertEquals(listOf("Asthma", "Hypertension"), updated.conditions)
        assertEquals(listOf("Penicillin", "Sulfa drugs"), updated.allergies)
    }

    @Test
    fun `clears optional dateOfBirth and gender and replaces lists with empty when explicitly provided`() {
        val current = UserProfile(
            id = "local",
            name = "Samuel",
            dateOfBirth = "1988-01-20",
            gender = "male",
            conditions = listOf("Diabetes"),
            allergies = listOf("Aspirin"),
        )

        val updated = mergeUserProfileUpdates(
            current,
            mapOf(
                "name" to "Samuel O.",
                "dateOfBirth" to null,
                "gender" to "",
                "conditions" to emptyList<String>(),
                "allergies" to emptyList<String>(),
            ),
        )

        assertEquals("Samuel O.", updated.name)
        assertNull(updated.dateOfBirth)
        assertNull(updated.gender)
        assertEquals(emptyList<String>(), updated.conditions)
        assertEquals(emptyList<String>(), updated.allergies)
    }
}
