package com.dazzle.puzzlev.puzzles.sudoku

/**
 * Human-style solver used to grade difficulty. Techniques are sound (they only make forced
 * deductions), so a puzzle that this solver completes has exactly one solution.
 *
 * Level 1: naked singles, hidden singles.
 * Level 2: level 1 plus locked candidates (pointing/claiming) and naked pairs.
 * Anything not solvable with level 2 is graded 3 ("Hard": needs more advanced techniques or guessing).
 * Variant constraints (diagonals, windoku boxes, anti-knight) are honoured through the layout's
 * units and peers.
 */
object LogicSolver {

    class Result(val solved: Boolean, val grid: IntArray)

    /** Grade 1..3 as described above. Assumes a valid puzzle. */
    fun grade(layout: SudokuLayout, grid: IntArray): Int = when {
        run(layout, grid, 1).solved -> 1
        run(layout, grid, 2).solved -> 2
        else -> 3
    }

    /** Applies techniques up to [maxLevel] until no more progress. */
    fun run(layout: SudokuLayout, start: IntArray, maxLevel: Int): Result {
        val s = State(layout, start)
        while (!s.contradiction) {
            if (s.nakedSingles()) continue
            if (s.contradiction) break
            if (s.hiddenSingles()) continue
            if (maxLevel >= 2) {
                if (s.lockedCandidates()) continue
                if (s.nakedPairs()) continue
            }
            break
        }
        return Result(!s.contradiction && s.g.all { it != 0 }, s.g)
    }

    // ---- classic 9x9 convenience overloads (Milestone 2 API) ----

    fun grade(grid: IntArray): Int = grade(SudokuLayout.CLASSIC, grid)
    fun run(start: IntArray, maxLevel: Int): Result = run(SudokuLayout.CLASSIC, start, maxLevel)

    private class State(private val layout: SudokuLayout, start: IntArray) {
        private val n = layout.size
        private val cells = layout.cells
        private val units = layout.units
        private val peers = layout.peers
        private val boxOf = layout.boxOf
        private val boxes = layout.size // number of boxes
        val g = start.copyOf()
        val cand = IntArray(cells)
        var contradiction = false

        init {
            require(start.size == cells)
            for (i in 0 until cells) cand[i] = if (g[i] == 0) layout.allMask else 0
            for (i in 0 until cells) {
                val v = g[i]
                if (v == 0) continue
                val bit = 1 shl v
                for (p in peers[i]) {
                    if (g[p] == v) contradiction = true
                    cand[p] = cand[p] and bit.inv()
                }
            }
        }

        private fun place(i: Int, d: Int) {
            g[i] = d
            cand[i] = 0
            val bit = 1 shl d
            for (p in peers[i]) cand[p] = cand[p] and bit.inv()
        }

        fun nakedSingles(): Boolean {
            var progress = false
            for (i in 0 until cells) {
                if (g[i] != 0) continue
                val c = cand[i]
                if (c == 0) { contradiction = true; return false }
                if (Integer.bitCount(c) == 1) {
                    place(i, Integer.numberOfTrailingZeros(c))
                    progress = true
                }
            }
            return progress
        }

        fun hiddenSingles(): Boolean {
            var progress = false
            for (unit in units) {
                for (d in 1..n) {
                    val bit = 1 shl d
                    var count = 0
                    var pos = -1
                    for (cell in unit) {
                        if (g[cell] == 0 && cand[cell] and bit != 0) { count++; pos = cell }
                    }
                    if (count == 1) { place(pos, d); progress = true }
                }
            }
            return progress
        }

        // Units are laid out as: n rows, n columns, n boxes, then variant units.
        private fun rowUnit(r: Int) = units[r]
        private fun colUnit(c: Int) = units[n + c]
        private fun boxUnit(b: Int) = units[2 * n + b]

        fun lockedCandidates(): Boolean {
            var progress = false
            // Pointing: a digit confined to one row/column inside a box is removed from the rest of that line.
            for (b in 0 until boxes) {
                for (d in 1..n) {
                    val bit = 1 shl d
                    var count = 0; var rowMask = 0; var colMask = 0
                    for (cell in boxUnit(b)) {
                        if (g[cell] == 0 && cand[cell] and bit != 0) {
                            count++; rowMask = rowMask or (1 shl (cell / n)); colMask = colMask or (1 shl (cell % n))
                        }
                    }
                    if (count < 2) continue
                    if (Integer.bitCount(rowMask) == 1) {
                        val r = Integer.numberOfTrailingZeros(rowMask)
                        for (cell in rowUnit(r)) {
                            if (boxOf[cell] != b && cand[cell] and bit != 0) { cand[cell] = cand[cell] and bit.inv(); progress = true }
                        }
                    }
                    if (Integer.bitCount(colMask) == 1) {
                        val c = Integer.numberOfTrailingZeros(colMask)
                        for (cell in colUnit(c)) {
                            if (boxOf[cell] != b && cand[cell] and bit != 0) { cand[cell] = cand[cell] and bit.inv(); progress = true }
                        }
                    }
                }
            }
            // Claiming: a digit confined to one box inside a row/column is removed from the rest of that box.
            for (u in 0 until 2 * n) {
                for (d in 1..n) {
                    val bit = 1 shl d
                    var count = 0; var boxMask = 0
                    for (cell in units[u]) {
                        if (g[cell] == 0 && cand[cell] and bit != 0) { count++; boxMask = boxMask or (1 shl boxOf[cell]) }
                    }
                    if (count < 2 || Integer.bitCount(boxMask) != 1) continue
                    val b = Integer.numberOfTrailingZeros(boxMask)
                    for (cell in boxUnit(b)) {
                        val inLine = if (u < n) cell / n == u else cell % n == u - n
                        if (!inLine && cand[cell] and bit != 0) { cand[cell] = cand[cell] and bit.inv(); progress = true }
                    }
                }
            }
            return progress
        }

        fun nakedPairs(): Boolean {
            var progress = false
            for (unit in units) {
                for (x in 0 until unit.size - 1) {
                    val a = unit[x]
                    if (g[a] != 0 || Integer.bitCount(cand[a]) != 2) continue
                    for (y in x + 1 until unit.size) {
                        val b = unit[y]
                        if (g[b] != 0 || cand[b] != cand[a]) continue
                        val mask = cand[a]
                        for (cell in unit) {
                            if (cell == a || cell == b || g[cell] != 0) continue
                            if (cand[cell] and mask != 0) { cand[cell] = cand[cell] and mask.inv(); progress = true }
                        }
                    }
                }
            }
            return progress
        }
    }
}
