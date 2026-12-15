package com.dazzle.puzzlev.puzzles.akari

/**
 * An Akari (Light Up) board. [layout] has one character per cell, row by row:
 * '.' white cell, '#' black cell without a number, '0'..'4' black cell with that number.
 *
 * Rules: place light bulbs on white cells so that every white cell is lit (a bulb lights its own
 * cell and every white cell in its row and column up to the next black cell), no bulb lights
 * another bulb, and every numbered black cell has exactly that many bulbs in its 4 neighbours.
 */
class AkariPuzzle(val size: Int, layout: String) {
    val cells: Int = size * size
    val black = BooleanArray(cells)
    /** Number on a black cell, or -1 (white cell or black cell without a number). */
    val clue = IntArray(cells) { -1 }

    init {
        require(size >= 2) { "Board too small" }
        require(layout.length == cells) { "Layout must have $cells characters" }
        for (i in 0 until cells) {
            when (val ch = layout[i]) {
                '.' -> Unit
                '#' -> black[i] = true
                in '0'..'4' -> { black[i] = true; clue[i] = ch - '0' }
                else -> throw IllegalArgumentException("Bad layout character '$ch'")
            }
        }
    }

    /** Maximal runs of white cells, horizontal then vertical. A cell is in exactly one of each. */
    val segments: List<IntArray>
    val hSegment = IntArray(cells) { -1 }
    val vSegment = IntArray(cells) { -1 }

    init {
        val list = ArrayList<IntArray>()
        for (r in 0 until size) {
            var c = 0
            while (c < size) {
                if (black[r * size + c]) { c++; continue }
                val run = ArrayList<Int>()
                while (c < size && !black[r * size + c]) { run += r * size + c; c++ }
                run.forEach { hSegment[it] = list.size }
                list += run.toIntArray()
            }
        }
        for (c in 0 until size) {
            var r = 0
            while (r < size) {
                if (black[r * size + c]) { r++; continue }
                val run = ArrayList<Int>()
                while (r < size && !black[r * size + c]) { run += r * size + c; r++ }
                run.forEach { vSegment[it] = list.size }
                list += run.toIntArray()
            }
        }
        segments = list
    }

    val whiteCells: IntArray = (0 until cells).filter { !black[it] }.toIntArray()
    val clueCells: IntArray = (0 until cells).filter { clue[it] >= 0 }.toIntArray()

    /** For a white cell: the other white cells a bulb here would light (same row run or column run). */
    val visible: Array<IntArray> = Array(cells) { c ->
        if (black[c]) IntArray(0)
        else (segments[hSegment[c]].toList() + segments[vSegment[c]].toList()).filter { it != c }.toIntArray()
    }

    /** White cells among the up-to-4 neighbours of every cell. */
    val adjacent: Array<IntArray> = Array(cells) { i ->
        val r = i / size; val c = i % size
        val out = ArrayList<Int>(4)
        if (r > 0) out += i - size
        if (c > 0) out += i - 1
        if (c < size - 1) out += i + 1
        if (r < size - 1) out += i + size
        out.filter { !black[it] }.toIntArray()
    }

    fun layoutString(): String = buildString {
        for (i in 0 until cells) append(if (!black[i]) '.' else if (clue[i] >= 0) ('0' + clue[i]) else '#')
    }

    /** Copy with the number of black cell [cell] replaced (-1 removes the number). */
    fun withClue(cell: Int, value: Int): AkariPuzzle {
        require(black[cell])
        val chars = layoutString().toCharArray()
        chars[cell] = if (value < 0) '#' else '0' + value
        return AkariPuzzle(size, String(chars))
    }

    fun cellName(cell: Int): String = "row ${cell / size + 1}, column ${cell % size + 1}"
}
