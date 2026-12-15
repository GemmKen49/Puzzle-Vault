package com.dazzle.puzzlev.core.review

/** One logged move. [digit] 0 means the cell was erased. [source] is "PLAYER" or "HINT". */
class LoggedMove(
    val cell: Int,
    val digit: Int,
    val source: String,
    val elapsedMs: Long
) {
    val isHint: Boolean get() = source == SOURCE_HINT

    companion object {
        const val SOURCE_PLAYER = "PLAYER"
        const val SOURCE_HINT = "HINT"
    }
}

/** Pure helpers for the match-review pages. */
object MoveReplay {

    /** The grid after the first [count] moves, starting from [start] (count 0 = the starting grid). */
    fun gridAt(start: IntArray, moves: List<LoggedMove>, count: Int): IntArray {
        val g = start.copyOf()
        for (i in 0 until count.coerceIn(0, moves.size)) {
            val m = moves[i]
            if (m.cell in g.indices) g[m.cell] = m.digit
        }
        return g
    }

    /** "n at (x, y)" with x = column and y = row (1-based); "erase at (x, y)" for an erase. Hint fills get " (hint)". */
    fun describe(move: LoggedMove, size: Int, symbols: String): String {
        val x = move.cell % size + 1
        val y = move.cell / size + 1
        val what = if (move.digit == 0) "erase" else symbols.getOrNull(move.digit - 1)?.toString() ?: move.digit.toString()
        return "$what at ($x, $y)" + if (move.isHint) " (hint)" else ""
    }

    /** Akari: "bulb at (x, y)" or "erase at (x, y)" (x = column, y = row, 1-based); " (hint)" suffix for hint fills. */
    fun describeAkari(move: LoggedMove, size: Int): String {
        val x = move.cell % size + 1
        val y = move.cell / size + 1
        return (if (move.digit == 0) "erase" else "bulb") + " at ($x, $y)" + if (move.isHint) " (hint)" else ""
    }

    /** Milliseconds since the previous move (or since the start for the first move). */
    fun timeTaken(moves: List<LoggedMove>, index: Int): Long {
        if (index !in moves.indices) return 0
        val prev = if (index == 0) 0L else moves[index - 1].elapsedMs
        return (moves[index].elapsedMs - prev).coerceAtLeast(0)
    }

    /** m:ss, or h:mm:ss from one hour on (minutes are not zero-padded below an hour, e.g. 3:40). */
    fun clock(ms: Long): String {
        val total = (ms / 1000).coerceAtLeast(0)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    /** Keypad shape: columns = box width, so 4x4 -> 2x2, 6x6 -> 3x2, 9x9 -> 3x3 (row-major digits). */
    fun padColumns(size: Int, boxCols: Int): Int = boxCols.coerceIn(1, size)
}
