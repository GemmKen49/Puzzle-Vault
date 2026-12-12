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

/** Backtracking solver (bitmasks + fewest-candidates-first) for standard 9x9 Sudoku. */
object SudokuSolver {

    fun countSolutions(
        grid: IntArray,
        limit: Int = 2,
        limits: SearchLimits = SearchLimits()
    ): CountOutcome {
        require(limit >= 1)
        val s = Search(grid, limits, null, limit)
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
        grid: IntArray,
        rng: Random? = null,
        limits: SearchLimits = SearchLimits()
    ): SolveResult<IntArray> {
        val s = Search(grid, limits, rng, 1)
        s.run()
        val found = s.first
        return when {
            found != null -> SolveResult.Solved(found)
            s.stop == StopReason.CANCELLED -> SolveResult.Cancelled
            s.stop == StopReason.TIMED_OUT -> SolveResult.TimedOut
            else -> SolveResult.NoSolutionProven
        }
    }

    private const val ALL = 0x3FE // bits 1..9

    private class Search(
        grid: IntArray,
        private val limits: SearchLimits,
        private val rng: Random?,
        private val maxSolutions: Int
    ) {
        private val g = grid.copyOf()
        private val rows = IntArray(SIZE)
        private val cols = IntArray(SIZE)
        private val boxes = IntArray(SIZE)
        private var valid = true
        private var nodes = 0L

        var solutions = 0
        var first: IntArray? = null
        var stop: StopReason? = null

        init {
            require(grid.size == CELLS)
            for (i in 0 until CELLS) {
                val v = g[i]
                if (v == 0) continue
                if (v !in 1..SIZE) { valid = false; continue }
                val bit = 1 shl v
                val r = i / SIZE; val c = i % SIZE; val b = r / 3 * 3 + c / 3
                if ((rows[r] or cols[c] or boxes[b]) and bit != 0) valid = false
                rows[r] = rows[r] or bit; cols[c] = cols[c] or bit; boxes[b] = boxes[b] or bit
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
            var bestCount = 10
            for (i in 0 until CELLS) {
                if (g[i] != 0) continue
                val r = i / SIZE; val c = i % SIZE
                val avail = ALL and (rows[r] or cols[c] or boxes[r / 3 * 3 + c / 3]).inv()
                val n = Integer.bitCount(avail)
                if (n < bestCount) {
                    best = i; bestMask = avail; bestCount = n
                    if (n <= 1) break
                }
            }
            if (best == -1) {
                solutions++
                if (first == null) first = g.copyOf()
                return
            }
            if (bestCount == 0) return

            val digits = IntArray(bestCount)
            var k = 0
            for (d in 1..SIZE) if (bestMask and (1 shl d) != 0) digits[k++] = d
            if (rng != null) {
                for (a in digits.size - 1 downTo 1) {
                    val b = rng.nextInt(a + 1)
                    val t = digits[a]; digits[a] = digits[b]; digits[b] = t
                }
            }
            val r = best / SIZE; val c = best % SIZE; val b = r / 3 * 3 + c / 3
            for (d in digits) {
                val bit = 1 shl d
                g[best] = d
                rows[r] = rows[r] or bit; cols[c] = cols[c] or bit; boxes[b] = boxes[b] or bit
                dfs()
                g[best] = 0
                rows[r] = rows[r] and bit.inv(); cols[c] = cols[c] and bit.inv(); boxes[b] = boxes[b] and bit.inv()
                if (stop != null || solutions >= maxSolutions) return
            }
        }
    }
}
