package com.dazzle.puzzlev

import com.dazzle.puzzlev.engine.SearchLimits
import com.dazzle.puzzlev.puzzles.akari.AkariConfig
import com.dazzle.puzzlev.puzzles.akari.AkariGenerator
import com.dazzle.puzzlev.puzzles.akari.AkariHintEngine
import com.dazzle.puzzlev.puzzles.akari.AkariHintRequest
import com.dazzle.puzzlev.puzzles.akari.AkariOutcome
import com.dazzle.puzzlev.puzzles.akari.AkariPuzzle
import com.dazzle.puzzlev.puzzles.akari.AkariRules
import com.dazzle.puzzlev.puzzles.akari.AkariSolutionCache
import com.dazzle.puzzlev.puzzles.akari.AkariSolver
import com.dazzle.puzzlev.puzzles.sudoku.CELLS
import com.dazzle.puzzlev.puzzles.sudoku.Difficulty
import com.dazzle.puzzlev.puzzles.sudoku.GenerationOutcome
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

class WrongCellHintTest {
    private val layout = SudokuLayout.CLASSIC
    private val open = SearchLimits()
    private val start get() = SudokuEngine.testPuzzle()
    private val solution get() = IntArray(CELLS) { SudokuEngine.TEST_SOLUTION[it] - '0' }

    private fun req(kind: HintKind, grid: IntArray, startGrid: IntArray = start, selected: Int? = null) =
        HintRequest(kind, layout, "123456789", grid, startGrid, selected, SolutionCache(layout, startGrid), 5)

    /** Rule-legal wrong entries on the unique test puzzle, in cell order. */
    private fun wrongEntries(count: Int): List<Pair<Int, Int>> {
        val out = ArrayList<Pair<Int, Int>>()
        for (cell in start.indices) if (start[cell] == 0) for (d in 1..9) {
            if (d == solution[cell]) continue
            val t = start.copyOf(); t[cell] = d
            if (SudokuRules.conflicts(layout, t).isEmpty()) { out += cell to d; break }
        }
        return out.take(count)
    }

    private fun multi(n: Int, seed: Long) = (SudokuGenerator.generate(
        GeneratorConfig(Difficulty.EASY, null, seed, SudokuSpec(9), SolutionPolicy.exactly(n)), SearchLimits.withTimeoutMs(60_000)
    ) as GenerationOutcome.Success).puzzle

    // ---------- Sudoku ----------

    @Test
    fun aWrongEntryIsHighlighted_andWithoutOneTheNormalHintApplies() {
        val (cell, d) = wrongEntries(1).single()
        val g = start; g[cell] = d
        val m = HintEngine.run(req(HintKind.FORCED_CELL, g), open) as HintOutcome.Message
        assertEquals(setOf(cell), m.cells)
        assertTrue(m.text, m.text.contains("cannot be right"))

        val ok = start
        for (i in ok.indices.filter { ok[it] == 0 }.take(6)) ok[i] = solution[i]
        // nothing wrong: the same hint points at a correct, forced cell instead
        val fine = HintEngine.run(req(HintKind.FORCED_CELL, ok), open) as HintOutcome.Message
        assertTrue(fine.text, fine.text.startsWith("Look at"))
        assertEquals(1, fine.cells.size)
        assertEquals(0, ok[fine.cells.first()])
        // and reveal fills in a correct value rather than replacing anything
        val rev = HintEngine.run(req(HintKind.REVEAL, ok), open) as HintOutcome.Reveal
        assertEquals(solution[rev.cell], rev.digit)
    }

    @Test
    fun everyWrongEntryIsFoundWhenSeveralExist() {
        val wrong = wrongEntries(2)
        val g = start; for ((c, d) in wrong) g[c] = d
        val m = HintEngine.run(req(HintKind.FORCED_CELL, g), open) as HintOutcome.Message
        assertEquals(wrong.map { it.first }.toSet(), m.cells)
    }

    @Test
    fun fixReplacesTheWrongEntryWithTheForcedValue() {
        val wrong = wrongEntries(2)
        val g = start; for ((c, d) in wrong) g[c] = d
        val r = HintEngine.run(req(HintKind.REVEAL, g), open) as HintOutcome.Replace
        assertEquals(wrong[0].first, r.cell)
        assertEquals(solution[r.cell], r.digit)
        // with a selection, the selected wrong entry is the one fixed
        val r2 = HintEngine.run(req(HintKind.REVEAL, g, selected = wrong[1].first), open) as HintOutcome.Replace
        assertEquals(wrong[1].first, r2.cell)
        assertEquals(solution[r2.cell], r2.digit)
    }

    @Test
    fun fixOnlyRemovesWhenTheRightValueIsNotForced() {
        val p = multi(2, 71)
        val sols = SudokuSolver.enumerate(layout, p.puzzle, 5).solutions
        assertEquals(2, sols.size)
        val cell = p.puzzle.indices.first { p.puzzle[it] == 0 && sols[0][it] != sols[1][it] }
        val d = (1..9).first { v ->
            v != sols[0][cell] && v != sols[1][cell] &&
                SudokuRules.conflicts(layout, p.puzzle.copyOf().also { it[cell] = v }).isEmpty()
        }
        val g = p.puzzle.copyOf(); g[cell] = d
        val r = HintEngine.run(req(HintKind.REVEAL, g, p.puzzle), open) as HintOutcome.Replace
        assertEquals(cell, r.cell)
        assertEquals("not forced, so nothing may be filled in", 0, r.digit)
        assertTrue(r.text, r.text.contains("not forced"))
    }

    @Test
    fun entriesFromDifferentSolutionsAreReportedAsAConflictOnlyTogether() {
        val p = multi(2, 72)
        val sols = SudokuSolver.enumerate(layout, p.puzzle, 5).solutions
        val diff = p.puzzle.indices.filter { p.puzzle[it] == 0 && sols[0][it] != sols[1][it] }
        val a = diff[0]
        val b = diff.first { it != a && sols[0][it] != sols[1][it] }
        val g = p.puzzle.copyOf(); g[a] = sols[0][a]; g[b] = sols[1][b]
        val w = HintEngine.run(req(HintKind.FORCED_CELL, g, p.puzzle), open) as HintOutcome.Message
        assertTrue(w.text, w.text.contains("cannot all be right together"))
        assertEquals(setOf(a, b), w.cells)
        val f = HintEngine.run(req(HintKind.REVEAL, g, p.puzzle), open) as HintOutcome.Message
        assertFalse("no single entry can be picked to replace", f.countsAsHint)
    }

    @Test
    fun aFinishedCorrectGridSaysSoInsteadOfNoSafeCells() {
        for (k in HintKind.entries) {
            val r = HintEngine.run(req(k, solution), open)
            if (k == HintKind.COUNT) continue
            val m = r as HintOutcome.Message
            assertEquals("$k", HintEngine.ALREADY_COMPLETE, m.text)
            assertFalse(m.countsAsHint)
        }
    }

    @Test
    fun newHintsRespectBudgetsLikeTheOthers() {
        val (cell, d) = wrongEntries(1).single()
        val g = start; g[cell] = d
        val expired = SearchLimits(deadlineNanos = System.nanoTime() - 1)
        for (k in listOf(HintKind.FORCED_CELL, HintKind.REVEAL)) {
            val m = HintEngine.run(req(k, g), expired) as HintOutcome.Message
            assertTrue("$k: ${m.text}", m.text.contains("couldn't decide"))
            assertFalse(m.countsAsHint)
        }
    }

    // ---------- Akari ----------

    private fun akari(n: Int, seed: Long, policy: SolutionPolicy = SolutionPolicy.ONE, d: Difficulty = Difficulty.MEDIUM) =
        (AkariGenerator.generate(
            AkariConfig(n, AkariConfig.defaultBlackPercent(n), d, null, seed, policy), SearchLimits.withTimeoutMs(60_000)
        ) as AkariOutcome.Success).puzzle

    private fun areq(kind: HintKind, p: AkariPuzzle, bulbs: BooleanArray) =
        AkariHintRequest(kind, p, bulbs, BooleanArray(p.cells), AkariSolutionCache(p), 5)

    @Test
    fun aWrongBulbIsHighlightedAndFixedByRemovingItWithADot() {
        val g = akari(7, 3)
        val p = g.puzzle
        val wrong = p.whiteCells.first { c ->
            !g.solution[c] && AkariRules.violations(p, BooleanArray(p.cells).also { it[c] = true }).isEmpty()
        }
        val bulbs = BooleanArray(p.cells).also { it[wrong] = true }
        val h = AkariHintEngine.run(areq(HintKind.FORCED_CELL, p, bulbs), open) as HintOutcome.Message
        assertEquals(setOf(wrong), h.cells)
        val f = AkariHintEngine.run(areq(HintKind.REVEAL, p, bulbs), open) as HintOutcome.Replace
        assertEquals(wrong, f.cell); assertEquals(2, f.digit)

        val good = BooleanArray(p.cells).also { b -> g.solution.indices.filter { g.solution[it] }.take(2).forEach { b[it] = true } }
        val fine = AkariHintEngine.run(areq(HintKind.FORCED_CELL, p, good), open) as HintOutcome.Message
        assertTrue(fine.text, fine.text.startsWith("Look at"))
        assertEquals(1, fine.cells.size)
        assertTrue(AkariHintEngine.run(areq(HintKind.REVEAL, p, good), open) is HintOutcome.Reveal)
    }

    @Test
    fun akariBulbsFromDifferentSolutionsConflictOnlyTogether() {
        val g = akari(7, 5, SolutionPolicy.exactly(2), Difficulty.EASY)
        val p = g.puzzle
        val sols = AkariSolver.enumerate(p, AkariSolver.initialState(p), 5).solutions
        assertEquals(2, sols.size)
        val only0 = p.whiteCells.filter { sols[0][it] == 1 && sols[1][it] != 1 }
        val only1 = p.whiteCells.filter { sols[1][it] == 1 && sols[0][it] != 1 }
        if (only0.isEmpty() || only1.isEmpty()) return
        val bulbs = BooleanArray(p.cells).also { it[only0[0]] = true; it[only1[0]] = true }
        val w = AkariHintEngine.run(areq(HintKind.FORCED_CELL, p, bulbs), open) as HintOutcome.Message
        assertTrue(w.text, w.text.contains("cannot all be right together"))
        assertEquals(setOf(only0[0], only1[0]), w.cells)
        val f = AkariHintEngine.run(areq(HintKind.REVEAL, p, bulbs), open) as HintOutcome.Message
        assertFalse(f.countsAsHint)
    }

    @Test
    fun aFinishedCorrectAkariSaysSoForEveryHint() {
        val g = akari(7, 4)
        for (k in HintKind.entries) {
            if (k == HintKind.COUNT) continue
            val m = AkariHintEngine.run(areq(k, g.puzzle, g.solution), open) as HintOutcome.Message
            assertEquals("$k", AkariHintEngine.ALREADY_COMPLETE, m.text)
            assertFalse(m.countsAsHint)
        }
    }
}
