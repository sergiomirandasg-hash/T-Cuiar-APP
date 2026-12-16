package com.example.data

/** Pairs that play on one group of 4 courts (2 pairs per court). */
const val PAIRS_PER_COURT_GROUP = 8

/**
 * Pairs for the Misto draw (Courts 5-8) and the Masculino draw (Courts 1-4).
 * In each list the first [PAIRS_PER_COURT_GROUP] pairs play; the rest wait.
 */
data class CourtAllocation<T>(
    val misto: List<T>,
    val masculino: List<T>
)

/**
 * Splits the drawn pairs between the two court groups.
 *
 * - Mixed (M+F) pairs go to Courts 5-8; beyond 8 they wait, and waiting mixed
 *   pairs fill any empty slots on Courts 1-4.
 * - Female (F+F) pairs fill empty slots on Courts 5-8 first, then go to 1-4.
 * - Male (M+M) pairs stay on Courts 1-4 and only move to empty slots on
 *   Courts 5-8 when Courts 1-4 would overflow.
 *
 * Pure function so it can be unit-tested without Firebase or Android.
 */
fun <T> allocateCourtPairs(
    mixedPairs: List<T>,
    malePairs: List<T>,
    femalePairs: List<T>
): CourtAllocation<T> {
    val mascPool = malePairs.toMutableList()
    val femPool = femalePairs.toMutableList()
    val activeMisto = mutableListOf<T>()
    val waitingMisto = mutableListOf<T>()

    if (mixedPairs.size >= PAIRS_PER_COURT_GROUP) {
        activeMisto.addAll(mixedPairs.take(PAIRS_PER_COURT_GROUP))
        waitingMisto.addAll(mixedPairs.drop(PAIRS_PER_COURT_GROUP))
    } else {
        activeMisto.addAll(mixedPairs)
        // Keep pre-fixed F+F pairs together on Courts 5-8 or overflow to 1-4
        while (activeMisto.size < PAIRS_PER_COURT_GROUP && femPool.isNotEmpty()) {
            activeMisto.add(femPool.removeAt(0))
        }
        // Male pairs only move to Courts 5-8 when Courts 1-4 would overflow
        while (activeMisto.size < PAIRS_PER_COURT_GROUP && mascPool.size > PAIRS_PER_COURT_GROUP) {
            activeMisto.add(mascPool.removeAt(mascPool.lastIndex))
        }
    }

    // Courts 1-4 (Masculino Draw)
    val mascDraw = mutableListOf<T>()
    mascDraw.addAll(mascPool)
    mascDraw.addAll(femPool)
    while (mascDraw.size < PAIRS_PER_COURT_GROUP && waitingMisto.isNotEmpty()) {
        mascDraw.add(waitingMisto.removeAt(0))
    }

    // If Misto still has empty slots and Masc has pairs, share excess
    while (activeMisto.size < PAIRS_PER_COURT_GROUP && mascDraw.size > PAIRS_PER_COURT_GROUP) {
        activeMisto.add(mascDraw.removeAt(mascDraw.lastIndex))
    }

    return CourtAllocation(misto = activeMisto + waitingMisto, masculino = mascDraw)
}
