package com.dazzle.puzzlev

import com.dazzle.puzzlev.puzzles.sudoku.CELLS
import com.dazzle.puzzlev.puzzles.sudoku.LogicSolver
import com.dazzle.puzzlev.puzzles.sudoku.SudokuEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicSolverTest {

    private fun parse(s: String) = IntArray(CELLS) { s[it] - '0' }

    @Test
    fun classicTestPuzzleIsSolvedBySingles() {
        val r = LogicSolver.run(SudokuEngine.testPuzzle(), 1)
        assertTrue(r.solved)
        assertTrue(r.grid.contentEquals(parse(SudokuEngine.TEST_SOLUTION)))
        assertEquals(1, LogicSolver.grade(SudokuEngine.testPuzzle()))
    }

    @Test
    fun emptyGridIsNotSolvableByLogicAndGradesHard() {
        assertFalse(LogicSolver.run(IntArray(CELLS), 2).solved)
        assertEquals(3, LogicSolver.grade(IntArray(CELLS)))
    }

    @Test
    fun conflictingGivensAreNeverReportedSolved() {
        val g = parse(SudokuEngine.TEST_PUZZLE)
        g[2] = 5 // duplicates the 5 already in row 0
        assertFalse(LogicSolver.run(g, 2).solved)
    }

    @Test
    fun level2SolvesEverythingLevel1Solves() {
        val p = SudokuEngine.testPuzzle()
        assertTrue(LogicSolver.run(p, 2).solved)
    }
}
