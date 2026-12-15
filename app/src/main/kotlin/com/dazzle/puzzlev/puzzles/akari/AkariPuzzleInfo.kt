package com.dazzle.puzzlev.puzzles.akari

import com.dazzle.puzzlev.puzzles.sudoku.Difficulty
import com.dazzle.puzzlev.puzzles.sudoku.PolicyKind
import com.dazzle.puzzlev.puzzles.sudoku.SolutionPolicy
import kotlinx.serialization.Serializable

/** Config JSON stored with each Akari record (`configJson`). Every field is optional so older/partial JSON still loads. */
@Serializable
data class AkariPuzzleInfo(
    val v: Int = 1,
    val size: Int = 7,
    val blackPercent: Int? = null,
    val requestedDifficulty: String? = null,
    val requestedCluePercent: Int? = null,
    val actualClues: Int? = null,
    val blackCells: Int? = null,
    val actualGrade: Int? = null,
    val attempts: Int? = null,
    val policy: String = "ONE",
    val policyMin: Int? = null,
    val policyMax: Int? = null,
    val solutionCount: Int? = null
) {
    fun toJson(): String = encodeAkariInfo(this)

    fun solutionPolicy(): SolutionPolicy = try {
        when (SolutionPolicy.fromName(policy) ?: PolicyKind.ONE) {
            PolicyKind.ONE -> SolutionPolicy.ONE
            PolicyKind.EXACT -> SolutionPolicy.exactly(policyMin ?: 2)
            PolicyKind.RANGE -> SolutionPolicy.range(policyMin ?: 2, policyMax ?: 3)
            PolicyKind.ANY -> SolutionPolicy.ANY
        }
    } catch (e: IllegalArgumentException) { SolutionPolicy.ONE }

    /** One-line description, e.g. "10×10 · Medium · 12 numbers · seed 123456". */
    fun describe(seed: Long?): String {
        val parts = mutableListOf("${size}×$size")
        val actual = Difficulty.fromLevel(actualGrade)
        val requested = Difficulty.fromName(requestedDifficulty)
        if (actual != null) {
            parts += if (requested != null && requested != actual && requestedCluePercent == null) "${actual.label} (requested ${requested.label})" else actual.label
        }
        val pol = solutionPolicy()
        if (pol.kind != PolicyKind.ONE) {
            parts += if (solutionCount != null && pol.kind != PolicyKind.ANY) "$solutionCount solutions" else pol.describe()
        }
        actualClues?.let { parts += "$it numbers" }
        seed?.let { parts += "seed $it" }
        return parts.joinToString(" · ")
    }

    fun details(seed: Long?, generatorVersion: Int? = null): List<Pair<String, String>> {
        val rows = mutableListOf<Pair<String, String>>()
        rows += "Board" to "${size}×$size"
        val actual = Difficulty.fromLevel(actualGrade)
        val requested = Difficulty.fromName(requestedDifficulty)
        rows += "Difficulty" to when {
            actual == null -> "Not graded (more than one solution allowed)"
            requested != null && requested != actual && requestedCluePercent == null -> "${actual.label} (requested ${requested.label})"
            else -> actual.label
        }
        blackCells?.let { rows += "Black cells" to it.toString() }
        actualClues?.let { rows += "Numbers" to it.toString() }
        val pol = solutionPolicy()
        rows += "Solutions" to if (solutionCount != null && pol.kind != PolicyKind.ANY) pol.describe() + " (verified: $solutionCount)" else pol.describe()
        rows += "Seed" to (seed?.toString() ?: "—")
        generatorVersion?.let { rows += "Generator version" to it.toString() }
        return rows
    }

    companion object {
        fun parse(json: String): AkariPuzzleInfo = try { decodeAkariInfo(json) } catch (e: Exception) { AkariPuzzleInfo() }

        fun fromGenerated(g: GeneratedAkari): AkariPuzzleInfo {
            val pol = g.config.policy
            return AkariPuzzleInfo(
                size = g.config.size,
                blackPercent = g.config.blackPercent,
                requestedDifficulty = g.config.difficulty.name,
                requestedCluePercent = g.config.cluePercent,
                actualClues = g.clues,
                blackCells = g.blackCells,
                actualGrade = g.grade,
                attempts = g.attempts,
                policy = pol.kind.name,
                policyMin = if (pol.kind == PolicyKind.ONE || pol.kind == PolicyKind.ANY) null else pol.min,
                policyMax = if (pol.kind == PolicyKind.RANGE) pol.max else null,
                solutionCount = g.solutionCount
            )
        }
    }
}

/**
 * Versioned Akari state. [layout] is the board ([AkariPuzzle.layoutString]); [bulbs] and [dots] are strings of
 * '0'/'1' per cell (empty = none). Dots are the player's "no bulb" notes.
 */
@Serializable
data class AkariSnapshot(val v: Int = 1, val size: Int, val layout: String, val bulbs: String = "", val dots: String = "") {
    fun puzzle() = AkariPuzzle(size, layout)
    fun bulbArray(): BooleanArray = flags(bulbs)
    fun dotArray(): BooleanArray = flags(dots)
    fun toJson(): String = encodeAkariSnapshot(this)

    private fun flags(s: String) = BooleanArray(size * size) { s.getOrNull(it) == '1' }

    companion object {
        fun of(p: AkariPuzzle, bulbs: BooleanArray? = null, dots: BooleanArray? = null) = AkariSnapshot(
            size = p.size, layout = p.layoutString(),
            bulbs = bulbs?.joinToString("") { if (it) "1" else "0" } ?: "",
            dots = dots?.joinToString("") { if (it) "1" else "0" } ?: ""
        )
        fun fromJson(json: String): AkariSnapshot = decodeAkariSnapshot(json)
    }
}
