package com.dazzle.puzzlev.puzzles.sudoku

import com.dazzle.puzzlev.engine.SearchLimits
import com.dazzle.puzzlev.engine.SolveResult
import com.dazzle.puzzlev.engine.StopReason

/**
 * Possibility-aware analysis of the player's current grid. Nothing here compares the grid with one
 * arbitrarily chosen solution: a grid is "compatible" if at least one valid completion exists, and
 * a value is "forced" only if every valid completion uses it.
 *
 * Proof rules:
 * - a contradiction is reported only when the search completed (or a rule is broken outright);
 * - a stopped search (timeout / cancel) yields [Unknown] or a partial analysis, never a contradiction;
 * - a value counts as impossible only after a completed search showed no completion has it.
 */
object PossibilityAnalyzer {

    /** Solutions enumerated up front; bigger solution spaces switch to targeted queries. */
    const val ENUMERATION_CAP = 64

    sealed interface Completion {
        /**
         * At least one valid completion exists. [count] completions were found; [exact] is true if
         * that is the total, false if it is only a lower bound ("at least").
         */
        data class Compatible(val count: Int, val exact: Boolean) : Completion
        /** Proven: no valid completion exists. [byRules] means two entries already break a rule. */
        data class Contradiction(val byRules: Boolean, val conflictingCells: Set<Int> = emptySet()) : Completion
        /** The budget ran out or the search was cancelled; nothing is proven either way. */
        data class Unknown(val reason: StopReason) : Completion
    }

    /** Is the grid still completable? Uses cached solutions first, then a bounded enumeration. */
    fun completion(
        layout: SudokuLayout,
        grid: IntArray,
        cache: SolutionCache?,
        limits: SearchLimits,
        maxCount: Int = ENUMERATION_CAP
    ): Completion {
        val conflicts = SudokuRules.conflicts(layout, grid)
        if (conflicts.isNotEmpty()) return Completion.Contradiction(byRules = true, conflictingCells = conflicts)

        val e = SudokuSolver.enumerate(layout, grid, maxCount, limits)
        cache?.addAll(e.solutions)
        return when {
            e.solutions.isNotEmpty() -> Completion.Compatible(e.solutions.size, exact = e.complete)
            e.complete -> Completion.Contradiction(byRules = false)
            else -> {
                // Nothing found before the stop. A previously cached solution would still prove compatibility.
                val cached = cache?.findCompatible(grid)
                if (cached != null) Completion.Compatible(1, exact = false)
                else Completion.Unknown(e.stop ?: StopReason.TIMED_OUT)
            }
        }
    }

    /**
     * Which digits each empty cell can still take.
     * [feasible]: digits seen in some valid completion. [impossible]: digits proven absent from all.
     * For a cell, `feasible and impossible` never overlap; digits in neither are undecided.
     */
    class Possibilities(
        val layout: SudokuLayout,
        val grid: IntArray,
        val feasible: IntArray,
        val impossible: IntArray,
        /** True if every examined cell was fully decided (no query was cut short). */
        val complete: Boolean,
        val stop: StopReason?
    ) {
        private val all get() = layout.allMask

        /** Digits still undecided for [cell] (neither seen nor ruled out). */
        fun undecided(cell: Int): Int = all and feasible[cell].inv() and impossible[cell].inv()

        /** The value every valid completion gives [cell], or null if not (yet) proven forced. */
        fun forcedValue(cell: Int): Int? {
            if (grid[cell] != 0) return null
            val f = feasible[cell]
            return if (Integer.bitCount(f) == 1 && undecided(cell) == 0) Integer.numberOfTrailingZeros(f) else null
        }

        /** Digits proven possible for [cell] (what some valid completion uses). */
        fun possibleDigits(cell: Int): List<Int> = (1..layout.size).filter { feasible[cell] and (1 shl it) != 0 }

        fun forcedCells(): List<Int> = grid.indices.filter { forcedValue(it) != null }
    }

    sealed interface Analysis {
        data class Found(val possibilities: Possibilities) : Analysis
        data class Contradiction(val byRules: Boolean, val conflictingCells: Set<Int>) : Analysis
        data class Unknown(val reason: StopReason) : Analysis
    }

    /**
     * Determines, for the empty cells in [onlyCells] (all empty cells if null), which values are
     * possible. Small solution spaces are enumerated completely; larger ones use targeted
     * queries ("is there a completion with this cell = d?") that learn from every solution they find.
     */
    fun analyze(
        layout: SudokuLayout,
        grid: IntArray,
        cache: SolutionCache?,
        limits: SearchLimits,
        onlyCells: Set<Int>? = null,
        enumerationCap: Int = ENUMERATION_CAP
    ): Analysis {
        val conflicts = SudokuRules.conflicts(layout, grid)
        if (conflicts.isNotEmpty()) return Analysis.Contradiction(byRules = true, conflictingCells = conflicts)

        val n = layout.size
        val cells = layout.cells
        val feasible = IntArray(cells)
        val impossible = IntArray(cells)

        fun learn(solution: IntArray) {
            for (i in 0 until cells) if (grid[i] == 0) feasible[i] = feasible[i] or (1 shl solution[i])
        }

        // Cached solutions that match the grid are already proofs of feasibility.
        cache?.compatible(grid)?.forEach { learn(it) }

        val e = SudokuSolver.enumerate(layout, grid, enumerationCap, limits)
        cache?.addAll(e.solutions)
        e.solutions.forEach { learn(it) }

        if (e.solutions.isEmpty()) {
            return when {
                e.complete -> Analysis.Contradiction(byRules = false, conflictingCells = emptySet())
                feasible.all { it == 0 } && cache?.findCompatible(grid) == null ->
                    Analysis.Unknown(e.stop ?: StopReason.TIMED_OUT)
                else -> Analysis.Found(Possibilities(layout, grid, feasible, impossible, complete = false, stop = e.stop))
            }
        }

        val targets = (0 until cells).filter { grid[it] == 0 && (onlyCells == null || it in onlyCells) }

        if (e.complete) {
            // Every completion has been seen: whatever was not seen is impossible.
            for (i in 0 until cells) if (grid[i] == 0) impossible[i] = layout.allMask and feasible[i].inv()
            return Analysis.Found(Possibilities(layout, grid, feasible, impossible, complete = true, stop = null))
        }

        // Large solution space: ask targeted questions, fewest-candidate cells first.
        val forbidden = IntArray(cells)
        for (i in 0 until cells) {
            if (grid[i] != 0) continue
            var mask = 0
            for (p in layout.peers[i]) if (grid[p] != 0) mask = mask or (1 shl grid[p])
            forbidden[i] = mask
            impossible[i] = mask // a peer already holds this digit: impossible by the rules
        }
        val order = targets.sortedBy { Integer.bitCount(layout.allMask and forbidden[it].inv()) }
        var stop: StopReason? = null
        var complete = true
        outer@ for (cell in order) {
            for (d in 1..n) {
                val bit = 1 shl d
                if (feasible[cell] and bit != 0 || impossible[cell] and bit != 0) continue
                val reason = limits.stopReason()
                if (reason != null) { stop = reason; complete = false; break@outer }
                val trial = grid.copyOf()
                trial[cell] = d
                when (val r = SudokuSolver.solve(layout, trial, null, limits)) {
                    is SolveResult.Solved -> { learn(r.solution); cache?.add(r.solution) }
                    SolveResult.NoSolutionProven -> impossible[cell] = impossible[cell] or bit
                    SolveResult.TimedOut -> { stop = StopReason.TIMED_OUT; complete = false; break@outer }
                    SolveResult.Cancelled -> { stop = StopReason.CANCELLED; complete = false; break@outer }
                    else -> { stop = StopReason.TIMED_OUT; complete = false; break@outer }
                }
            }
        }
        return Analysis.Found(Possibilities(layout, grid, feasible, impossible, complete, stop))
    }
}
