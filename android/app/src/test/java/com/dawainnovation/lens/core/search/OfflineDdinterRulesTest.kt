package com.dawainnovation.lens.core.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineDdinterRulesTest {

    @Test
    fun `detects Dolutegravir and Rifampicin as high severity`() {
        val hits = OfflineDdinterRules.evaluate(listOf("Dolutegravir 50mg", "Rifampicin"))
        assertEquals(1, hits.size)
        assertEquals("high", hits.first().severity)
        assertTrue(hits.first().clinicalDetails.title.contains("Dolutegravir"))
    }

    @Test
    fun `detects TLD regimen with Ibuprofen as Tenofovir NSAID high risk`() {
        val hits = OfflineDdinterRules.evaluate(listOf("TLD", "Ibuprofen 400mg"))
        assertEquals(1, hits.size)
        assertEquals("high", hits.first().severity)
        assertTrue(hits.first().clinicalDetails.title.contains("Kidney"))
    }

    @Test
    fun `detects Dolutegravir and Metformin as moderate severity`() {
        val hits = OfflineDdinterRules.evaluate(listOf("DTG 50mg", "Metformin 500mg"))
        assertEquals(1, hits.size)
        assertEquals("moderate", hits.first().severity)
        assertTrue(hits.first().clinicalDetails.title.contains("Metformin"))
    }

    @Test
    fun `detects Rifampicin and Warfarin as high severity`() {
        val hits = OfflineDdinterRules.evaluate(listOf("Rifampicin", "Warfarin 5mg"))
        assertEquals(1, hits.size)
        assertEquals("high", hits.first().severity)
    }

    @Test
    fun `detects Efavirenz and Coartem as high severity`() {
        val hits = OfflineDdinterRules.evaluate(listOf("Efavirenz", "Coartem"))
        assertEquals(1, hits.size)
        assertEquals("high", hits.first().severity)
    }

    @Test
    fun `detects Dolutegravir and Magnesium Trisilicate with 6 hour spacing`() {
        val hits = OfflineDdinterRules.evaluate(listOf("Dolutegravir", "Magnesium Trisilicate"))
        assertEquals(1, hits.size)
        assertEquals("high", hits.first().severity)
        assertEquals(6, hits.first().clinicalDetails.spacingHours)
    }

    @Test
    fun `returns empty for non-interacting medications and hyphenated 5-ASA`() {
        assertTrue(OfflineDdinterRules.evaluate(listOf("Paracetamol 500mg", "Amoxicillin 500mg")).isEmpty())
        assertTrue(OfflineDdinterRules.evaluate(listOf("Mesalamine 5-ASA", "TLD")).isEmpty())
    }

    @Test
    fun `does not self-interact duplicate combo regimen entries`() {
        assertTrue(OfflineDdinterRules.evaluate(listOf("TLD", "TLD")).isEmpty())
    }
}
