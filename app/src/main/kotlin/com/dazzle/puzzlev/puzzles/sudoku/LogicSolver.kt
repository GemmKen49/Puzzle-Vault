package com.dazzle.puzzlev.puzzles.sudoku

/**
 * Human-style solver used to grade difficulty. Techniques are sound (they only make forced
 * deductions), so a puzzle that this solver completes has exactly one solution.
 *
 * Level 1: naked singles, hidden singles.
 * Level 2: level 1 plus locked candidates (pointing/claiming) and naked pairs.
 * Anything not solvable with level 2 is graded 3 ("Hard": needs more advanced techniques or guessing).
 */
object LogicSolver {

    class Result(val solved: Boolean, val grid: IntArray)

    private const val ALL = 0x3FE // candidate bits 1..9

    private val UNITS: Array<IntArray> = Array(27) { u ->
        when {
            u < 9 -> IntArray(9) { u * 9 + it }                 // rows
            u < 18 -> IntArray(9) { it * 9 + (u - 9) }          // columns
            else -> {                                            // boxes
                val b = u - 18
                IntArray(9) { ((b / 3) * 3 + it / 3) * 9 + (b % 3) * 3 + it % 3 }
            }
        }
    }

    private val PEERS: Array<IntArray> = Array(CELLS) { i ->
        (0 until CELLS).filter { it != i && SudokuRules.sharesUnit(i, it) }.toIntArray()
    }

    private fun boxOf(i: Int) = (i / SIZE) / 3 * 3 + (i % SIZE) / 3

    /** Grade 1..3 as described above. Assumes a valid puzzle. */
    fun grade(grid: IntArray): Int = when {
        run(grid, 1).solved -> 1
        run(grid, 2).solved -> 2
        else -> 3
    }

    /** Applies techniques up to [maxLevel] until no more progress. */
    fun run(start: IntArray, maxLevel: Int): Result {
        val s = State(start)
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

    private class State(start: IntArray) {
        val g = start.copyOf()
        val cand = IntArray(CELLS)
        var contradiction = false

        init {
            for (i in 0 until CELLS) cand[i] = if (g[i] == 0) ALL else 0
            for (i in 0 until CELLS) {
                val v = g[i]
                if (v == 0) continue
                val bit = 1 shl v
                for (p in PEERS[i]) {
                    if (g[p] == v) contradiction = true
                    cand[p] = cand[p] and bit.inv()
                }
            }
        }

        fun place(i: Int, d: Int) {
            g[i] = d
            cand[i] = 0
            val bit = 1 shl d
            for (p in PEERS[i]) cand[p] = cand[p] and bit.inv()
        }

        fun nakedSingles(): Boolean {
            var progress = false
            for (i in 0 until CELLS) {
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
            for (unit in UNITS) {
                for (d in 1..SIZE) {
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

        fun lockedCandidates(): Boolean {
            var progress = false
            // Pointing: a digit confined to one row/column inside a box is removed from the rest of that line.
            for (b in 0 until SIZE) {
                for (d in 1..SIZE) {
                    val bit = 1 shl d
                    var n = 0; var rowMask = 0; var colMask = 0
                    for (cell in UNITS[18 + b]) {
                        if (g[cell] == 0 && cand[cell] and bit != 0) {
                            n++; rowMask = rowMask or (1 shl (cell / SIZE)); colMask = colMask or (1 shl (cell % SIZE))
                        }
                    }
                    if (n < 2) continue
                    if (Integer.bitCount(rowMask) == 1) {
                        val r = Integer.numberOfTrailingZeros(rowMask)
                        for (cell in UNITS[r]) {
                            if (boxOf(cell) != b && cand[cell] and bit != 0) { cand[cell] = cand[cell] and bit.inv(); progress = true }
                        }
                    }
                    if (Integer.bitCount(colMask) == 1) {
                        val c = Integer.numberOfTrailingZeros(colMask)
                        for (cell in UNITS[9 + c]) {
                            if (boxOf(cell) != b && cand[cell] and bit != 0) { cand[cell] = cand[cell] and bit.inv(); progress = true }
                        }
                    }
                }
            }
            // Claiming: a digit confined to one box inside a row/column is removed from the rest of that box.
            for (u in 0 until 18) {
                for (d in 1..SIZE) {
                    val bit = 1 shl d
                    var n = 0; var boxMask = 0
                    for (cell in UNITS[u]) {
                        if (g[cell] == 0 && cand[cell] and bit != 0) { n++; boxMask = boxMask or (1 shl boxOf(cell)) }
                    }
                    if (n < 2 || Integer.bitCount(boxMask) != 1) continue
                    val b = Integer.numberOfTrailingZeros(boxMask)
                    for (cell in UNITS[18 + b]) {
                        val inLine = if (u < 9) cell / SIZE == u else cell % SIZE == u - 9
                        if (!inLine && cand[cell] and bit != 0) { cand[cell] = cand[cell] and bit.inv(); progress = true }
                    }
                }
            }
            return progress
        }

        fun nakedPairs(): Boolean {
            var progress = false
            for (unit in UNITS) {
                for (x in 0 until 8) {
                    val a = unit[x]
                    if (g[a] != 0 || Integer.bitCount(cand[a]) != 2) continue
                    for (y in x + 1 until 9) {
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
