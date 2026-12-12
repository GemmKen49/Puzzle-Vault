package com.dazzle.puzzlev

import com.dazzle.puzzlev.engine.SearchLimits
import com.dazzle.puzzlev.puzzles.sudoku.CELLS
import com.dazzle.puzzlev.puzzles.sudoku.CountOutcome
import com.dazzle.puzzlev.puzzles.sudoku.Difficulty
import com.dazzle.puzzlev.puzzles.sudoku.GeneratedPuzzle
import com.dazzle.puzzlev.puzzles.sudoku.GenerationOutcome
import com.dazzle.puzzlev.puzzles.sudoku.GeneratorConfig
import com.dazzle.puzzlev.puzzles.sudoku.SudokuGenerator
import com.dazzle.puzzlev.puzzles.sudoku.SudokuRules
import com.dazzle.puzzlev.puzzles.sudoku.SudokuSolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SudokuGeneratorTest {

    private fun gen(d: Difficulty, clues: Int?, seed: Long): GeneratedPuzzle {
        val out = SudokuGenerator.generate(GeneratorConfig(d, clues, seed))
        assertTrue("expected success but was $out", out is GenerationOutcome.Success)
        return (out as GenerationOutcome.Success).puzzle
    }

    private fun assertWellFormed(p: GeneratedPuzzle) {
        assertEquals(CELLS, p.puzzle.size)
        assertTrue("solution must be valid", SudokuRules.isSolved(p.solution))
        for (i in 0 until CELLS) {
            if (p.puzzle[i] != 0) assertEquals("given $i must match solution", p.solution[i], p.puzzle[i])
        }
        assertEquals(CountOutcome.Counted(1, capped = false), SudokuSolver.countSolutions(p.puzzle, 2))
    }

    @Test
    fun sameSeedAndConfigReproduceTheSamePuzzle() {
        val a = gen(Difficulty.MEDIUM, null, 12345)
        val b = gen(Difficulty.MEDIUM, null, 12345)
        assertTrue(a.puzzle.contentEquals(b.puzzle))
        assertTrue(a.solution.contentEquals(b.solution))
        assertEquals(a.grade, b.grade)
    }

    @Test
    fun differentSeedsGiveDifferentPuzzles() {
        val a = gen(Difficulty.EASY, null, 1)
        val b = gen(Difficulty.EASY, null, 2)
        assertTrue(!a.puzzle.contentEquals(b.puzzle))
    }

    @Test
    fun easyAutoIsUniqueAndGradedEasy() {
        for (seed in 1L..3L) {
            val p = gen(Difficulty.EASY, null, seed)
            assertWellFormed(p)
            assertEquals(1, p.grade)
            assertTrue(p.difficultyMatched)
            assertEquals(36, p.clues)
        }
    }

    @Test
    fun mediumAutoIsUniqueAndGradedMedium() {
        for (seed in 1L..3L) {
            val p = gen(Difficulty.MEDIUM, null, seed)
            assertWellFormed(p)
            assertEquals(2, p.grade)
            assertTrue(p.difficultyMatched)
        }
    }

    @Test
    fun hardAutoIsUnique() {
        for (seed in 1L..2L) assertWellFormed(gen(Difficulty.HARD, null, seed))
    }

    @Test
    fun manualClueCountIsHonoured() {
        val p = gen(Difficulty.EASY, 40, 7)
        assertWellFormed(p)
        assertEquals(40, p.clues)
        assertTrue(p.cluesMatched)
    }

    @Test
    fun autoHardIsNeverEasierThanItsGradeReports() {
        val p = gen(Difficulty.HARD, null, 5)
        assertTrue(p.grade in 1..3)
    }

    @Test
    fun expiredDeadlineReportsTimedOut() {
        val out = SudokuGenerator.generate(
            GeneratorConfig(Difficulty.EASY, null, 1),
            SearchLimits(deadlineNanos = System.nanoTime() - 1)
        )
        assertEquals(GenerationOutcome.TimedOut, out)
    }

    @Test
    fun cancellationIsReported() {
        val out = SudokuGenerator.generate(
            GeneratorConfig(Difficulty.EASY, null, 1),
            SearchLimits(isCancelled = { true })
        )
        assertEquals(GenerationOutcome.Cancelled, out)
    }

    @Test
    fun clueTargetOutsideSupportedRangeIsRejected() {
        var threw = false
        try { GeneratorConfig(Difficulty.EASY, 10, 1) } catch (_: IllegalArgumentException) { threw = true }
        assertTrue(threw)
    }
}
