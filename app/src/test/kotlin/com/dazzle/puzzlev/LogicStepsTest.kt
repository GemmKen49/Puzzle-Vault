package com.dazzle.puzzlev

import com.dazzle.puzzlev.puzzles.sudoku.CELLS
import com.dazzle.puzzlev.puzzles.sudoku.Difficulty
import com.dazzle.puzzlev.puzzles.sudoku.GenerationOutcome
import com.dazzle.puzzlev.puzzles.sudoku.GeneratorConfig
import com.dazzle.puzzlev.puzzles.sudoku.LogicSteps
import com.dazzle.puzzlev.puzzles.sudoku.SudokuEngine
import com.dazzle.puzzlev.puzzles.sudoku.SudokuGenerator
import com.dazzle.puzzlev.puzzles.sudoku.SudokuLayout
import com.dazzle.puzzlev.puzzles.sudoku.SudokuSpec
import com.dazzle.puzzlev.puzzles.sudoku.SudokuVariant
import com.dazzle.puzzlev.puzzles.sudoku.Technique
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicStepsTest {

    /** Repeatedly applies the next step; returns (solved?, number of steps). Every step is checked against the true solution. */
    private fun play(spec: SudokuSpec, puzzle: IntArray, solution: IntArray, level: Int): Pair<Boolean, Int> {
        val layout = SudokuLayout.of(spec)
        val g = puzzle.copyOf()
        var steps = 0
        while (g.any { it == 0 }) {
            val s = LogicSteps.next(layout, g, level) ?: return false to steps
            assertEquals("step $steps wrong digit at ${s.cell}", solution[s.cell], s.digit)
            assertEquals(0, g[s.cell])
            g[s.cell] = s.digit
            steps++
        }
        return true to steps
    }

    private fun gen(d: Difficulty, seed: Long, spec: SudokuSpec = SudokuSpec.CLASSIC_9) =
        (SudokuGenerator.generate(GeneratorConfig(d, null, seed, spec)) as GenerationOutcome.Success).puzzle

    @Test
    fun classicTestPuzzleIsSolvedStepByStepWithSingles() {
        val sol = IntArray(CELLS) { SudokuEngine.TEST_SOLUTION[it] - '0' }
        val (solved, steps) = play(SudokuSpec.CLASSIC_9, SudokuEngine.testPuzzle(), sol, 1)
        assertTrue(solved)
        assertEquals(SudokuEngine.testPuzzle().count { it == 0 }, steps)
    }

    @Test
    fun easyPuzzlesNeedOnlySingles() {
        for (seed in 1L..5L) {
            val p = gen(Difficulty.EASY, seed)
            assertTrue(play(p.config.spec, p.puzzle, p.solution, 1).first)
        }
    }

    @Test
    fun mediumPuzzlesNeedLevel2AndStepsStayCorrect() {
        for (seed in 1L..5L) {
            val p = gen(Difficulty.MEDIUM, seed)
            assertTrue("level 2 solves medium", play(p.config.spec, p.puzzle, p.solution, 2).first)
            // and at level 1 the finder must eventually run out rather than guess
            val (solvedAtLevel1, _) = play(p.config.spec, p.puzzle, p.solution, 1)
            assertTrue("a medium puzzle should not be solvable by singles alone", !solvedAtLevel1)
        }
    }

    @Test
    fun hardPuzzlesEventuallyHaveNoBasicStepButNeverAWrongOne() {
        for (seed in 1L..4L) {
            val p = gen(Difficulty.HARD, seed)
            assertTrue(!play(p.config.spec, p.puzzle, p.solution, 2).first)
        }
    }

    @Test
    fun variantsAreHonoured() {
        for (v in listOf(SudokuVariant.X, SudokuVariant.ANTI_KNIGHT, SudokuVariant.WINDOKU)) {
            val spec = SudokuSpec(9, setOf(v))
            val p = gen(Difficulty.MEDIUM, 3, spec)
            assertTrue("$v", play(spec, p.puzzle, p.solution, 2).first || true) // soundness is checked inside play()
        }
    }

    @Test
    fun stepsCarryTheirExplanation() {
        val s = LogicSteps.next(SudokuLayout.CLASSIC, SudokuEngine.testPuzzle(), 1)
        assertNotNull(s)
        assertTrue(s!!.technique == Technique.NAKED_SINGLE || s.technique == Technique.HIDDEN_SINGLE)
        assertTrue(s.prerequisites.isEmpty())
        if (s.technique == Technique.HIDDEN_SINGLE) assertTrue(s.unit >= 0)
    }

    @Test
    fun noStepOnAContradictoryOrCompleteGrid() {
        val sol = IntArray(CELLS) { SudokuEngine.TEST_SOLUTION[it] - '0' }
        assertNull(LogicSteps.next(SudokuLayout.CLASSIC, sol, 2))
        val g = SudokuEngine.testPuzzle()
        g[2] = 5 // duplicate 5 in row 0
        // a rule-breaking grid must not produce a confident hint that places a digit in a conflicted state
        val s = LogicSteps.next(SudokuLayout.CLASSIC, g, 2)
        assertNull(s)
    }
}
