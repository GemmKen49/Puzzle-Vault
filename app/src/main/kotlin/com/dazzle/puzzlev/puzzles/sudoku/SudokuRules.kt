package com.dazzle.puzzlev.puzzles.sudoku

/** Classic 9x9 constants (kept for Milestone 1/2 callers; new code uses [SudokuLayout]). */
const val SIZE = 9
const val CELLS = SIZE * SIZE

/** Pure rule logic. 0 means empty. No Android dependencies. */
object SudokuRules {

    /** Indices of cells that break a unit/peer rule (every cell involved in a duplicate). */
    fun conflicts(layout: SudokuLayout, cells: IntArray): Set<Int> {
        require(cells.size == layout.cells) { "Expected ${layout.cells} cells" }
        val bad = HashSet<Int>()
        for (i in cells.indices) {
            val v = cells[i]
            if (v == 0) continue
            for (p in layout.peers[i]) {
                if (p > i && cells[p] == v) {
                    bad.add(i)
                    bad.add(p)
                }
            }
        }
        return bad
    }

    fun isComplete(layout: SudokuLayout, cells: IntArray): Boolean = cells.all { it in 1..layout.size }

    /** A full grid with no rule conflicts is a valid solution. */
    fun isSolved(layout: SudokuLayout, cells: IntArray): Boolean =
        isComplete(layout, cells) && conflicts(layout, cells).isEmpty()

    // ---- classic 9x9 convenience overloads ----

    fun conflicts(cells: IntArray): Set<Int> = conflicts(SudokuLayout.CLASSIC, cells)
    fun isComplete(cells: IntArray): Boolean = isComplete(SudokuLayout.CLASSIC, cells)
    fun isSolved(cells: IntArray): Boolean = isSolved(SudokuLayout.CLASSIC, cells)

    fun sharesUnit(a: Int, b: Int): Boolean {
        val ra = a / SIZE; val ca = a % SIZE
        val rb = b / SIZE; val cb = b % SIZE
        return ra == rb || ca == cb || (ra / 3 == rb / 3 && ca / 3 == cb / 3)
    }
}
