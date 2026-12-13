package com.dazzle.puzzlev

import com.dazzle.puzzlev.engine.SearchLimits
import com.dazzle.puzzlev.engine.StopReason
import com.dazzle.puzzlev.puzzles.sudoku.CELLS
import com.dazzle.puzzlev.puzzles.sudoku.Difficulty
import com.dazzle.puzzlev.puzzles.sudoku.GenerationOutcome
import com.dazzle.puzzlev.puzzles.sudoku.GeneratedPuzzle
import com.dazzle.puzzlev.puzzles.sudoku.GeneratorConfig
import com.dazzle.puzzlev.puzzles.sudoku.PossibilityAnalyzer
import com.dazzle.puzzlev.puzzles.sudoku.PossibilityAnalyzer.Analysis
import com.dazzle.puzzlev.puzzles.sudoku.PossibilityAnalyzer.Completion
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PossibilityAnalyzerTest {

    private val layout = SudokuLayout.CLASSIC
    private val puzzle get() = SudokuEngine.testPuzzle()
    private val solution get() = IntArray(CELLS) { SudokuEngine.TEST_SOLUTION[it] - '0' }
    private val open = SearchLimits()

    private fun multi(n: Int, seed: Long, clues: Int? = null): GeneratedPuzzle {
        val cfg = GeneratorConfig(Difficulty.EASY, clues, seed, SudokuSpec(9), SolutionPolicy.exactly(n))
        val out = SudokuGenerator.generate(cfg, SearchLimits.withTimeoutMs(60_000))
        assertTrue("generation: $out", out is GenerationOutcome.Success)
        return (out as GenerationOutcome.Success).puzzle
    }

    private fun allSolutions(p: GeneratedPuzzle): List<IntArray> {
        val e = SudokuSolver.enumerate(SudokuLayout.of(p.config.spec), p.puzzle, 50)
        assertTrue(e.complete)
        return e.solutions
    }

    @Test
    fun uniquePuzzleHasEveryEmptyCellForced() {
        val a = PossibilityAnalyzer.analyze(layout, puzzle, null, open) as Analysis.Found
        assertTrue(a.possibilities.complete)
        val empties = puzzle.indices.filter { puzzle[it] == 0 }
        assertEquals(empties, a.possibilities.forcedCells())
        for (i in empties) assertEquals(solution[i], a.possibilities.forcedValue(i))
    }

    @Test
    fun ruleLegalButWrongEntryIsAProvenContradiction() {
        var checked = 0
        for (cell in puzzle.indices) {
            if (puzzle[cell] != 0) continue
            for (d in 1..9) {
                if (d == solution[cell]) continue
                val g = puzzle.copyOf(); g[cell] = d
                if (SudokuRules.conflicts(layout, g).isNotEmpty()) continue
                val c = PossibilityAnalyzer.completion(layout, g, null, open)
                assertTrue("cell $cell digit $d -> $c", c is Completion.Contradiction)
                assertFalse((c as Completion.Contradiction).byRules)
                if (++checked >= 25) return
            }
        }
        assertTrue(checked > 0)
    }

    @Test
    fun ruleBreakIsReportedAsSuchWithTheCellsInvolved() {
        val g = puzzle.copyOf()
        val empty = g.indices.first { g[it] == 0 }
        // put a digit that already sits in the same row
        val rowMate = (0 until 9).map { empty / 9 * 9 + it }.first { g[it] != 0 }
        g[empty] = g[rowMate]
        val c = PossibilityAnalyzer.completion(layout, g, null, open) as Completion.Contradiction
        assertTrue(c.byRules)
        assertTrue(empty in c.conflictingCells && rowMate in c.conflictingCells)
    }

    @Test
    fun forcedSetMatchesTheValuesSharedByAllSolutions_bothStrategies() {
        for (seed in listOf(11L, 12L, 13L)) {
            val p = multi(3, seed)
            val sols = allSolutions(p)
            val shared = HashMap<Int, Int>()
            for (i in p.puzzle.indices) if (p.puzzle[i] == 0 && sols.map { it[i] }.distinct().size == 1) shared[i] = sols[0][i]

            for (cap in listOf(PossibilityAnalyzer.ENUMERATION_CAP, 1)) { // 1 forces the targeted-query path
                val a = PossibilityAnalyzer.analyze(SudokuLayout.CLASSIC, p.puzzle, null, open, null, cap) as Analysis.Found
                assertTrue("cap=$cap complete", a.possibilities.complete)
                val got = a.possibilities.forcedCells().associateWith { a.possibilities.forcedValue(it)!! }
                assertEquals("seed=$seed cap=$cap", shared, got)
            }
        }
    }

    @Test
    fun anyValidCompletionIsCompatible_notJustOneArbitrarySolution() {
        val p = multi(2, 21)
        val sols = allSolutions(p)
        assertEquals(2, sols.size)
        for (s in sols) {
            val c = PossibilityAnalyzer.completion(SudokuLayout.CLASSIC, s, null, open)
            assertTrue("a full valid solution must be compatible", c is Completion.Compatible)
        }
        // a partial grid taken from the *second* solution is compatible too
        val partial = p.puzzle.copyOf()
        val cells = partial.indices.filter { partial[it] == 0 }.take(10)
        for (i in cells) partial[i] = sols[1][i]
        assertTrue(PossibilityAnalyzer.completion(SudokuLayout.CLASSIC, partial, null, open) is Completion.Compatible)
    }

    @Test
    fun timeoutAndCancelNeverBecomeAContradiction() {
        val g = puzzle.copyOf()
        val cell = g.indices.first { g[it] == 0 }
        g[cell] = (1..9).first { d -> d != solution[cell] && SudokuRules.conflicts(layout, g.copyOf().also { x -> x[cell] = d }).isEmpty() }
        // sanity: with enough time this IS a contradiction
        assertTrue(PossibilityAnalyzer.completion(layout, g, null, open) is Completion.Contradiction)

        val expired = PossibilityAnalyzer.completion(layout, g, null, SearchLimits(deadlineNanos = System.nanoTime() - 1))
        assertEquals(Completion.Unknown(StopReason.TIMED_OUT), expired)
        val cancelled = PossibilityAnalyzer.completion(layout, g, null, SearchLimits(isCancelled = { true }))
        assertEquals(Completion.Unknown(StopReason.CANCELLED), cancelled)

        val a = PossibilityAnalyzer.analyze(layout, g, null, SearchLimits(deadlineNanos = System.nanoTime() - 1))
        assertTrue(a is Analysis.Unknown)
    }

    @Test
    fun cachedSolutionProvesCompatibilityWithoutAnySearch() {
        val cache = SolutionCache(layout, puzzle)
        assertTrue(cache.add(solution))
        val g = puzzle.copyOf()
        for (i in g.indices.filter { g[it] == 0 }.take(5)) g[i] = solution[i]
        val expired = SearchLimits(deadlineNanos = System.nanoTime() - 1)
        assertTrue(PossibilityAnalyzer.completion(layout, g, cache, expired) is Completion.Compatible)
        // but a wrong entry is not vouched for by the cache
        // a rule-legal but wrong entry on the bare puzzle: the cache holds no solution that agrees with it
        var bad: IntArray? = null
        loop@ for (c in puzzle.indices) if (puzzle[c] == 0) for (d in 1..9) {
            if (d == solution[c]) continue
            val t = puzzle.copyOf(); t[c] = d
            if (SudokuRules.conflicts(layout, t).isEmpty()) { bad = t; break@loop }
        }
        assertTrue(PossibilityAnalyzer.completion(layout, bad!!, cache, expired) is Completion.Unknown)
    }

    @Test
    fun cacheRejectsInvalidOrForeignSolutions() {
        val cache = SolutionCache(layout, puzzle)
        val broken = solution.copyOf().also { it[0] = if (it[0] == 1) 2 else 1 }
        assertFalse(cache.add(broken))
        assertFalse(cache.add(IntArray(CELLS)))
        assertTrue(cache.add(solution))
        assertFalse("duplicates are ignored", cache.add(solution))
        assertEquals(1, cache.size)
        assertNull(cache.findCompatible(IntArray(CELLS).also { it[80] = if (solution[80] == 1) 2 else 1 }))
    }

    @Test
    fun partialAnalysisKeepsOnlyProvenFacts() {
        val p = multi(5, 31).let { it } // few solutions: full analysis is cheap and gives ground truth
        val truth = PossibilityAnalyzer.analyze(SudokuLayout.CLASSIC, p.puzzle, null, open, null, 1) as Analysis.Found
        // very sparse unrestricted puzzle: huge solution space, so targeted queries are needed
        val sparse = SudokuGenerator.generate(
            GeneratorConfig(Difficulty.EASY, 22, 5, SudokuSpec(9), SolutionPolicy.ANY), SearchLimits.withTimeoutMs(60_000)
        ) as GenerationOutcome.Success
        var polls = 0
        val limited = SearchLimits(isCancelled = { ++polls > 40 })
        val a = PossibilityAnalyzer.analyze(SudokuLayout.CLASSIC, sparse.puzzle.puzzle, null, limited)
        assertTrue(a is Analysis.Found)
        val part = (a as Analysis.Found).possibilities
        assertFalse("must have been cut short", part.complete)
        assertEquals(StopReason.CANCELLED, part.stop)
        // every digit it calls impossible really is absent from some independently found solution set: check by search
        for (cell in sparse.puzzle.puzzle.indices) {
            if (sparse.puzzle.puzzle[cell] != 0) continue
            for (d in 1..9) if (part.impossible[cell] and (1 shl d) != 0) {
                val g = sparse.puzzle.puzzle.copyOf()
                // digits impossible by the rules are fine; digits proven by search must have no completion
                g[cell] = d
                val e = SudokuSolver.enumerate(SudokuLayout.CLASSIC, g, 1)
                assertTrue("cell $cell digit $d claimed impossible", e.complete && e.solutions.isEmpty())
            }
        }
        assertNotNull(truth)
    }
}
