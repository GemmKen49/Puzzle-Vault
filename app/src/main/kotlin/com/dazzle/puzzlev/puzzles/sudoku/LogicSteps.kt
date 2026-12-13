package com.dazzle.puzzlev.puzzles.sudoku

enum class Technique(val label: String) {
    NAKED_SINGLE("Naked single"),
    HIDDEN_SINGLE("Hidden single"),
    POINTING("Pointing"),
    CLAIMING("Claiming"),
    NAKED_PAIR("Naked pair")
}

/**
 * A candidate elimination that had to happen before a placement became obvious.
 * [patternUnit] is where the pattern was spotted, [targetUnit] where candidates were removed.
 * [digits] are the digit(s) involved (one digit for pointing/claiming, two for a naked pair).
 */
class Elimination(
    val technique: Technique,
    val digits: List<Int>,
    val patternUnit: Int,
    val targetUnit: Int,
    val patternCells: List<Int>
)

/** The next logical placement: [cell] must hold [digit]. [unit] is the unit of a hidden single (else -1). */
class Step(
    val cell: Int,
    val digit: Int,
    val technique: Technique,
    val unit: Int,
    val prerequisites: List<Elimination>
)

/**
 * Finds the next logical placement the way a person would, using the same sound techniques as
 * [LogicSolver] (level 1: singles; level 2: also pointing/claiming and naked pairs). Candidates are
 * derived only from the numbers currently on the grid, so the hint always describes the grid in front of the player.
 */
object LogicSteps {

    fun next(layout: SudokuLayout, grid: IntArray, maxLevel: Int = 2): Step? {
        val f = Finder(layout, grid)
        if (f.contradiction) return null
        val pre = ArrayList<Elimination>()
        repeat(MAX_ROUNDS) {
            f.nakedSingle()?.let { (cell, d) -> return Step(cell, d, Technique.NAKED_SINGLE, -1, pre.toList()) }
            if (f.contradiction) return null
            f.hiddenSingle()?.let { (cell, d, unit) -> return Step(cell, d, Technique.HIDDEN_SINGLE, unit, pre.toList()) }
            if (maxLevel < 2) return null
            pre += f.firstElimination() ?: return null
        }
        return null
    }

    private const val MAX_ROUNDS = 500

    private class Finder(private val layout: SudokuLayout, start: IntArray) {
        private val n = layout.size
        private val cells = layout.cells
        private val units = layout.units
        private val boxOf = layout.boxOf
        private val g = start.copyOf()
        private val cand = IntArray(cells)
        var contradiction = false

        init {
            for (i in 0 until cells) cand[i] = if (g[i] == 0) layout.allMask else 0
            for (i in 0 until cells) {
                val v = g[i]
                if (v == 0) continue
                for (p in layout.peers[i]) {
                    if (g[p] == v) contradiction = true
                    cand[p] = cand[p] and (1 shl v).inv()
                }
            }
        }

        fun nakedSingle(): Pair<Int, Int>? {
            for (i in 0 until cells) {
                if (g[i] != 0) continue
                val c = cand[i]
                if (c == 0) { contradiction = true; return null }
                if (Integer.bitCount(c) == 1) return i to Integer.numberOfTrailingZeros(c)
            }
            return null
        }

        fun hiddenSingle(): Triple<Int, Int, Int>? {
            for (ui in units.indices) {
                for (d in 1..n) {
                    val bit = 1 shl d
                    var count = 0
                    var pos = -1
                    for (cell in units[ui]) if (g[cell] == 0 && cand[cell] and bit != 0) { count++; pos = cell }
                    if (count == 1) return Triple(pos, d, ui)
                }
            }
            return null
        }

        /** Applies the first elimination any level-2 technique finds, and describes it. */
        fun firstElimination(): Elimination? {
            // Pointing: digit confined to one row/column within a box.
            for (b in 0 until n) for (d in 1..n) {
                val bit = 1 shl d
                val where = units[2 * n + b].filter { g[it] == 0 && cand[it] and bit != 0 }
                if (where.size < 2) continue
                for (lineIndex in listOf(where.map { it / n }.distinct(), where.map { n + it % n }.distinct())) {
                    if (lineIndex.size != 1) continue
                    val line = lineIndex[0]
                    val hit = units[line].filter { boxOf[it] != b && g[it] == 0 && cand[it] and bit != 0 }
                    if (hit.isEmpty()) continue
                    hit.forEach { cand[it] = cand[it] and bit.inv() }
                    return Elimination(Technique.POINTING, listOf(d), 2 * n + b, line, where)
                }
            }
            // Claiming: digit confined to one box within a row/column.
            for (u in 0 until 2 * n) for (d in 1..n) {
                val bit = 1 shl d
                val where = units[u].filter { g[it] == 0 && cand[it] and bit != 0 }
                if (where.size < 2) continue
                val boxes = where.map { boxOf[it] }.distinct()
                if (boxes.size != 1) continue
                val b = boxes[0]
                val hit = units[2 * n + b].filter { it !in units[u] && g[it] == 0 && cand[it] and bit != 0 }
                if (hit.isEmpty()) continue
                hit.forEach { cand[it] = cand[it] and bit.inv() }
                return Elimination(Technique.CLAIMING, listOf(d), u, 2 * n + b, where)
            }
            // Naked pair: two cells of a unit sharing the same two candidates.
            for (ui in units.indices) {
                val unit = units[ui]
                for (x in 0 until unit.size - 1) {
                    val a = unit[x]
                    if (g[a] != 0 || Integer.bitCount(cand[a]) != 2) continue
                    for (y in x + 1 until unit.size) {
                        val b = unit[y]
                        if (g[b] != 0 || cand[b] != cand[a]) continue
                        val mask = cand[a]
                        val hit = unit.filter { it != a && it != b && g[it] == 0 && cand[it] and mask != 0 }
                        if (hit.isEmpty()) continue
                        hit.forEach { cand[it] = cand[it] and mask.inv() }
                        val digits = (1..n).filter { mask and (1 shl it) != 0 }
                        return Elimination(Technique.NAKED_PAIR, digits, ui, ui, listOf(a, b))
                    }
                }
            }
            return null
        }
    }
}
