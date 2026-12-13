package com.dazzle.puzzlev

import com.dazzle.puzzlev.engine.SearchLimits
import com.dazzle.puzzlev.puzzles.sudoku.CountOutcome
import com.dazzle.puzzlev.puzzles.sudoku.Difficulty
import com.dazzle.puzzlev.puzzles.sudoku.GeneratedPuzzle
import com.dazzle.puzzlev.puzzles.sudoku.GenerationOutcome
import com.dazzle.puzzlev.puzzles.sudoku.GeneratorConfig
import com.dazzle.puzzlev.puzzles.sudoku.SolutionPolicy
import com.dazzle.puzzlev.puzzles.sudoku.SudokuGenerator
import com.dazzle.puzzlev.puzzles.sudoku.SudokuLayout
import com.dazzle.puzzlev.puzzles.sudoku.SudokuRules
import com.dazzle.puzzlev.puzzles.sudoku.SudokuSolver
import com.dazzle.puzzlev.puzzles.sudoku.SudokuSpec
import com.dazzle.puzzlev.puzzles.sudoku.SudokuVariant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VariantGenerationTest {

    private fun specs(): List<SudokuSpec> {
        val out = mutableListOf<SudokuSpec>()
        for (size in SudokuSpec.SIZES) for (m in 0 until 8) {
            val v = SudokuVariant.entries.filterIndexed { i, _ -> m and (1 shl i) != 0 }.toSet()
            if (SudokuSpec.unsupportedReason(size, v) == null) out += SudokuSpec(size, v)
        }
        return out
    }

    private fun gen(config: GeneratorConfig): GeneratedPuzzle {
        val out = SudokuGenerator.generate(config, SearchLimits.withTimeoutMs(60_000))
        assertTrue("expected success for $config but was $out", out is GenerationOutcome.Success)
        return (out as GenerationOutcome.Success).puzzle
    }

    private fun assertUniqueAndConsistent(p: GeneratedPuzzle) {
        val layout = SudokuLayout.of(p.config.spec)
        assertEquals(layout.cells, p.puzzle.size)
        assertTrue("solution must satisfy every rule", SudokuRules.isSolved(layout, p.solution))
        for (i in p.puzzle.indices) if (p.puzzle[i] != 0) assertEquals(p.solution[i], p.puzzle[i])
        assertTrue("puzzle must not start in conflict", SudokuRules.conflicts(layout, p.puzzle).isEmpty())
    }

    @Test
    fun everySupportedSpecGeneratesUniquePuzzlesAtEveryDifficulty() {
        for (spec in specs()) for (d in Difficulty.entries) {
            val p = gen(GeneratorConfig(d, null, 3, spec))
            assertUniqueAndConsistent(p)
            val layout = SudokuLayout.of(spec)
            assertEquals(
                "${spec.label} ${spec.variants} $d",
                CountOutcome.Counted(1, capped = false),
                SudokuSolver.countSolutions(layout, p.puzzle, 2)
            )
            assertEquals(1, p.solutionCount)
        }
    }

    @Test
    fun variantPuzzlesAreReproducibleFromTheirSeed() {
        val spec = SudokuSpec(9, setOf(SudokuVariant.X, SudokuVariant.WINDOKU))
        val a = gen(GeneratorConfig(Difficulty.MEDIUM, null, 77, spec))
        val b = gen(GeneratorConfig(Difficulty.MEDIUM, null, 77, spec))
        assertTrue(a.puzzle.contentEquals(b.puzzle))
        assertTrue(a.solution.contentEquals(b.solution))
    }

    @Test
    fun exactlyNPolicyYieldsExactlyNSolutions() {
        for (spec in listOf(SudokuSpec(9), SudokuSpec(6), SudokuSpec(9, setOf(SudokuVariant.X)))) {
            for (n in listOf(2, 3, 5)) {
                val p = gen(GeneratorConfig(Difficulty.EASY, null, 11, spec, SolutionPolicy.exactly(n)))
                assertUniqueAndConsistentIgnoringCount(p)
                assertEquals(n, p.solutionCount)
                assertNull(p.grade)
                // independent check, not trusting the generator's own bookkeeping
                assertEquals(
                    CountOutcome.Counted(n, capped = false),
                    SudokuSolver.countSolutions(SudokuLayout.of(spec), p.puzzle, n + 1)
                )
            }
        }
    }

    @Test
    fun rangePolicyStaysInsideTheRange() {
        for (seed in 1L..4L) {
            val p = gen(GeneratorConfig(Difficulty.EASY, null, seed, SudokuSpec(9), SolutionPolicy.range(2, 4)))
            assertUniqueAndConsistentIgnoringCount(p)
            assertTrue(p.solutionCount in 2..4)
            val c = SudokuSolver.countSolutions(SudokuLayout.CLASSIC, p.puzzle, 5) as CountOutcome.Counted
            assertTrue(!c.capped && c.count in 2..4)
        }
    }

    @Test
    fun unrestrictedPolicyHonoursManualClueCountAndSkipsCounting() {
        val p = gen(GeneratorConfig(Difficulty.EASY, 22, 5, SudokuSpec(9), SolutionPolicy.ANY))
        assertUniqueAndConsistentIgnoringCount(p)
        assertEquals(22, p.clues)
        assertNull(p.solutionCount)
        assertNull(p.grade)
    }

    @Test
    fun manualClueCountWorksOnSmallGrids() {
        val p = gen(GeneratorConfig(Difficulty.EASY, 10, 4, SudokuSpec(6)))
        assertUniqueAndConsistent(p)
        assertEquals(10, p.clues)
    }

    @Test
    fun policyParametersAreValidated() {
        for (bad in listOf({ SolutionPolicy.exactly(1) }, { SolutionPolicy.exactly(11) },
            { SolutionPolicy.range(3, 3) }, { SolutionPolicy.range(0, 4) }, { SolutionPolicy.range(2, 11) })) {
            var threw = false
            try { bad() } catch (_: IllegalArgumentException) { threw = true }
            assertTrue(threw)
        }
        assertTrue(SolutionPolicy.range(2, 5).accepts(5) && !SolutionPolicy.range(2, 5).accepts(6))
    }

    @Test
    fun clueRangeDependsOnGridSize() {
        var threw = false
        try { GeneratorConfig(Difficulty.EASY, 30, 1, SudokuSpec(4)) } catch (_: IllegalArgumentException) { threw = true }
        assertTrue(threw)
        GeneratorConfig(Difficulty.EASY, 30, 1, SudokuSpec(9)) // fine
    }

    private fun assertUniqueAndConsistentIgnoringCount(p: GeneratedPuzzle) = assertUniqueAndConsistent(p)
}
