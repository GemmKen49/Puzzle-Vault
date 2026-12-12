package com.dazzle.puzzlev.puzzles.sudoku

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Versioned, JSON-serialisable grid state. [cells] is 81 digits ('0' = empty).
 * Stored in the history table as text so future puzzle types need no migrations.
 */
@Serializable
data class SudokuSnapshot(val v: Int = VERSION, val cells: String) {

    fun toIntArray(): IntArray {
        require(cells.length == CELLS && cells.all { it in '0'..'9' }) { "Invalid snapshot" }
        return IntArray(CELLS) { cells[it] - '0' }
    }

    fun toJson(): String = codec.encodeToString(SudokuSnapshot.serializer(), this)

    companion object {
        const val VERSION = 1
        private val codec = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        fun of(cells: IntArray) = SudokuSnapshot(cells = cells.joinToString("") { it.toString() })

        fun fromJson(json: String): SudokuSnapshot = codec.decodeFromString(SudokuSnapshot.serializer(), json)
    }
}
