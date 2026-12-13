package com.dazzle.puzzlev.puzzles.sudoku

enum class SudokuVariant(val label: String) {
    X("X-Sudoku"),
    WINDOKU("Windoku"),
    ANTI_KNIGHT("Anti-knight");

    companion object {
        fun fromName(name: String?): SudokuVariant? = entries.firstOrNull { it.name == name }
    }
}

/**
 * Shape of a puzzle: grid size plus constraint variants. Digits are always 1..size internally;
 * symbols are a display concern only.
 */
data class SudokuSpec(val size: Int, val variants: Set<SudokuVariant> = emptySet()) {

    init {
        require(size in SIZES) { "Unsupported grid size $size" }
        unsupportedReason(size, variants)?.let { throw IllegalArgumentException(it) }
    }

    /** Box height/width: 4x4 -> 2x2, 6x6 -> 2x3 (2 rows, 3 columns), 9x9 -> 3x3. */
    val boxRows: Int get() = boxShape(size).first
    val boxCols: Int get() = boxShape(size).second
    val cells: Int get() = size * size

    /** Allowed range for a manual starting-number count. */
    val clueRange: IntRange get() = when (size) {
        4 -> 4..12
        6 -> 8..24
        else -> 22..60
    }

    /** Target for Easy in automatic mode. */
    val easyClues: Int get() = when (size) { 4 -> 8; 6 -> 18; else -> 36 }

    /** Target for automatic mode when difficulty does not apply (non-unique policies without a manual count). */
    val defaultClues: Int get() = when (size) { 4 -> 6; 6 -> 14; else -> 30 }

    val label: String get() = "${size}×$size"

    companion object {
        val SIZES = listOf(4, 6, 9)

        private val XK = setOf(SudokuVariant.X, SudokuVariant.ANTI_KNIGHT)
        private val XWK = setOf(SudokuVariant.X, SudokuVariant.WINDOKU, SudokuVariant.ANTI_KNIGHT)

        // Declared after the values above: its constructor reads them.
        val CLASSIC_9 = SudokuSpec(9)

        fun boxShape(size: Int): Pair<Int, Int> = when (size) {
            4 -> 2 to 2
            6 -> 2 to 3
            else -> 3 to 3
        }

        /** Null if the combination is supported (a solution grid exists and the solver finds one quickly). */
        fun unsupportedReason(size: Int, variants: Set<SudokuVariant>): String? = when {
            size !in SIZES -> "Unsupported grid size"
            SudokuVariant.WINDOKU in variants && size != 9 -> "Windoku needs a 9×9 grid"
            variants == XK && size != 9 -> "X-Sudoku with Anti-knight has no valid grids at ${size}×$size"
            variants == XWK -> "X-Sudoku + Windoku + Anti-knight is not supported: the solver found no valid grid within its budget"
            else -> null
        }
    }
}
