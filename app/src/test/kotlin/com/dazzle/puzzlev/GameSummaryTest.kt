package com.dazzle.puzzlev

import com.dazzle.puzzlev.core.review.GameSummary
import com.dazzle.puzzlev.core.review.LoggedMove
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameSummaryTest {

    private val moves = listOf(
        LoggedMove(0, 5, "PLAYER", 10_000),
        LoggedMove(1, 0, "PLAYER", 25_000),
        LoggedMove(2, 7, "HINT", 100_000)
    )

    @Test
    fun onlyFinishedGamesAreReviewable() {
        assertTrue(GameSummary.isReviewable("SOLVED"))
        assertTrue(GameSummary.isReviewable("ABANDONED"))
        assertFalse(GameSummary.isReviewable("IN_PROGRESS"))
        assertFalse(GameSummary.isReviewable("anything else"))
    }

    @Test
    fun performanceRowsDescribeASolvedGame() {
        val rows = GameSummary.performance("SOLVED", 100_000, 3, 1, 1000, 2000, 3000, moves, formatDate = { "t$it" }).toMap()
        assertEquals("Solved", rows["Result"])
        assertEquals("1:40", rows["Total time"])
        assertEquals("3", rows["Total moves"])
        assertEquals("1", rows["Hints used"])
        assertEquals("t3000", rows["Finished"])
        assertEquals("1", rows["Erases"])
        assertEquals("1", rows["Hint reveals"])
        assertEquals("0:10", rows["Time to first move"])
        assertEquals("1:15", rows["Longest gap between moves"]) // 100s - 25s
        assertEquals("0:33", rows["Average time per move"])     // (10+15+75)/3
    }

    @Test
    fun abandonedGamesShowLastPlayedAndOldGamesNoteTheMissingLog() {
        val rows = GameSummary.performance("ABANDONED", 5_000, 0, 0, 1, 2, null, emptyList(), formatDate = { "t$it" }).toMap()
        assertEquals("Abandoned", rows["Result"])
        assertEquals("t2", rows["Last played"])
        assertTrue(rows["Move log"]!!.startsWith("None"))
        assertFalse(rows.containsKey("Finished"))
    }

    @Test
    fun hintBreakdownListsKindsAndTheUnrecordedRemainder() {
        val rows = GameSummary.hintBreakdown(7, listOf("REVEAL" to 2, "PROGRESS" to 3, "TECHNIQUE" to 0))
        assertEquals(listOf("Progress checks" to 3, "Forced-value reveals" to 2, "Type not recorded" to 2), rows)
        assertTrue(GameSummary.hintBreakdown(0, emptyList()).isEmpty())
        val perf = GameSummary.performance("SOLVED", 1000, 1, 5, 1, 2, 3, emptyList(), { "t$it" }, listOf("PROGRESS" to 5)).toMap()
        assertEquals("5", perf["   Progress checks"])
    }
}
