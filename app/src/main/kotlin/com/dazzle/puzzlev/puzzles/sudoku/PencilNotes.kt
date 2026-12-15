package com.dazzle.puzzlev.puzzles.sudoku

/**
 * Pencil marks: per cell a bitmask of digits (bit d = digit d). Notes are only notes: they are not moves,
 * are not part of the move log, and hints ignore them.
 */
object PencilNotes {

    fun toggle(notes: IntArray, cell: Int, digit: Int) {
        notes[cell] = notes[cell] xor (1 shl digit)
    }

    fun has(notes: IntArray, cell: Int, digit: Int): Boolean = notes[cell] and (1 shl digit) != 0

    fun digits(mask: Int, size: Int): List<Int> = (1..size).filter { mask and (1 shl it) != 0 }

    /** Removes [digit] from the notes of every cell that shares a rule with [cell] (row, column, box, variants). */
    fun clearFromPeers(layout: SudokuLayout, notes: IntArray, cell: Int, digit: Int) {
        val bit = (1 shl digit).inv()
        for (p in layout.peers[cell]) notes[p] = notes[p] and bit
    }

    /** "cell:mask,cell:mask" for non-empty cells only (empty string = no notes). */
    fun encode(notes: IntArray): String =
        notes.indices.filter { notes[it] != 0 }.joinToString(",") { "$it:${notes[it]}" }

    fun decode(text: String, cells: Int): IntArray {
        val out = IntArray(cells)
        if (text.isEmpty()) return out
        for (part in text.split(',')) {
            val kv = part.split(':')
            val cell = kv.getOrNull(0)?.toIntOrNull() ?: continue
            val mask = kv.getOrNull(1)?.toIntOrNull() ?: continue
            if (cell in 0 until cells) out[cell] = mask
        }
        return out
    }
}
