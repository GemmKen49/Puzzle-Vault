package com.dazzle.puzzlev.puzzles.sudoku

import com.dazzle.puzzlev.engine.SearchLimits
import com.dazzle.puzzlev.engine.SolveResult
import com.dazzle.puzzlev.engine.StopReason
import java.util.Random

/** Outcome of counting solutions. A stopped search never reports a count. */
sealed interface CountOutcome {
    /**
     * [count] solutions were found. If [capped] the search stopped at the requested limit, so the
     * true number is at least [count]; if not capped, [count] is exact (search ran to completion).
     */
    data class Counted(val count: Int, val capped: Boolean) : CountOutcome
    data object TimedOut : CountOutcome
    data object Cancelled : CountOutcome
}

/** Backtracking solver (bitmasks + fewest-candidates-first) for any [SudokuLayout]. */
object SudokuSolver {

    fun countSolutions(
        layout: SudokuLayout,
        grid: IntArray,
        limit: Int = 2,
        limits: SearchLimits = SearchLimits()
    ): CountOutcome {
        require(limit >= 1)
        val s = Search(layout, grid, limits, null, limit)
        s.run()
        return when {
            s.solutions >= limit -> CountOutcome.Counted(s.solutions, capped = true)
            s.stop == StopReason.CANCELLED -> CountOutcome.Cancelled
            s.stop == StopReason.TIMED_OUT -> CountOutcome.TimedOut
            else -> CountOutcome.Counted(s.solutions, capped = false)
        }
    }

    /**
     * Finds one solution. With [rng], digit order is shuffled (used to build random full grids);
     * the result is then a deterministic function of the generator state.
     */
    fun solve(
        layout: SudokuLayout,
        grid: IntArray,
        rng: Random? = null,
        limits: SearchLimits = SearchLimits()
    ): SolveResult<IntArray> {
        val s = Search(layout, grid, limits, rng, 1)
        s.run()
        val found = s.first
        return when {
            found != null -> SolveResult.Solved(found)
            s.stop == StopReason.CANCELLED -> SolveResult.Cancelled
            s.stop == StopReason.TIMED_OUT -> SolveResult.TimedOut
            else -> SolveResult.NoSolutionProven
        }
    }

    /** Result of [enumerate]. [complete] is true only if the whole search tree was explored. */
    class Enumeration(val solutions: List<IntArray>, val complete: Boolean, val stop: StopReason?)

    /**
     * Collects up to [max] distinct solutions. `complete && solutions.isEmpty()` proves that no
     * solution exists; a stopped or capped search proves nothing beyond what it found.
     */
    fun enumerate(
        layout: SudokuLayout,
        grid: IntArray,
        max: Int,
        limits: SearchLimits = SearchLimits()
    ): Enumeration {
        require(max >= 1)
        val found = ArrayList<IntArray>()
        val s = Search(layout, grid, limits, null, max, found)
        s.run()
        return Enumeration(found, complete = s.stop == null && found.size < max, stop = s.stop)
    }

    // ---- classic 9x9 convenience overloads (Milestone 2 API) ----

    fun countSolutions(grid: IntArray, limit: Int = 2, limits: SearchLimits = SearchLimits()): CountOutcome =
        countSolutions(SudokuLayout.CLASSIC, grid, limit, limits)

    fun solve(grid: IntArray, rng: Random? = null, limits: SearchLimits = SearchLimits()): SolveResult<IntArray> =
        solve(SudokuLayout.CLASSIC, grid, rng, limits)

    private class Search(
        private val layout: SudokuLayout,
        grid: IntArray,
        private val limits: SearchLimits,
        private val rng: Random?,
        private val maxSolutions: Int,
        private val collect: MutableList<IntArray>? = null
    ) {
        private val n = layout.size
        private val cells = layout.cells
        private val all = layout.allMask
        private val g = grid.copyOf()

        /** Digits already used by a peer of each cell (bitmask). */
        private val forbid = IntArray(cells)
        /** How many peers of cell i currently hold digit d, at [i * (n + 1) + d]. */
        private val holders = IntArray(cells * (n + 1))
        private var valid = true
        private var nodes = 0L

        /**
         * Counting searches also branch on "where does digit d go in this unit?" when that has fewer
         * options than any single cell (and prune when some digit has no place left). The random-fill
         * search (rng != null) keeps the plain cell branching so seeded grids never change.
         */
        private val enhanced = rng == null
        private val positions = IntArray(n + 1)

        var solutions = 0
        var first: IntArray? = null
        var stop: StopReason? = null

        init {
            require(grid.size == cells)
            for (i in 0 until cells) {
                val v = g[i]
                if (v == 0) continue
                if (v !in 1..n) { valid = false; continue }
                if (forbid[i] and (1 shl v) != 0) valid = false
                place(i, v)
            }
        }

        private fun place(i: Int, d: Int) {
            g[i] = d
            val bit = 1 shl d
            for (p in layout.peers[i]) {
                if (holders[p * (n + 1) + d]++ == 0) forbid[p] = forbid[p] or bit
            }
        }

        private fun unplace(i: Int, d: Int) {
            g[i] = 0
            val bit = 1 shl d
            for (p in layout.peers[i]) {
                if (--holders[p * (n + 1) + d] == 0) forbid[p] = forbid[p] and bit.inv()
            }
        }

        fun run() {
            stop = limits.stopReason()
            if (stop != null || !valid) return
            dfs()
        }

        private fun dfs() {
            if (stop != null || solutions >= maxSolutions) return
            if ((++nodes and 1023L) == 0L) {
                stop = limits.stopReason()
                if (stop != null) return
            }
            var best = -1
            var bestMask = 0
            var bestCount = n + 1
            for (i in 0 until cells) {
                if (g[i] != 0) continue
                val avail = all and forbid[i].inv()
                val c = Integer.bitCount(avail)
                if (c < bestCount) {
                    best = i; bestMask = avail; bestCount = c
                    if (c <= 1) break
                }
            }
            if (best == -1) {
                solutions++
                if (first == null) first = g.copyOf()
                collect?.add(g.copyOf())
                return
            }
            if (bestCount == 0) return

            if (enhanced && bestCount > 1) {
                var unitBest = -1
                var digitBest = 0
                var unitCount = bestCount
                for (ui in layout.units.indices) {
                    val unit = layout.units[ui]
                    java.util.Arrays.fill(positions, 0)
                    var placed = 0
                    for (cell in unit) {
                        val v = g[cell]
                        if (v != 0) {
                            placed = placed or (1 shl v)
                        } else {
                            var m = all and forbid[cell].inv()
                            while (m != 0) {
                                val low = m and -m
                                positions[Integer.numberOfTrailingZeros(low)]++
                                m = m xor low
                            }
                        }
                    }
                    for (d in 1..n) {
                        if (placed and (1 shl d) != 0) continue
                        val c = positions[d]
                        if (c == 0) return // this unit can no longer receive digit d
                        if (c < unitCount) { unitCount = c; unitBest = ui; digitBest = d }
                    }
                }
                if (unitBest != -1) {
                    val bit = 1 shl digitBest
                    for (cell in layout.units[unitBest]) {
                        if (g[cell] != 0 || (all and forbid[cell].inv()) and bit == 0) continue
                        place(cell, digitBest)
                        dfs()
                        unplace(cell, digitBest)
                        if (stop != null || solutions >= maxSolutions) return
                    }
                    return
                }
            }

            val digits = IntArray(bestCount)
            var k = 0
            for (d in 1..n) if (bestMask and (1 shl d) != 0) digits[k++] = d
            if (rng != null) {
                for (a in digits.size - 1 downTo 1) {
                    val b = rng.nextInt(a + 1)
                    val t = digits[a]; digits[a] = digits[b]; digits[b] = t
                }
            }
            for (d in digits) {
                place(best, d)
                dfs()
                unplace(best, d)
                if (stop != null || solutions >= maxSolutions) return
            }
        }
    }
}
