package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CourtAllocationTest {

    private fun pairs(prefix: String, count: Int) = List(count) { "$prefix$it" }

    @Test
    fun fewMixedPairs_keepMalePairsOnCourts1to4() {
        // 3 mixed + 6 male pairs: previously 8 ended on Courts 5-8 and only 1 on Courts 1-4.
        val result = allocateCourtPairs(pairs("MF", 3), pairs("MM", 6), emptyList())
        assertEquals(pairs("MF", 3), result.misto)
        assertEquals(pairs("MM", 6), result.masculino)
    }

    @Test
    fun femalePairsFillEmptyMixedCourtsFirst() {
        val result = allocateCourtPairs(pairs("MF", 5), pairs("MM", 4), pairs("FF", 4))
        assertEquals(pairs("MF", 5) + pairs("FF", 3), result.misto)
        assertEquals(pairs("MM", 4) + "FF3", result.masculino)
    }

    @Test
    fun maleOverflowMovesToEmptyMixedCourts() {
        val result = allocateCourtPairs(emptyList(), pairs("MM", 16), emptyList())
        assertEquals(8, result.misto.size)
        assertEquals(8, result.masculino.size)
        assertEquals(16, (result.misto + result.masculino).toSet().size)
    }

    @Test
    fun waitingMixedPairsFillCourts1to4() {
        // 16 mixed pairs, as with the "Simular 35 Jogadores" sample list (16 M + 16 F in the Top 32).
        val result = allocateCourtPairs(pairs("MF", 16), emptyList(), emptyList())
        assertEquals(pairs("MF", 8), result.misto)
        assertEquals(pairs("MF", 16).drop(8), result.masculino)
    }

    @Test
    fun everyPairIsPlacedExactlyOnce() {
        for (mixed in 0..16) for (male in 0..16) for (female in 0..4) {
            if (mixed + male + female > 16) continue
            val all = pairs("MF", mixed) + pairs("MM", male) + pairs("FF", female)
            val result = allocateCourtPairs(pairs("MF", mixed), pairs("MM", male), pairs("FF", female))
            val placed = result.misto + result.masculino
            assertEquals(all.toSet(), placed.toSet())
            assertEquals(all.size, placed.size)
            // Courts 1-4 never hold more than 8 playing pairs while Courts 5-8 have room
            if (result.misto.size < PAIRS_PER_COURT_GROUP) {
                assert(result.masculino.size <= PAIRS_PER_COURT_GROUP) { "mixed=$mixed male=$male female=$female" }
            }
        }
    }
}
