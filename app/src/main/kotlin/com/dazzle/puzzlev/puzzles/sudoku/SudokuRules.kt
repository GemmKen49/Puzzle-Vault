package com.dazzle.puzzlev.puzzles.sudoku

const val SIZE = 9
const val CELLS = SIZE * SIZE

/** Pure rule logic for a 9x9 Sudoku. 0 means empty. No Android dependencies. */
object SudokuRules {

    /** Indices of cells that break a row/column/box rule (every cell involved in a duplicate). */
    fun conflicts(cells: IntArray): Set<Int> {
        require(cells.size == CELLS) { "Expected $CELLS cells" }
        val bad = HashSet<Int>()
        for (i in 0 until CELLS) {
            val v = cells[i]
            if (v == 0) continue
            for (j in i + 1 until CELLS) {
                if (cells[j] == v && sharesUnit(i, j)) {
                    bad.add(i)
                    bad.add(j)
                }
            }
        }
        return bad
    }

    fun isComplete(cells: IntArray): Boolean = cells.all { it in 1..SIZE }

    /** A full grid with no rule conflicts is a valid Sudoku solution. */
    fun isSolved(cells: IntArray): Boolean = isComplete(cells) && conflicts(cells).isEmpty()

    fun sharesUnit(a: Int, b: Int): Boolean {
        val ra = a / SIZE; val ca = a % SIZE
        val rb = b / SIZE; val cb = b % SIZE
        return ra == rb || ca == cb || (ra / 3 == rb / 3 && ca / 3 == cb / 3)
    }
}
