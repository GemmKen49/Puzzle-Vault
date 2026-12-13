package com.dazzle.puzzlev

import com.dazzle.puzzlev.engine.SearchLimits
import com.dazzle.puzzlev.puzzles.sudoku.CELLS
import com.dazzle.puzzlev.puzzles.sudoku.Difficulty
import com.dazzle.puzzlev.puzzles.sudoku.GenerationOutcome
import com.dazzle.puzzlev.puzzles.sudoku.GeneratedPuzzle
import com.dazzle.puzzlev.puzzles.sudoku.GeneratorConfig
import com.dazzle.puzzlev.puzzles.sudoku.HintEngine
import com.dazzle.puzzlev.puzzles.sudoku.HintKind
import com.dazzle.puzzlev.puzzles.sudoku.HintOutcome
import com.dazzle.puzzlev.puzzles.sudoku.HintRequest
import com.dazzle.puzzlev.puzzles.sudoku.SolutionCache
import com.dazzle.puzzlev.puzzles.sudoku.SolutionPolicy
import com.dazzle.puzzlev.puzzles.sudoku.SudokuEngine
import com.dazzle.puzzlev.puzzles.sudoku.SudokuGenerator
import com.dazzle.puzzlev.puzzles.sudoku.SudokuLayout
import com.dazzle.puzzlev.puzzles.sudoku.SudokuRules
import com.dazzle.puzzlev.puzzles.sudoku.SudokuSolver
import com.dazzle.puzzlev.puzzles.sudoku.SudokuSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HintEngineTest {

    private val layout = SudokuLayout.CLASSIC
    private val start get() = SudokuEngine.testPuzzle()
    private val solution get() = IntArray(CELLS) { SudokuEngine.TEST_SOLUTION[it] - '0' }
    private val open = SearchLimits()

    private fun req(kind: HintKind, grid: IntArray = start, selected: Int? = null, startGrid: IntArray = start,
                    symbols: String = "123456789", lay: SudokuLayout = layout) =
        HintRequest(kind, lay, symbols, grid, startGrid, selected, SolutionCache(lay, startGrid), 5)

    private fun wrongLegalEntry(): IntArray {
        val g = start
        for (cell in g.indices) if (g[cell] == 0) for (d in 1..9) {
            if (d == solution[cell]) continue
            val t = g.copyOf(); t[cell] = d
            if (SudokuRules.conflicts(layout, t).isEmpty()) return t
        }
        error("none")
    }

    private fun multi(n: Int, seed: Long): GeneratedPuzzle =
        (SudokuGenerator.generate(
            GeneratorConfig(Difficulty.EASY, null, seed, SudokuSpec(9), SolutionPolicy.exactly(n)),
            SearchLimits.withTimeoutMs(60_000)
        ) as GenerationOutcome.Success).puzzle

    @Test
    fun progressConfirmsAConsistentGridAndNamesTheCompletionCount() {
        val m = HintEngine.run(req(HintKind.PROGRESS), open) as HintOutcome.Message
        assertTrue(m.text, m.text.contains("exactly one way"))
        assertTrue(m.countsAsHint)
    }

    @Test
    fun progressReportsAProvenContradictionForAWrongEntry() {
        val m = HintEngine.run(req(HintKind.PROGRESS, wrongLegalEntry()), open) as HintOutcome.Message
        assertTrue(m.text, m.text.startsWith("Contradiction"))
    }

    @Test
    fun progressDoesNotCallAnotherValidSolutionWrong() {
        val p = multi(3, 41)
        val sols = SudokuSolver.enumerate(SudokuLayout.CLASSIC, p.puzzle, 10).solutions
        assertEquals(3, sols.size)
        for (s in sols) {
            val g = p.puzzle.copyOf()
            for (i in g.indices.filter { g[it] == 0 }.take(8)) g[i] = s[i]
            val m = HintEngine.run(req(HintKind.PROGRESS, g, startGrid = p.puzzle), open) as HintOutcome.Message
            assertTrue(m.text, m.text.startsWith("Your entries are consistent"))
        }
    }

    @Test
    fun ruleBreakIsReportedWithHighlightedCells() {
        val g = start; val c = g.indices.first { g[it] == 0 }
        g[c] = g[(0 until 9).map { c / 9 * 9 + it }.first { g[it] != 0 }]
        val m = HintEngine.run(req(HintKind.PROGRESS, g), open) as HintOutcome.Message
        assertTrue(m.text.contains("break a rule") && c in m.cells)
    }

    @Test
    fun forcedCellHintPointsAtAForcedCellWithoutGivingTheValue() {
        val m = HintEngine.run(req(HintKind.FORCED_CELL), open) as HintOutcome.Message
        val cell = m.select!!
        assertEquals(0, start[cell])
        assertEquals(setOf(cell), m.cells)
        assertFalse("must not reveal the value", m.text.contains(solution[cell].toString().let { "is $it" }))
    }

    @Test
    fun revealFillsTheSelectedCellWithItsForcedValue() {
        val cell = start.indices.first { start[it] == 0 }
        val r = HintEngine.run(req(HintKind.REVEAL, selected = cell), open) as HintOutcome.Reveal
        assertEquals(cell, r.cell)
        assertEquals(solution[cell], r.digit)
    }

    @Test
    fun revealWithoutSelectionPicksAForcedCell() {
        val r = HintEngine.run(req(HintKind.REVEAL), open) as HintOutcome.Reveal
        assertEquals(0, start[r.cell])
        assertEquals(solution[r.cell], r.digit)
    }

    @Test
    fun revealRefusesToPickAValueThatIsNotForced() {
        val p = multi(3, 51)
        val sols = SudokuSolver.enumerate(SudokuLayout.CLASSIC, p.puzzle, 10).solutions
        val free = p.puzzle.indices.first { p.puzzle[it] == 0 && sols.map { s -> s[it] }.distinct().size > 1 }
        val m = HintEngine.run(req(HintKind.REVEAL, p.puzzle, selected = free, startGrid = p.puzzle), open)
        assertTrue("must not reveal an arbitrary value: $m", m is HintOutcome.Message)
        val text = (m as HintOutcome.Message).text
        assertTrue(text, text.contains("not forced"))
    }

    @Test
    fun revealUsesTheChosenSymbols() {
        val cell = start.indices.first { start[it] == 0 }
        val r = HintEngine.run(req(HintKind.REVEAL, selected = cell, symbols = "ABCDEFGHI"), open) as HintOutcome.Reveal
        assertTrue(r.text, r.text.contains("ABCDEFGHI"[solution[cell] - 1]))
    }

    @Test
    fun techniqueHintNamesTheStepAndSelectsTheCell() {
        val m = HintEngine.run(req(HintKind.TECHNIQUE), open) as HintOutcome.Message
        assertTrue(m.text, m.text.contains("Naked single") || m.text.contains("Hidden single"))
        val cell = m.select!!
        assertTrue(cell in m.cells)
        assertEquals(0, start[cell])
    }

    @Test
    fun techniqueHintOnAContradictoryGridReportsTheContradictionInstead() {
        val m = HintEngine.run(req(HintKind.TECHNIQUE, wrongLegalEntry()), open) as HintOutcome.Message
        assertTrue(m.text, m.text.startsWith("Contradiction"))
    }

    @Test
    fun countVerifiesUniquenessAndMultiplicity() {
        assertTrue((HintEngine.run(req(HintKind.COUNT), open) as HintOutcome.Message).text.contains("exactly one solution"))
        val p = multi(3, 61)
        val m = HintEngine.run(req(HintKind.COUNT, p.puzzle, startGrid = p.puzzle), open) as HintOutcome.Message
        assertTrue(m.text, m.text.contains("exactly 3 solutions"))
        assertFalse("counting is analysis, not a hint", m.countsAsHint)
    }

    @Test
    fun timeoutsAreReportedHonestlyAndDoNotCountAsHints() {
        val expired = SearchLimits(deadlineNanos = System.nanoTime() - 1)
        for (k in listOf(HintKind.PROGRESS, HintKind.FORCED_CELL, HintKind.REVEAL, HintKind.TECHNIQUE, HintKind.COUNT)) {
            val m = HintEngine.run(req(k, wrongLegalEntry()), expired) as HintOutcome.Message
            assertTrue("$k: ${m.text}", m.text.contains("couldn't decide"))
            assertFalse(m.countsAsHint)
            assertFalse("a timeout is never a contradiction", m.text.contains("Contradiction"))
        }
    }

    @Test
    fun cancellationIsQuiet() {
        val m = HintEngine.run(req(HintKind.PROGRESS), SearchLimits(isCancelled = { true })) as HintOutcome.Message
        assertEquals("Cancelled.", m.text)
        assertFalse(m.countsAsHint)
    }
}
