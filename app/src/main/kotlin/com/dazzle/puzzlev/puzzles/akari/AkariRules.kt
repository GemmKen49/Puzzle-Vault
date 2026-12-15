package com.dazzle.puzzlev.puzzles.akari

/** Pure rule checks on a set of placed bulbs (true = bulb). Bulbs on black cells are ignored. */
object AkariRules {

    /** Cells lit by the bulbs (a bulb lights itself and everything it sees). */
    fun lit(p: AkariPuzzle, bulbs: BooleanArray): BooleanArray {
        val lit = BooleanArray(p.cells)
        for (c in p.whiteCells) if (bulbs[c]) {
            lit[c] = true
            for (v in p.visible[c]) lit[v] = true
        }
        return lit
    }

    /** Bulbs that light each other. */
    fun conflictingBulbs(p: AkariPuzzle, bulbs: BooleanArray): Set<Int> {
        val bad = HashSet<Int>()
        for (c in p.whiteCells) if (bulbs[c]) for (v in p.visible[c]) if (bulbs[v]) { bad += c; bad += v }
        return bad
    }

    private fun bulbsAround(p: AkariPuzzle, bulbs: BooleanArray, k: Int) = p.adjacent[k].count { bulbs[it] }

    /** Numbered cells that already have too many bulbs around them (a mistake no later move can fix). */
    fun overfullClues(p: AkariPuzzle, bulbs: BooleanArray): Set<Int> =
        p.clueCells.filter { bulbsAround(p, bulbs, it) > p.clue[it] }.toSet()

    /** Numbered cells whose count is not (yet) exact. */
    fun unsatisfiedClues(p: AkariPuzzle, bulbs: BooleanArray): Set<Int> =
        p.clueCells.filter { bulbsAround(p, bulbs, it) != p.clue[it] }.toSet()

    fun unlitCount(p: AkariPuzzle, bulbs: BooleanArray): Int {
        val l = lit(p, bulbs)
        return p.whiteCells.count { !l[it] }
    }

    /** Anything wrong with the bulbs placed so far, as cells to highlight (empty = no rule broken yet). */
    fun violations(p: AkariPuzzle, bulbs: BooleanArray): Set<Int> = conflictingBulbs(p, bulbs) + overfullClues(p, bulbs)

    fun isSolved(p: AkariPuzzle, bulbs: BooleanArray): Boolean =
        violations(p, bulbs).isEmpty() && unlitCount(p, bulbs) == 0 && unsatisfiedClues(p, bulbs).isEmpty()
}
