package com.dazzle.puzzlev.puzzles.sudoku

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Config JSON stored with each Sudoku record (`configJson`). Every field is optional so that
 * Milestone 1 records (`{"puzzleId":"classic-test-1"}`) keep loading.
 */
@Serializable
data class SudokuPuzzleInfo(
    val v: Int = 1,
    val puzzleId: String? = null,
    val requestedDifficulty: String? = null,
    /** null = automatic starting numbers. */
    val requestedClues: Int? = null,
    val actualClues: Int? = null,
    val actualGrade: Int? = null,
    val attempts: Int? = null
) {
    fun toJson(): String = codec.encodeToString(SudokuPuzzleInfo.serializer(), this)

    /** One-line description, e.g. "Medium · 24 starting numbers · seed 123456". */
    fun describe(seed: Long?): String {
        if (puzzleId == SudokuEngine.TEST_PUZZLE_ID) return "Built-in test puzzle"
        val parts = mutableListOf<String>()
        val actual = Difficulty.fromLevel(actualGrade)
        val requested = Difficulty.fromName(requestedDifficulty)
        if (actual != null) {
            parts += if (requested != null && requested != actual && requestedClues == null) {
                "${actual.label} (requested ${requested.label})"
            } else actual.label
        }
        actualClues?.let { parts += "$it starting numbers" }
        seed?.let { parts += "seed $it" }
        return parts.joinToString(" · ").ifEmpty { "Sudoku" }
    }

    companion object {
        private val codec = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        fun parse(json: String): SudokuPuzzleInfo =
            try { codec.decodeFromString(SudokuPuzzleInfo.serializer(), json) } catch (e: Exception) { SudokuPuzzleInfo() }

        fun fromGenerated(p: GeneratedPuzzle) = SudokuPuzzleInfo(
            requestedDifficulty = p.config.difficulty.name,
            requestedClues = p.config.targetClues,
            actualClues = p.clues,
            actualGrade = p.grade,
            attempts = p.attempts
        )

        fun testPuzzle() = SudokuPuzzleInfo(puzzleId = SudokuEngine.TEST_PUZZLE_ID)
    }
}
