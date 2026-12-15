package com.dazzle.puzzlev.puzzles.akari

import com.dazzle.puzzlev.engine.SearchLimits
import com.dazzle.puzzlev.engine.SolveResult
import com.dazzle.puzzlev.engine.StopReason
import com.dazzle.puzzlev.puzzles.sudoku.CountOutcome

/** Why propagation fixed a cell; used for technique hints and difficulty grading. */
enum class AkariTechnique(val label: String) {
    SEEN_BY_BULB("Seen by a bulb"),
    CLUE_SATISFIED("Number already satisfied"),
    CLUE_NEEDS_ALL("Number needs every free neighbour"),
    ONLY_LIGHT_SOURCE("Only way to light a cell"),
    PROBE("Contradiction test")
}

/** One forced deduction: [cell] is [value] (1 = bulb, 2 = no bulb). [reason] is the related cell (bulb, number or lit cell). */
class AkariStep(
    val cell: Int,
    val value: Int,
    val technique: AkariTechnique,
    val reason: Int,
    /** For PROBE: the cell tested and the value assumed. */
    val probeCell: Int = -1,
    val probeValue: Int = 0
)

/**
 * State convention everywhere: IntArray(cells) with 0 = unknown, 1 = bulb, 2 = no bulb
 * (black cells stay 0). Backtracking search with constraint propagation.
 */
object AkariSolver {

    class Enumeration(val solutions: List<IntArray>, val complete: Boolean, val stop: StopReason?)

    fun initialState(p: AkariPuzzle, bulbs: BooleanArray? = null): IntArray {
        val s = IntArray(p.cells)
        if (bulbs != null) for (c in p.whiteCells) if (bulbs[c]) s[c] = 1
        return s
    }

    fun bulbsOf(p: AkariPuzzle, state: IntArray): BooleanArray = BooleanArray(p.cells) { !p.black[it] && state[it] == 1 }

    /**
     * Applies the propagation rules until nothing changes. Returns false on a contradiction.
     * [onSet] (optional) is told about every deduction in order.
     */
    internal fun propagate(p: AkariPuzzle, s: IntArray, onSet: ((AkariStep) -> Unit)? = null): Boolean {
        var changed = true
        while (changed) {
            changed = false
            // a) a bulb rules out bulbs in every cell it sees (and two bulbs seeing each other is a contradiction)
            for (c in p.whiteCells) {
                if (s[c] != 1) continue
                for (v in p.visible[c]) {
                    if (s[v] == 1) return false
                    if (s[v] == 0) { s[v] = 2; changed = true; onSet?.invoke(AkariStep(v, 2, AkariTechnique.SEEN_BY_BULB, c)) }
                }
            }
            // b) numbered cells
            for (k in p.clueCells) {
                val need = p.clue[k]
                var b = 0; var u = 0
                for (w in p.adjacent[k]) { if (s[w] == 1) b++ else if (s[w] == 0) u++ }
                if (b > need || b + u < need) return false
                if (u == 0) continue
                if (b == need) {
                    for (w in p.adjacent[k]) if (s[w] == 0) { s[w] = 2; changed = true; onSet?.invoke(AkariStep(w, 2, AkariTechnique.CLUE_SATISFIED, k)) }
                } else if (b + u == need) {
                    for (w in p.adjacent[k]) if (s[w] == 0) { s[w] = 1; changed = true; onSet?.invoke(AkariStep(w, 1, AkariTechnique.CLUE_NEEDS_ALL, k)) }
                }
            }
            // c) every white cell must be lit: if only one cell can still light it, that cell gets the bulb
            for (c in p.whiteCells) {
                var lit = s[c] == 1
                if (!lit) for (v in p.visible[c]) if (s[v] == 1) { lit = true; break }
                if (lit) continue
                var cand = 0; var last = -1
                if (s[c] == 0) { cand++; last = c }
                for (v in p.visible[c]) if (s[v] == 0) { cand++; last = v }
                if (cand == 0) return false
                if (cand == 1) { s[last] = 1; changed = true; onSet?.invoke(AkariStep(last, 1, AkariTechnique.ONLY_LIGHT_SOURCE, c)) }
            }
        }
        return true
    }

    private class Search(
        val p: AkariPuzzle,
        initial: IntArray,
        val limits: SearchLimits,
        val maxSolutions: Int,
        val collect: MutableList<IntArray>?
    ) {
        var solutions = 0
        var first: IntArray? = null
        var stop: StopReason? = null
        private var nodes = 0L
        private val start = initial.copyOf()

        fun run() {
            stop = limits.stopReason()
            if (stop != null) return
            dfs(start)
        }

        private fun dfs(s: IntArray) {
            if (stop != null || solutions >= maxSolutions) return
            if ((++nodes and 255L) == 0L) {
                stop = limits.stopReason()
                if (stop != null) return
            }
            if (!propagate(p, s)) return

            // find the unlit cell with the fewest cells that could still light it
            var best = -1
            var bestCount = Int.MAX_VALUE
            for (c in p.whiteCells) {
                var lit = s[c] == 1
                if (!lit) for (v in p.visible[c]) if (s[v] == 1) { lit = true; break }
                if (lit) continue
                var cand = 0
                if (s[c] == 0) cand++
                for (v in p.visible[c]) if (s[v] == 0) cand++
                if (cand < bestCount) { best = c; bestCount = cand }
            }
            if (best == -1) {
                // everything is lit; whatever is still unknown cannot hold a bulb
                val sol = s.copyOf()
                for (c in p.whiteCells) if (sol[c] == 0) sol[c] = 2
                if (!AkariRules.isSolved(p, bulbsOf(p, sol))) return
                solutions++
                if (first == null) first = sol
                collect?.add(sol)
                return
            }
            val cands = ArrayList<Int>(bestCount)
            if (s[best] == 0) cands += best
            for (v in p.visible[best]) if (s[v] == 0) cands += v
            // branches are disjoint: earlier candidates are excluded in later branches
            val excluded = ArrayList<Int>()
            for (x in cands) {
                val t = s.copyOf()
                for (e in excluded) t[e] = 2
                t[x] = 1
                dfs(t)
                if (stop != null || solutions >= maxSolutions) return
                excluded += x
            }
        }
    }

    fun enumerate(p: AkariPuzzle, initial: IntArray, max: Int, limits: SearchLimits = SearchLimits()): Enumeration {
        require(max >= 1)
        val found = ArrayList<IntArray>()
        val s = Search(p, initial, limits, max, found)
        s.run()
        return Enumeration(found, complete = s.stop == null && found.size < max, stop = s.stop)
    }

    fun countSolutions(p: AkariPuzzle, initial: IntArray = initialState(p), limit: Int = 2, limits: SearchLimits = SearchLimits()): CountOutcome {
        require(limit >= 1)
        val s = Search(p, initial, limits, limit, null)
        s.run()
        return when {
            s.solutions >= limit -> CountOutcome.Counted(s.solutions, capped = true)
            s.stop == StopReason.CANCELLED -> CountOutcome.Cancelled
            s.stop == StopReason.TIMED_OUT -> CountOutcome.TimedOut
            else -> CountOutcome.Counted(s.solutions, capped = false)
        }
    }

    fun solve(p: AkariPuzzle, initial: IntArray = initialState(p), limits: SearchLimits = SearchLimits()): SolveResult<IntArray> {
        val s = Search(p, initial, limits, 1, null)
        s.run()
        val found = s.first
        return when {
            found != null -> SolveResult.Solved(found)
            s.stop == StopReason.CANCELLED -> SolveResult.Cancelled
            s.stop == StopReason.TIMED_OUT -> SolveResult.TimedOut
            else -> SolveResult.NoSolutionProven
        }
    }
}
