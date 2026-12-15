package com.dazzle.puzzlev

import com.dazzle.puzzlev.core.review.LoggedMove
import com.dazzle.puzzlev.core.review.MoveReplay
import com.dazzle.puzzlev.puzzles.sudoku.SudokuPuzzleInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveReplayTest {

    private val moves = listOf(
        LoggedMove(cell = 5 * 9 + 1, digit = 2, source = "PLAYER", elapsedMs = 220_000),   // (2, 6)
        LoggedMove(cell = 0, digit = 7, source = "PLAYER", elapsedMs = 235_000),
        LoggedMove(cell = 0, digit = 0, source = "PLAYER", elapsedMs = 240_500),             // erase
        LoggedMove(cell = 80, digit = 9, source = "HINT", elapsedMs = 3_700_000)
    )

    @Test
    fun gridAtAppliesMovesInOrderIncludingErases() {
        val start = IntArray(81)
        assertTrue(MoveReplay.gridAt(start, moves, 0).all { it == 0 })
        assertEquals(7, MoveReplay.gridAt(start, moves, 2)[0])
        assertEquals(0, MoveReplay.gridAt(start, moves, 3)[0])
        val end = MoveReplay.gridAt(start, moves, 4)
        assertEquals(2, end[5 * 9 + 1]); assertEquals(9, end[80])
        assertEquals("start grid must not be modified", 0, start[80])
        assertEquals("counts beyond the log are clamped", end.toList(), MoveReplay.gridAt(start, moves, 99).toList())
    }

    @Test
    fun movesAreDescribedAsSymbolAtColumnRow() {
        assertEquals("2 at (2, 6)", MoveReplay.describe(moves[0], 9, "123456789"))
        assertEquals("B at (2, 6)", MoveReplay.describe(moves[0], 9, "ABCDEFGHI"))
        assertEquals("erase at (1, 1)", MoveReplay.describe(moves[2], 9, "123456789"))
        assertEquals("9 at (9, 9) (hint)", MoveReplay.describe(moves[3], 9, "123456789"))
        assertEquals("★ at (3, 2)", MoveReplay.describe(LoggedMove(1 * 4 + 2, 3, "PLAYER", 0), 4, "♦♣★♠"))
    }

    @Test
    fun clockFormatMatchesTheRequestedStyle() {
        assertEquals("3:40", MoveReplay.clock(220_000))
        assertEquals("0:05", MoveReplay.clock(5_900))
        assertEquals("59:59", MoveReplay.clock(3_599_999))
        assertEquals("1:01:01", MoveReplay.clock(3_661_000))
        assertEquals("0:00", MoveReplay.clock(-5))
    }

    @Test
    fun timeTakenIsTheGapToThePreviousMove() {
        assertEquals(220_000L, MoveReplay.timeTaken(moves, 0))
        assertEquals(15_000L, MoveReplay.timeTaken(moves, 1))
        assertEquals(0L, MoveReplay.timeTaken(moves, 17))
    }

    @Test
    fun keypadColumnsFollowTheBoxWidth() {
        assertEquals(2, MoveReplay.padColumns(4, 2))
        assertEquals(3, MoveReplay.padColumns(6, 3))
        assertEquals(3, MoveReplay.padColumns(9, 3))
        // digits fill row by row: 6x6 has 2 rows of 3
        assertEquals(2, (6 + 3 - 1) / MoveReplay.padColumns(6, 3))
    }

    @Test
    fun gameDetailsRowsDescribeThePuzzle() {
        val info = SudokuPuzzleInfo(
            requestedDifficulty = "HARD", actualClues = 24, actualGrade = 2, size = 6,
            variants = listOf("X"), symbols = "ABCDEF"
        )
        val rows = info.details(seed = 123, generatorVersion = 1).toMap()
        assertEquals("6×6", rows["Grid"])
        assertEquals("X-Sudoku", rows["Variants"])
        assertEquals("Medium (requested Hard)", rows["Difficulty"])
        assertEquals("24", rows["Starting numbers"])
        assertEquals("ABCDEF", rows["Symbols"])
        assertEquals("123", rows["Seed"])
        val multi = SudokuPuzzleInfo(policy = "EXACT", policyMin = 3, solutionCount = 3, actualClues = 30).details(1).toMap()
        assertTrue(multi["Difficulty"]!!.startsWith("Not graded"))
        assertEquals("exactly 3 solutions (verified: 3)", multi["Solutions"])
        assertEquals("Built-in test puzzle", SudokuPuzzleInfo.testPuzzle().details(null)[0].second)
    }

    @Test
    fun akariMovesAreDescribedAsBulbOrErase() {
        assertEquals("bulb at (3, 2)", MoveReplay.describeAkari(LoggedMove(1 * 7 + 2, 1, "PLAYER", 0), 7))
        assertEquals("erase at (1, 1)", MoveReplay.describeAkari(LoggedMove(0, 0, "PLAYER", 0), 7))
        assertEquals("bulb at (7, 7) (hint)", MoveReplay.describeAkari(LoggedMove(48, 1, "HINT", 0), 7))
    }
}
