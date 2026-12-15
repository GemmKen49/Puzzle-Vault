package com.dazzle.puzzlev.puzzles.sudoku

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Versioned, JSON-serialisable grid state. [cells] is size*size digits ('0' = empty): 16, 36 or 81.
 * Stored in the history table as text so future puzzle types need no migrations.
 */
@Serializable
data class SudokuSnapshot(val v: Int = VERSION, val cells: String, val notes: String = "") {

    fun toIntArray(): IntArray {
        require(cells.length in VALID_LENGTHS && cells.all { it in '0'..'9' }) { "Invalid snapshot" }
        return IntArray(cells.length) { cells[it] - '0' }
    }

    /** Pencil marks as per-cell digit masks (all zero if none were saved, e.g. older saves). */
    fun notesArray(): IntArray = PencilNotes.decode(notes, cells.length)

    fun toJson(): String = codec.encodeToString(SudokuSnapshot.serializer(), this)

    companion object {
        const val VERSION = 1
        /** 4x4, 6x6 and 9x9 grids. */
        private val VALID_LENGTHS = SudokuSpec.SIZES.map { it * it }
        private val codec = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        fun of(cells: IntArray, notes: IntArray? = null) = SudokuSnapshot(
            cells = cells.joinToString("") { it.toString() },
            notes = if (notes == null) "" else PencilNotes.encode(notes)
        )

        fun fromJson(json: String): SudokuSnapshot = codec.decodeFromString(SudokuSnapshot.serializer(), json)
    }
}
