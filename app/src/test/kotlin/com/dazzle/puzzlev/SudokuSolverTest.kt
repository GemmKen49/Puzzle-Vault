package com.dazzle.puzzlev

import com.dazzle.puzzlev.engine.SearchLimits
import com.dazzle.puzzlev.engine.SolveResult
import com.dazzle.puzzlev.puzzles.sudoku.CELLS
import com.dazzle.puzzlev.puzzles.sudoku.CountOutcome
import com.dazzle.puzzlev.puzzles.sudoku.SudokuEngine
import com.dazzle.puzzlev.puzzles.sudoku.SudokuRules
import com.dazzle.puzzlev.puzzles.sudoku.SudokuSolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class SudokuSolverTest {

    private val puzzle get() = SudokuEngine.testPuzzle()
    private val solution get() = IntArray(CELLS) { SudokuEngine.TEST_SOLUTION[it] - '0' }

    @Test
    fun testPuzzleHasExactlyOneSolution() {
        assertEquals(CountOutcome.Counted(1, capped = false), SudokuSolver.countSolutions(puzzle, 2))
    }

    @Test
    fun solveReturnsTheKnownSolution() {
        val r = SudokuSolver.solve(puzzle)
        assertTrue(r is SolveResult.Solved)
        assertTrue((r as SolveResult.Solved).solution.contentEquals(solution))
    }

    @Test
    fun emptyGridHasManySolutionsAndCountIsCapped() {
        assertEquals(CountOutcome.Counted(2, capped = true), SudokuSolver.countSolutions(IntArray(CELLS), 2))
    }

    @Test
    fun puzzleWithTwoSolutionsIsDetected() {
        // Blank the 4 cells of a "swap rectangle" (two digits that could trade places) -> 2 solutions.
        val g = solution
        // Find two rows in the same band and two columns that hold the same digit pair, then blank them.
        var found = false
        loop@ for (r1 in 0 until 9) for (r2 in r1 + 1 until 9) {
            if (r1 / 3 != r2 / 3) continue
            for (c1 in 0 until 9) for (c2 in c1 + 1 until 9) {
                if (c1 / 3 == c2 / 3) continue
                val a = g[r1 * 9 + c1]; val b = g[r1 * 9 + c2]
                if (g[r2 * 9 + c1] == b && g[r2 * 9 + c2] == a) {
                    g[r1 * 9 + c1] = 0; g[r1 * 9 + c2] = 0; g[r2 * 9 + c1] = 0; g[r2 * 9 + c2] = 0
                    found = true
                    break@loop
                }
            }
        }
        assertTrue("test setup: classic solution contains a swap rectangle", found)
        assertEquals(CountOutcome.Counted(2, capped = false), SudokuSolver.countSolutions(g, 5))
    }

    @Test
    fun duplicateGivensMeanNoSolutionProven() {
        val g = IntArray(CELLS)
        g[0] = 5; g[1] = 5
        assertEquals(CountOutcome.Counted(0, capped = false), SudokuSolver.countSolutions(g, 2))
        assertTrue(SudokuSolver.solve(g) is SolveResult.NoSolutionProven)
    }

    @Test
    fun cellWithNoCandidatesMeansNoSolutionProven() {
        val g = IntArray(CELLS)
        for (c in 0 until 8) g[c] = c + 1 // 1..8 in row 0
        g[1 * 9 + 8] = 9                 // 9 below the last cell of row 0
        assertTrue(SudokuSolver.solve(g) is SolveResult.NoSolutionProven)
    }

    @Test
    fun expiredDeadlineReportsTimedOutNotNoSolution() {
        val limits = SearchLimits(deadlineNanos = System.nanoTime() - 1)
        assertEquals(CountOutcome.TimedOut, SudokuSolver.countSolutions(puzzle, 2, limits))
        assertTrue(SudokuSolver.solve(puzzle, null, limits) is SolveResult.TimedOut)
    }

    @Test
    fun cancellationIsReported() {
        val limits = SearchLimits(isCancelled = { true })
        assertEquals(CountOutcome.Cancelled, SudokuSolver.countSolutions(puzzle, 2, limits))
        assertTrue(SudokuSolver.solve(puzzle, null, limits) is SolveResult.Cancelled)
    }

    @Test
    fun seededRandomSolveIsDeterministicAndValid() {
        val a = (SudokuSolver.solve(IntArray(CELLS), Random(42)) as SolveResult.Solved).solution
        val b = (SudokuSolver.solve(IntArray(CELLS), Random(42)) as SolveResult.Solved).solution
        val c = (SudokuSolver.solve(IntArray(CELLS), Random(43)) as SolveResult.Solved).solution
        assertTrue(a.contentEquals(b))
        assertTrue(!a.contentEquals(c))
        assertTrue(SudokuRules.isSolved(a))
    }

    @Test
    fun enumerateCollectsDistinctSolutionsAndReportsCompleteness() {
        val e = SudokuSolver.enumerate(com.dazzle.puzzlev.puzzles.sudoku.SudokuLayout.CLASSIC, IntArray(CELLS), 5)
        assertEquals(5, e.solutions.size)
        assertTrue(!e.complete)
        assertEquals(5, e.solutions.map { it.joinToString("") }.toSet().size)
        e.solutions.forEach { assertTrue(SudokuRules.isSolved(it)) }

        val unique = SudokuSolver.enumerate(com.dazzle.puzzlev.puzzles.sudoku.SudokuLayout.CLASSIC, puzzle, 5)
        assertEquals(1, unique.solutions.size)
        assertTrue(unique.complete)
    }

    @Test
    fun enumerateProvesImpossibilityOnlyWhenComplete() {
        val g = IntArray(CELLS); g[0] = 5; g[1] = 5
        val none = SudokuSolver.enumerate(com.dazzle.puzzlev.puzzles.sudoku.SudokuLayout.CLASSIC, g, 3)
        assertTrue(none.solutions.isEmpty() && none.complete)

        val expired = SudokuSolver.enumerate(
            com.dazzle.puzzlev.puzzles.sudoku.SudokuLayout.CLASSIC, puzzle, 3, SearchLimits(deadlineNanos = System.nanoTime() - 1)
        )
        assertTrue(expired.solutions.isEmpty() && !expired.complete)
        assertEquals(com.dazzle.puzzlev.engine.StopReason.TIMED_OUT, expired.stop)
    }
}
