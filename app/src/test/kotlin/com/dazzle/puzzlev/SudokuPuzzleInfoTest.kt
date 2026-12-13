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

    @Test
    fun milestone2RecordsImplyClassicDigitsAndUniqueSolution() {
        val info = SudokuPuzzleInfo.parse("""{"requestedDifficulty":"EASY","actualClues":36,"actualGrade":1}""")
        assertEquals(9, info.spec().size)
        assertEquals("123456789", info.symbolString())
        assertEquals("Easy · 36 starting numbers", info.describe(null))
    }

    @Test
    fun variantsSizeAndPolicyAreDescribed() {
        val info = SudokuPuzzleInfo(
            size = 6, variants = listOf("X"), policy = "EXACT", policyMin = 3,
            actualClues = 10, solutionCount = 3
        )
        assertEquals("6×6 · X-Sudoku · 3 solutions · 10 starting numbers · seed 8", info.describe(8L))
        val any = SudokuPuzzleInfo(policy = "ANY", actualClues = 30)
        assertEquals("any number of solutions · 30 starting numbers", any.describe(null))
    }

    @Test
    fun symbolsFallBackToDigitsWhenInvalid() {
        assertEquals("ABCD", SudokuPuzzleInfo(size = 4, symbols = "ABCD").symbolString())
        assertEquals("1234", SudokuPuzzleInfo(size = 4, symbols = "AB").symbolString())
    }
}
