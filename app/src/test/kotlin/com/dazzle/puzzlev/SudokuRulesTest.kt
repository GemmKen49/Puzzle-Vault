package com.dazzle.puzzlev

import com.dazzle.puzzlev.puzzles.sudoku.CELLS
import com.dazzle.puzzlev.puzzles.sudoku.SudokuEngine
import com.dazzle.puzzlev.puzzles.sudoku.SudokuRules
import com.dazzle.puzzlev.puzzles.sudoku.SudokuSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SudokuRulesTest {

    private fun solution() = SudokuSnapshot(cells = SudokuEngine.TEST_SOLUTION).toIntArray()

    @Test
    fun testPuzzleHasNoConflictsAndIsIncomplete() {
        val puzzle = SudokuEngine.testPuzzle()
        assertEquals(CELLS, puzzle.size)
        assertTrue(SudokuRules.conflicts(puzzle).isEmpty())
        assertFalse(SudokuRules.isComplete(puzzle))
        assertFalse(SudokuRules.isSolved(puzzle))
    }

    @Test
    fun solutionIsValidAndMatchesPuzzleGivens() {
        val puzzle = SudokuEngine.testPuzzle()
        val sol = solution()
        assertTrue(SudokuRules.isSolved(sol))
        for (i in 0 until CELLS) {
            if (puzzle[i] != 0) assertEquals("given at $i", puzzle[i], sol[i])
        }
    }

    @Test
    fun rowDuplicateIsDetectedOnBothCells() {
        val g = IntArray(CELLS)
        g[0] = 5
        g[8] = 5
        assertEquals(setOf(0, 8), SudokuRules.conflicts(g))
    }

    @Test
    fun columnDuplicateIsDetected() {
        val g = IntArray(CELLS)
        g[2] = 7
        g[2 + 9 * 6] = 7
        assertEquals(setOf(2, 2 + 54), SudokuRules.conflicts(g))
    }

    @Test
    fun boxDuplicateIsDetected() {
        val g = IntArray(CELLS)
        g[0] = 3          // row 0, col 0
        g[2 * 9 + 2] = 3  // row 2, col 2, same box, different row and column
        assertEquals(setOf(0, 20), SudokuRules.conflicts(g))
    }

    @Test
    fun sameDigitInDifferentUnitsIsNotAConflict() {
        val g = IntArray(CELLS)
        g[0] = 4          // row 0, col 0, box 0
        g[1 * 9 + 4] = 4  // row 1, col 4, box 1
        assertTrue(SudokuRules.conflicts(g).isEmpty())
    }

    @Test
    fun completeGridWithWrongDigitIsNotSolved() {
        val g = solution()
        g[0] = if (g[0] == 1) 2 else 1
        assertTrue(SudokuRules.isComplete(g))
        assertFalse(SudokuRules.isSolved(g))
        assertTrue(0 in SudokuRules.conflicts(g))
    }

    @Test
    fun snapshotJsonRoundTrips() {
        val original = SudokuSnapshot(cells = SudokuEngine.TEST_PUZZLE)
        val json = original.toJson()
        assertTrue(json.contains("\"v\":1"))
        assertEquals(original, SudokuSnapshot.fromJson(json))
    }

    @Test
    fun snapshotRejectsMalformedState() {
        try {
            SudokuSnapshot(cells = "123").toIntArray()
            fail("expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
        }
    }
}
