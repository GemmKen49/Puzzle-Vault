package com.dazzle.puzzlev.puzzles.sudoku

import kotlinx.serialization.Serializable

/**
 * Config JSON stored with each Sudoku record (`configJson`). Every field is optional so that
 * Milestone 1 and 2 records keep loading (they imply a classic 9x9 puzzle with digits and
 * exactly one solution).
 */
@Serializable
data class SudokuPuzzleInfo(
    val v: Int = 1,
    val puzzleId: String? = null,
    val requestedDifficulty: String? = null,
    /** null = automatic starting numbers. */
    val requestedClues: Int? = null,
    val actualClues: Int? = null,
    /** Technique grade 1..3; null when difficulty does not apply (policy other than "exactly one"). */
    val actualGrade: Int? = null,
    val attempts: Int? = null,
    // ---- Milestone 3 ----
    val size: Int = 9,
    val variants: List<String> = emptyList(),
    /** Symbols for digits 1..size; null = ordinary digits. */
    val symbols: String? = null,
    val policy: String = "ONE",
    val policyMin: Int? = null,
    val policyMax: Int? = null,
    /** Verified number of solutions (null = not counted). */
    val solutionCount: Int? = null
) {
    fun toJson(): String = encodeInfo(this)

    fun variantSet(): Set<SudokuVariant> = variants.mapNotNull { SudokuVariant.fromName(it) }.toSet()

    /** Spec of this puzzle; falls back to classic 9x9 if the stored combination is not valid. */
    fun spec(): SudokuSpec = try { SudokuSpec(size, variantSet()) } catch (e: IllegalArgumentException) { SudokuSpec.CLASSIC_9 }

    fun solutionPolicy(): SolutionPolicy = try {
        when (SolutionPolicy.fromName(policy) ?: PolicyKind.ONE) {
            PolicyKind.ONE -> SolutionPolicy.ONE
            PolicyKind.EXACT -> SolutionPolicy.exactly(policyMin ?: 2)
            PolicyKind.RANGE -> SolutionPolicy.range(policyMin ?: 2, policyMax ?: 3)
            PolicyKind.ANY -> SolutionPolicy.ANY
        }
    } catch (e: IllegalArgumentException) { SolutionPolicy.ONE }

    /** Display symbols for digits 1..size. */
    fun symbolString(): String {
        val n = spec().size
        return symbols?.takeIf { it.length == n } ?: "123456789".take(n)
    }

    /** One-line description, e.g. "6×6 · X-Sudoku · Medium · 6 starting numbers · seed 123456". */
    fun describe(seed: Long?): String {
        if (puzzleId == SudokuEngine.TEST_PUZZLE_ID) return "Built-in test puzzle"
        val parts = mutableListOf<String>()
        val spec = spec()
        if (spec.size != 9) parts += spec.label
        if (spec.variants.isNotEmpty()) {
            parts += SudokuVariant.entries.filter { it in spec.variants }.joinToString(" + ") { it.label }
        }
        val actual = Difficulty.fromLevel(actualGrade)
        val requested = Difficulty.fromName(requestedDifficulty)
        if (actual != null) {
            parts += if (requested != null && requested != actual && requestedClues == null) {
                "${actual.label} (requested ${requested.label})"
            } else actual.label
        }
        val pol = solutionPolicy()
        if (pol.kind != PolicyKind.ONE) {
            parts += if (solutionCount != null && pol.kind != PolicyKind.ANY) {
                "$solutionCount solutions"
            } else pol.describe()
        }
        actualClues?.let { parts += "$it starting numbers" }
        seed?.let { parts += "seed $it" }
        return parts.joinToString(" · ").ifEmpty { "Sudoku" }
    }

    /** Labelled rows for the "Game details" pop-up. */
    fun details(seed: Long?, generatorVersion: Int? = null): List<Pair<String, String>> {
        if (puzzleId == SudokuEngine.TEST_PUZZLE_ID) {
            return listOf("Puzzle" to "Built-in test puzzle", "Grid" to "9×9", "Solutions" to "exactly one solution")
        }
        val spec = spec()
        val rows = mutableListOf<Pair<String, String>>()
        rows += "Grid" to spec.label
        rows += "Variants" to if (spec.variants.isEmpty()) "None" else
            SudokuVariant.entries.filter { it in spec.variants }.joinToString(" + ") { it.label }
        val actual = Difficulty.fromLevel(actualGrade)
        val requested = Difficulty.fromName(requestedDifficulty)
        rows += "Difficulty" to when {
            actual == null -> "Not graded (more than one solution allowed)"
            requested != null && requested != actual && requestedClues == null -> "${actual.label} (requested ${requested.label})"
            else -> actual.label
        }
        actualClues?.let { rows += "Starting numbers" to it.toString() }
        val pol = solutionPolicy()
        rows += "Solutions" to when {
            solutionCount != null && pol.kind != PolicyKind.ANY -> pol.describe() + " (verified: $solutionCount)"
            else -> pol.describe()
        }
        val sym = symbolString()
        if (sym != "123456789".take(spec.size)) rows += "Symbols" to sym
        rows += "Seed" to (seed?.toString() ?: "—")
        generatorVersion?.let { rows += "Generator version" to it.toString() }
        return rows
    }

    companion object {
        fun parse(json: String): SudokuPuzzleInfo =
            try { decodeInfo(json) } catch (e: Exception) { SudokuPuzzleInfo() }

        fun fromGenerated(p: GeneratedPuzzle, symbols: String? = null): SudokuPuzzleInfo {
            val pol = p.config.policy
            return SudokuPuzzleInfo(
                requestedDifficulty = p.config.difficulty.name,
                requestedClues = p.config.targetClues,
                actualClues = p.clues,
                actualGrade = p.grade,
                attempts = p.attempts,
                size = p.config.spec.size,
                variants = p.config.spec.variants.map { it.name },
                symbols = symbols?.takeIf { it != "123456789".take(p.config.spec.size) },
                policy = pol.kind.name,
                policyMin = if (pol.kind == PolicyKind.ONE || pol.kind == PolicyKind.ANY) null else pol.min,
                policyMax = if (pol.kind == PolicyKind.RANGE) pol.max else null,
                solutionCount = p.solutionCount
            )
        }

        fun testPuzzle() = SudokuPuzzleInfo(puzzleId = SudokuEngine.TEST_PUZZLE_ID)
    }
}
