package com.dazzle.puzzlev

import com.dazzle.puzzlev.puzzles.sudoku.SudokuPuzzleInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class SudokuPuzzleInfoTest {

    @Test
    fun milestone1ConfigStillParses() {
        val info = SudokuPuzzleInfo.parse("""{"puzzleId":"classic-test-1"}""")
        assertEquals("Built-in test puzzle", info.describe(null))
    }

    @Test
    fun generatedInfoRoundTripsThroughJson() {
        val info = SudokuPuzzleInfo(
            requestedDifficulty = "MEDIUM", requestedClues = null,
            actualClues = 24, actualGrade = 2, attempts = 3
        )
        assertEquals(info, SudokuPuzzleInfo.parse(info.toJson()))
        assertEquals("Medium · 24 starting numbers · seed 99", info.describe(99L))
    }

    @Test
    fun automaticModeShowsWhenRequestedDifficultyWasNotReached() {
        val info = SudokuPuzzleInfo(requestedDifficulty = "HARD", actualClues = 24, actualGrade = 2)
        assertEquals("Medium (requested Hard) · 24 starting numbers · seed 5", info.describe(5L))
    }

    @Test
    fun manualClueModeShowsActualGradeWithoutMismatchNote() {
        val info = SudokuPuzzleInfo(requestedDifficulty = "HARD", requestedClues = 40, actualClues = 40, actualGrade = 1)
        assertEquals("Easy · 40 starting numbers · seed 7", info.describe(7L))
    }

    @Test
    fun unreadableConfigFallsBackInsteadOfCrashing() {
        assertEquals("Sudoku", SudokuPuzzleInfo.parse("not json").describe(null))
    }
}
