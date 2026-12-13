package com.dazzle.puzzlev.puzzles.sudoku

import java.util.concurrent.ConcurrentHashMap

/**
 * Precomputed constraint structure for a [SudokuSpec].
 *
 * - [units]: groups of [size] cells that must each contain every digit once
 *   (rows, columns, boxes, then diagonals / windoku boxes when enabled).
 * - [peers]: for every cell, all other cells that may not hold the same digit
 *   (unit mates plus anti-knight neighbours).
 */
class SudokuLayout private constructor(val spec: SudokuSpec) {
    val size = spec.size
    val cells = size * size
    val boxRows = spec.boxRows
    val boxCols = spec.boxCols

    /** Bits 1..size set. */
    val allMask = (1 shl (size + 1)) - 2

    val boxOf = IntArray(cells) { i -> ((i / size) / boxRows) * (size / boxCols) + (i % size) / boxCols }

    /** Cells that belong to an extra unit (diagonals / windoku boxes); used only for light shading in the UI. */
    val shaded = BooleanArray(cells)

    val units: Array<IntArray>
    val peers: Array<IntArray>

    init {
        val list = ArrayList<IntArray>()
        for (r in 0 until size) list += IntArray(size) { r * size + it }
        for (c in 0 until size) list += IntArray(size) { it * size + c }
        val boxesPerRow = size / boxCols
        for (b in 0 until size) {
            val br = b / boxesPerRow
            val bc = b % boxesPerRow
            list += IntArray(size) { k -> (br * boxRows + k / boxCols) * size + bc * boxCols + k % boxCols }
        }
        val variants = spec.variants
        if (SudokuVariant.X in variants) {
            list += IntArray(size) { it * size + it }
            list += IntArray(size) { it * size + (size - 1 - it) }
            for (u in list.takeLast(2)) for (c in u) shaded[c] = true
        }
        if (SudokuVariant.WINDOKU in variants) {
            for (r0 in intArrayOf(1, 5)) for (c0 in intArrayOf(1, 5)) {
                val box = IntArray(9) { k -> (r0 + k / 3) * size + c0 + k % 3 }
                list += box
                for (c in box) shaded[c] = true
            }
        }
        units = list.toTypedArray()

        val peerSets = Array(cells) { sortedSetOf<Int>() }
        for (u in units) for (a in u) for (b in u) if (a != b) peerSets[a].add(b)
        if (SudokuVariant.ANTI_KNIGHT in variants) {
            val moves = arrayOf(
                intArrayOf(1, 2), intArrayOf(2, 1), intArrayOf(-1, 2), intArrayOf(-2, 1),
                intArrayOf(1, -2), intArrayOf(2, -1), intArrayOf(-1, -2), intArrayOf(-2, -1)
            )
            for (i in 0 until cells) {
                val r = i / size; val c = i % size
                for (m in moves) {
                    val rr = r + m[0]; val cc = c + m[1]
                    if (rr in 0 until size && cc in 0 until size) peerSets[i].add(rr * size + cc)
                }
            }
        }
        peers = Array(cells) { peerSets[it].toIntArray() }
    }

    /** Human-readable name of unit [index] (1-based numbering), e.g. "row 3", "box 5", "main diagonal". */
    fun unitName(index: Int): String {
        val n = size
        val variants = spec.variants
        return when {
            index < n -> "row ${index + 1}"
            index < 2 * n -> "column ${index - n + 1}"
            index < 3 * n -> "box ${index - 2 * n + 1}"
            else -> {
                var k = index - 3 * n
                if (SudokuVariant.X in variants) {
                    if (k == 0) return "the main diagonal"
                    if (k == 1) return "the anti-diagonal"
                    k -= 2
                }
                "window ${k + 1}"
            }
        }
    }

    /** "row 4, column 7" (1-based). */
    fun cellName(cell: Int): String = "row ${cell / size + 1}, column ${cell % size + 1}"

    companion object {
        private val cache = ConcurrentHashMap<SudokuSpec, SudokuLayout>()

        fun of(spec: SudokuSpec): SudokuLayout = cache.getOrPut(spec) { SudokuLayout(spec) }

        val CLASSIC: SudokuLayout get() = of(SudokuSpec.CLASSIC_9)
    }
}
