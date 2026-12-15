package com.dazzle.puzzlev.puzzles.akari

import com.dazzle.puzzlev.puzzles.sudoku.Difficulty
import com.dazzle.puzzlev.puzzles.sudoku.PolicyKind
import com.dazzle.puzzlev.puzzles.sudoku.SolutionPolicy
import kotlinx.serialization.Serializable

/** Everything the New Akari screen lets you choose (except the seed). Used for presets, saved configurations and last-used settings. */
@Serializable
data class AkariForm(
    val size: Int = 7,
    val blackPercent: Int = 25,
    val difficulty: String = "MEDIUM",
    val autoClues: Boolean = true,
    val cluePercent: Int = 60,
    val policy: String = "ONE",
    val policyN: Int = 2,
    val policyMin: Int = 2,
    val policyMax: Int = 4
) {
    fun difficultyValue(): Difficulty = Difficulty.fromName(difficulty) ?: Difficulty.MEDIUM
    fun policyKind(): PolicyKind = SolutionPolicy.fromName(policy) ?: PolicyKind.ONE

    fun solutionPolicy(): SolutionPolicy? = try {
        when (policyKind()) {
            PolicyKind.ONE -> SolutionPolicy.ONE
            PolicyKind.EXACT -> SolutionPolicy.exactly(policyN)
            PolicyKind.RANGE -> SolutionPolicy.range(policyMin, policyMax)
            PolicyKind.ANY -> SolutionPolicy.ANY
        }
    } catch (e: IllegalArgumentException) { null }

    fun validate(): String? = when {
        size !in AkariConfig.SIZES -> "Unsupported board size."
        blackPercent !in AkariConfig.MIN_BLACK..AkariConfig.MAX_BLACK -> "Black cells must be between ${AkariConfig.MIN_BLACK}% and ${AkariConfig.MAX_BLACK}%."
        solutionPolicy() == null -> "The solution-count settings are not valid."
        else -> null
    }

    /** Builds the generator config; call only when [validate] is null. */
    fun toConfig(seed: Long): AkariConfig = AkariConfig(
        size = size,
        blackPercent = blackPercent,
        difficulty = difficultyValue(),
        cluePercent = if (autoClues) null else cluePercent.coerceIn(AkariConfig.MIN_CLUE_PERCENT, 100),
        seed = seed,
        policy = solutionPolicy() ?: error("Invalid form")
    )

    fun normalized(): AkariForm {
        val sz = if (size in AkariConfig.SIZES) size else 7
        val lo = policyMin.coerceIn(1, SolutionPolicy.MAX_COUNT - 1)
        return copy(
            size = sz,
            blackPercent = blackPercent.coerceIn(AkariConfig.MIN_BLACK, AkariConfig.MAX_BLACK),
            cluePercent = cluePercent.coerceIn(AkariConfig.MIN_CLUE_PERCENT, 100),
            policyN = policyN.coerceIn(2, SolutionPolicy.MAX_COUNT),
            policyMin = lo,
            policyMax = policyMax.coerceIn(lo + 1, SolutionPolicy.MAX_COUNT)
        )
    }

    companion object {
        fun forSize(size: Int) = AkariForm(size = size, blackPercent = AkariConfig.defaultBlackPercent(size))
    }
}

object AkariPresets {
    class Preset(val name: String, val form: AkariForm)

    val all: List<Preset> = listOf(
        Preset("Tiny 5×5 · Easy", AkariForm.forSize(5).copy(difficulty = "EASY")),
        Preset("Classic 7×7 · Medium", AkariForm.forSize(7).copy(difficulty = "MEDIUM")),
        Preset("Standard 10×10 · Medium", AkariForm.forSize(10).copy(difficulty = "MEDIUM")),
        Preset("Large 10×10 · Hard", AkariForm.forSize(10).copy(difficulty = "HARD")),
        Preset("Huge 14×14 · Hard", AkariForm.forSize(14).copy(difficulty = "HARD")),
        Preset("Two solutions (7×7)", AkariForm.forSize(7).copy(policy = "EXACT", policyN = 2)),
        Preset("A few solutions (7×7, 2–5)", AkariForm.forSize(7).copy(policy = "RANGE", policyMin = 2, policyMax = 5)),
        Preset("Anything goes (10×10)", AkariForm.forSize(10).copy(policy = "ANY", autoClues = false, cluePercent = 40))
    )
}
