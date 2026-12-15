package com.dazzle.puzzlev

import com.dazzle.puzzlev.engine.SearchLimits
import com.dazzle.puzzlev.engine.StopReason
import com.dazzle.puzzlev.puzzles.akari.AkariAnalyzer
import com.dazzle.puzzlev.puzzles.akari.AkariConfig
import com.dazzle.puzzlev.puzzles.akari.AkariForm
import com.dazzle.puzzlev.puzzles.akari.AkariGenerator
import com.dazzle.puzzlev.puzzles.akari.AkariHintEngine
import com.dazzle.puzzlev.puzzles.akari.AkariHintRequest
import com.dazzle.puzzlev.puzzles.akari.AkariLogic
import com.dazzle.puzzlev.puzzles.akari.AkariOutcome
import com.dazzle.puzzlev.puzzles.akari.AkariPresets
import com.dazzle.puzzlev.puzzles.akari.AkariPuzzle
import com.dazzle.puzzlev.puzzles.akari.AkariPuzzleInfo
import com.dazzle.puzzlev.puzzles.akari.AkariRules
import com.dazzle.puzzlev.puzzles.akari.AkariSolutionCache
import com.dazzle.puzzlev.puzzles.akari.AkariSolver
import com.dazzle.puzzlev.puzzles.akari.GeneratedAkari
import com.dazzle.puzzlev.puzzles.sudoku.CountOutcome
import com.dazzle.puzzlev.puzzles.sudoku.Difficulty
import com.dazzle.puzzlev.puzzles.sudoku.HintKind
import com.dazzle.puzzlev.puzzles.sudoku.HintOutcome
import com.dazzle.puzzlev.puzzles.sudoku.PossibilityAnalyzer.Completion
import com.dazzle.puzzlev.puzzles.sudoku.SolutionPolicy
import com.dazzle.puzzlev.engine.SolveResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class AkariTest {
    private val open = SearchLimits()

    // ---------- helpers ----------

    private fun brute(p: AkariPuzzle): Int {
        val w = p.whiteCells
        var count = 0
        for (mask in 0 until (1 shl w.size)) {
            val b = BooleanArray(p.cells)
            for (i in w.indices) if (mask and (1 shl i) != 0) b[w[i]] = true
            if (AkariRules.isSolved(p, b)) count++
        }
        return count
    }

    private fun randomSmall(rng: Random): AkariPuzzle {
        val n = 4
        val chars = CharArray(n * n) { if (rng.nextInt(100) < 30) '#' else '.' }
        val tmp = AkariPuzzle(n, String(chars))
        for (i in chars.indices) if (chars[i] == '#' && rng.nextInt(100) < 60) chars[i] = '0' + rng.nextInt(tmp.adjacent[i].size + 1)
        return AkariPuzzle(n, String(chars))
    }

    private fun gen(cfg: AkariConfig): GeneratedAkari {
        val o = AkariGenerator.generate(cfg, SearchLimits.withTimeoutMs(60_000))
        assertTrue("expected success for $cfg but was $o", o is AkariOutcome.Success)
        return (o as AkariOutcome.Success).puzzle
    }

    private fun config(size: Int, d: Difficulty, seed: Long, policy: SolutionPolicy = SolutionPolicy.ONE, cluePercent: Int? = null) =
        AkariConfig(size, AkariConfig.defaultBlackPercent(size), d, cluePercent, seed, policy)

    private fun allSolutions(p: AkariPuzzle): List<IntArray> {
        val e = AkariSolver.enumerate(p, AkariSolver.initialState(p), 100)
        assertTrue(e.complete)
        return e.solutions
    }

    private fun req(kind: HintKind, p: AkariPuzzle, bulbs: BooleanArray = BooleanArray(p.cells), dots: BooleanArray = BooleanArray(p.cells)) =
        AkariHintRequest(kind, p, bulbs, dots, AkariSolutionCache(p), 5)

    // ---------- model and rules ----------

    @Test
    fun segmentsAndVisibilityFollowBlackCells() {
        val p = AkariPuzzle(4, "..#.....#...1...")
        // row 0: cells 0,1 | 3 ; cell 2 is black
        assertTrue(p.black[2] && p.clue[2] == -1)
        assertEquals(1, p.clue.count { it == 1 })
        assertEquals(listOf(1), p.visible[0].filter { it / 4 == 0 }.toList())   // 0 sees 1 but not 3 (blocked by black 2)
        assertTrue(3 !in p.visible[0])
        assertTrue(p.visible[2].isEmpty())
        assertEquals("..#.....#...1...", p.layoutString())
    }

    @Test
    fun bulbsLightLinesAndConflictsAreFound() {
        val p = AkariPuzzle(3, ".........")  // all white 3x3
        val b = BooleanArray(9); b[0] = true; b[8] = true
        assertTrue(AkariRules.conflictingBulbs(p, b).isEmpty())   // opposite corners do not see each other
        assertEquals(1, AkariRules.unlitCount(p, b))               // only the centre is dark
        b[1] = true                                                // same row as cell 0
        assertEquals(setOf(0, 1), AkariRules.conflictingBulbs(p, b))
    }

    @Test
    fun cluesAreCheckedExactly() {
        val p = AkariPuzzle(3, ".1.......")   // the 1 at cell 1 has neighbours 0, 2, 4
        val b = BooleanArray(9)
        assertFalse(AkariRules.isSolved(p, b))
        b[0] = true; b[2] = true
        assertEquals(setOf(1), AkariRules.overfullClues(p, b))
    }

    // ---------- solver ----------

    @Test
    fun solverCountMatchesBruteForceOnRandomBoards() {
        val rng = Random(5)
        var checked = 0
        repeat(250) {
            val p = randomSmall(rng)
            if (p.whiteCells.size > 14) return@repeat
            val c = AkariSolver.countSolutions(p, limit = 1000) as CountOutcome.Counted
            assertEquals(p.layoutString(), brute(p), c.count)
            assertFalse(c.capped)
            checked++
        }
        assertTrue(checked > 100)
    }

    @Test
    fun impossiblePuzzleIsProvenEmptyOnlyWhenTheSearchCompletes() {
        val p = AkariPuzzle(3, "4........") // a 4 in the corner has only 2 neighbours
        val e = AkariSolver.enumerate(p, AkariSolver.initialState(p), 5)
        assertTrue(e.solutions.isEmpty() && e.complete)
        val stopped = AkariSolver.enumerate(p, AkariSolver.initialState(p), 5, SearchLimits(deadlineNanos = System.nanoTime() - 1))
        assertTrue(stopped.solutions.isEmpty() && !stopped.complete)
        assertEquals(StopReason.TIMED_OUT, stopped.stop)
        assertEquals(CountOutcome.Cancelled, AkariSolver.countSolutions(p, limit = 2, limits = SearchLimits(isCancelled = { true })))
    }

    // ---------- logic grading ----------

    @Test
    fun everyLogicalStepAgreesWithTheUniqueSolution() {
        for (d in Difficulty.entries) for (seed in 1L..3L) {
            val g = gen(config(7, d, seed))
            val sol = AkariSolver.solve(g.puzzle) as SolveResult.Solved
            val chain = AkariLogic.chain(g.puzzle, AkariSolver.initialState(g.puzzle), 2)
            for (s in chain.steps) assertEquals("$d seed $seed step at ${s.cell}", sol.solution[s.cell], s.value)
        }
    }

    @Test
    fun easyNeedsNoGuessingMediumNeedsAFewTests() {
        for (seed in 1L..4L) {
            assertEquals(1, gen(config(7, Difficulty.EASY, seed)).grade)
            assertEquals(2, gen(config(7, Difficulty.MEDIUM, seed)).grade)
            assertEquals(3, gen(config(7, Difficulty.HARD, seed)).grade)
        }
    }

    @Test
    fun nextBulbStepIsAlwaysARealBulb() {
        val g = gen(config(10, Difficulty.MEDIUM, 9))
        val sol = AkariSolver.bulbsOf(g.puzzle, (AkariSolver.solve(g.puzzle) as SolveResult.Solved).solution)
        val bulbs = BooleanArray(g.puzzle.cells)
        var guard = 0
        while (guard++ < 200) {
            val step = AkariLogic.nextBulbStep(g.puzzle, bulbs, 2) ?: break
            assertTrue("step ${step.cell} must be a bulb in the solution", sol[step.cell])
            bulbs[step.cell] = true
        }
        assertTrue("stepping places every bulb", AkariRules.isSolved(g.puzzle, bulbs))
    }

    // ---------- generator ----------

    @Test
    fun sameSeedReproducesThePuzzle() {
        val a = gen(config(10, Difficulty.MEDIUM, 77)); val b = gen(config(10, Difficulty.MEDIUM, 77))
        assertEquals(a.puzzle.layoutString(), b.puzzle.layoutString())
        assertEquals(a.grade, b.grade)
        assertTrue(gen(config(10, Difficulty.MEDIUM, 78)).puzzle.layoutString() != a.puzzle.layoutString())
    }

    @Test
    fun everySizeGeneratesUniquePuzzlesWhoseStoredSolutionIsValid() {
        for (size in AkariConfig.SIZES) for (d in Difficulty.entries) {
            val g = gen(config(size, d, 5))
            assertTrue("stored solution valid", AkariRules.isSolved(g.puzzle, g.solution))
            assertEquals("$size $d", CountOutcome.Counted(1, capped = false), AkariSolver.countSolutions(g.puzzle, limit = 2))
            assertEquals(1, g.solutionCount)
        }
    }

    @Test
    fun exactNAndRangePoliciesHoldByIndependentCount() {
        for (n in listOf(2, 3)) {
            val g = gen(config(7, Difficulty.EASY, 11, SolutionPolicy.exactly(n)))
            assertEquals(n, g.solutionCount)
            assertEquals(CountOutcome.Counted(n, capped = false), AkariSolver.countSolutions(g.puzzle, limit = n + 1))
            assertNull(g.grade)
        }
        val r = gen(config(7, Difficulty.EASY, 12, SolutionPolicy.range(2, 5)))
        val c = AkariSolver.countSolutions(r.puzzle, limit = 6) as CountOutcome.Counted
        assertTrue(!c.capped && c.count in 2..5)
    }

    @Test
    fun unrestrictedPolicyHonoursTheClueShare() {
        val g = gen(config(10, Difficulty.EASY, 4, SolutionPolicy.ANY, cluePercent = 40))
        assertEquals(GeneratedAkari.targetClues(40, g.allClues), g.clues)
        assertNull(g.solutionCount)
    }

    @Test
    fun budgetsAndValidationAreReportedHonestly() {
        val cfg = config(7, Difficulty.EASY, 1)
        assertEquals(AkariOutcome.TimedOut, AkariGenerator.generate(cfg, SearchLimits(deadlineNanos = System.nanoTime() - 1)))
        assertEquals(AkariOutcome.Cancelled, AkariGenerator.generate(cfg, SearchLimits(isCancelled = { true })))
        var threw = false
        try { AkariConfig(6, 25, Difficulty.EASY, null, 1) } catch (_: IllegalArgumentException) { threw = true }
        assertTrue(threw)
    }

    // ---------- hints ----------

    @Test
    fun progressAcceptsTheStartAndAProvenWrongBulbIsAContradiction() {
        val g = gen(config(7, Difficulty.MEDIUM, 3))
        val p = g.puzzle
        val m = AkariHintEngine.run(req(HintKind.PROGRESS, p), open) as HintOutcome.Message
        assertTrue(m.text, m.text.contains("exactly one way"))

        var found = false
        for (c in p.whiteCells) {
            if (g.solution[c]) continue
            val b = BooleanArray(p.cells); b[c] = true
            if (AkariRules.violations(p, b).isNotEmpty()) continue
            val comp = AkariAnalyzer.completion(p, b, null, open)
            assertTrue("bulb at $c is not in the unique solution", comp is Completion.Contradiction)
            assertFalse((comp as Completion.Contradiction).byRules)
            found = true; break
        }
        assertTrue(found)
    }

    @Test
    fun ruleBreakingBulbsAreHighlighted() {
        val p = AkariPuzzle(3, ".........")
        val b = BooleanArray(9); b[0] = true; b[1] = true
        val c = AkariAnalyzer.completion(p, b, null, open) as Completion.Contradiction
        assertTrue(c.byRules && c.conflictingCells == setOf(0, 1))
    }

    @Test
    fun forcedCellsEqualTheValuesSharedByAllSolutions_bothStrategies() {
        for (seed in listOf(21L, 22L, 23L)) {
            val g = gen(config(7, Difficulty.EASY, seed, SolutionPolicy.exactly(3)))
            val p = g.puzzle
            val sols = allSolutions(p)
            assertEquals(3, sols.size)
            val shared = HashMap<Int, Int>()
            for (c in p.whiteCells) { val vs = sols.map { it[c] }.distinct(); if (vs.size == 1) shared[c] = vs[0] }
            for (cap in listOf(AkariAnalyzer.ENUMERATION_CAP, 1)) {
                val a = AkariAnalyzer.analyze(p, BooleanArray(p.cells), null, open, null, cap) as AkariAnalyzer.Analysis.Found
                assertTrue(a.possibilities.complete)
                val got = a.possibilities.forcedCells().associateWith { a.possibilities.forcedValue(it)!! }
                assertEquals("seed=$seed cap=$cap", shared, got)
            }
        }
    }

    @Test
    fun anyBulbSetFromAnotherValidSolutionIsCompatible() {
        val g = gen(config(7, Difficulty.EASY, 31, SolutionPolicy.exactly(2)))
        val p = g.puzzle
        for (s in allSolutions(p)) {
            val b = AkariSolver.bulbsOf(p, s)
            assertTrue(AkariAnalyzer.completion(p, b, null, open) is Completion.Compatible)
        }
    }

    @Test
    fun hintTypesBehave() {
        val g = gen(config(10, Difficulty.MEDIUM, 6))
        val p = g.puzzle
        val sol = g.solution

        val forced = AkariHintEngine.run(req(HintKind.FORCED_CELL, p), open) as HintOutcome.Message
        assertEquals(1, forced.cells.size)
        assertTrue(forced.countsAsHint)

        val reveal = AkariHintEngine.run(req(HintKind.REVEAL, p), open) as HintOutcome.Reveal
        assertEquals(if (sol[reveal.cell]) 1 else 2, reveal.digit)

        val tech = AkariHintEngine.run(req(HintKind.TECHNIQUE, p), open) as HintOutcome.Message
        assertTrue(tech.text, tech.text.contains("bulb goes at"))
        assertTrue(tech.cells.any { sol[it] })

        val count = AkariHintEngine.run(req(HintKind.COUNT, p), open) as HintOutcome.Message
        assertTrue(count.text, count.text.contains("exactly one solution"))
        assertFalse(count.countsAsHint)
    }

    @Test
    fun revealPrefersABulbAndSkipsDotsAlreadyPlaced() {
        val g = gen(config(7, Difficulty.EASY, 8))
        val p = g.puzzle
        val dots = BooleanArray(p.cells)
        // mark every forced "no bulb" cell as a dot; the reveal must then be a bulb (the only thing left to place)
        val a = AkariAnalyzer.analyze(p, BooleanArray(p.cells), null, open) as AkariAnalyzer.Analysis.Found
        for (c in a.possibilities.forcedCells()) if (a.possibilities.forcedValue(c) == 2) dots[c] = true
        val r = AkariHintEngine.run(req(HintKind.REVEAL, p, dots = dots), open) as HintOutcome.Reveal
        assertEquals(1, r.digit)
    }

    @Test
    fun timeoutsAndCancellationsNeverBecomeContradictions() {
        val g = gen(config(7, Difficulty.MEDIUM, 3))
        val p = g.puzzle
        val wrong = p.whiteCells.first { c ->
            !g.solution[c] && AkariRules.violations(p, BooleanArray(p.cells).also { it[c] = true }).isEmpty()
        }
        val bulbs = BooleanArray(p.cells).also { it[wrong] = true }
        val expired = SearchLimits(deadlineNanos = System.nanoTime() - 1)
        for (k in HintKind.entries) {
            val m = AkariHintEngine.run(req(k, p, bulbs), expired) as HintOutcome.Message
            assertTrue("$k: ${m.text}", m.text.contains("couldn't decide"))
            assertFalse(m.countsAsHint)
        }
        val c = AkariHintEngine.run(req(HintKind.PROGRESS, p, bulbs), SearchLimits(isCancelled = { true })) as HintOutcome.Message
        assertEquals("Cancelled.", c.text)
    }

    @Test
    fun cachedSolutionProvesCompatibilityWithoutSearch() {
        val g = gen(config(7, Difficulty.EASY, 2))
        val p = g.puzzle
        val cache = AkariSolutionCache(p)
        assertTrue(cache.add((AkariSolver.solve(p) as SolveResult.Solved).solution))
        val bulbs = BooleanArray(p.cells)
        g.solution.indices.filter { g.solution[it] }.take(2).forEach { bulbs[it] = true }
        val expired = SearchLimits(deadlineNanos = System.nanoTime() - 1)
        assertTrue(AkariAnalyzer.completion(p, bulbs, cache, expired) is Completion.Compatible)
        assertFalse(cache.add(IntArray(p.cells)))
    }

    // ---------- configuration ----------

    @Test
    fun presetsAreValidAndGenerate() {
        assertTrue(AkariPresets.all.size >= 6)
        for (pr in AkariPresets.all) {
            assertNull("${pr.name}: ${pr.form.validate()}", pr.form.validate())
            gen(pr.form.toConfig(13))
        }
    }

    @Test
    fun formNormalizationAndValidation() {
        val n = AkariForm(size = 9, blackPercent = 99, cluePercent = 5, policy = "RANGE", policyMin = 9, policyMax = 2).normalized()
        assertEquals(7, n.size); assertEquals(AkariConfig.MAX_BLACK, n.blackPercent); assertEquals(AkariConfig.MIN_CLUE_PERCENT, n.cluePercent)
        assertTrue(n.policyMin < n.policyMax); assertNull(n.validate())
        assertNotNull(AkariForm(policy = "EXACT", policyN = 1).validate())
        assertNotNull(AkariForm(size = 6).validate())
    }

    @Test
    fun infoDescribesThePuzzle() {
        val info = AkariPuzzleInfo(size = 10, requestedDifficulty = "HARD", actualClues = 12, actualGrade = 2, blackCells = 30)
        assertEquals("10×10 · Medium (requested Hard) · 12 numbers · seed 5", info.describe(5L))
        val multi = AkariPuzzleInfo(size = 7, policy = "EXACT", policyMin = 3, solutionCount = 3, actualClues = 8)
        assertEquals("7×7 · 3 solutions · 8 numbers", multi.describe(null))
        assertEquals("Not graded (more than one solution allowed)", multi.details(1).toMap()["Difficulty"])
    }
}
