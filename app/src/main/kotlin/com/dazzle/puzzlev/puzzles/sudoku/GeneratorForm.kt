package com.dazzle.puzzlev.puzzles.sudoku

import kotlinx.serialization.Serializable

/**
 * Everything the New Sudoku screen lets you choose (except the seed). The same class is what
 * saved configurations and presets store, so "apply preset" and "apply saved configuration" are
 * the same operation. All fields have defaults so older saved JSON keeps loading.
 */
@Serializable
data class GeneratorForm(
    val size: Int = 9,
    val variants: List<String> = emptyList(),
    val symbolMode: String = DIGITS,
    val customSymbols: String = "",
    val policy: String = "ONE",
    val policyN: Int = 2,
    val policyMin: Int = 2,
    val policyMax: Int = 4,
    val difficulty: String = "EASY",
    val autoClues: Boolean = true,
    val clues: Int = 32
) {
    fun variantSet(): Set<SudokuVariant> = variants.mapNotNull { SudokuVariant.fromName(it) }.toSet()

    fun difficultyValue(): Difficulty = Difficulty.fromName(difficulty) ?: Difficulty.EASY

    fun policyKind(): PolicyKind = SolutionPolicy.fromName(policy) ?: PolicyKind.ONE

    fun spec(): SudokuSpec? = try { SudokuSpec(size, variantSet()) } catch (e: IllegalArgumentException) { null }

    fun solutionPolicy(): SolutionPolicy? = try {
        when (policyKind()) {
            PolicyKind.ONE -> SolutionPolicy.ONE
            PolicyKind.EXACT -> SolutionPolicy.exactly(policyN)
            PolicyKind.RANGE -> SolutionPolicy.range(policyMin, policyMax)
            PolicyKind.ANY -> SolutionPolicy.ANY
        }
    } catch (e: IllegalArgumentException) { null }

    fun symbolError(): String? {
        if (symbolMode != CUSTOM) return null
        val s = customSymbols.trim()
        return if (s.length != size || s.any { it.isWhitespace() || Character.isSurrogate(it) } || s.toSet().size != size) {
            "Custom symbols: enter exactly $size different characters (no spaces)."
        } else null
    }

    /** Symbols shown for digits 1..size, in order. Only meaningful when [symbolError] is null. */
    fun symbols(): String = symbolsFor(symbolMode, customSymbols, size)

    /** A user-facing problem with this form, or null if it can be generated. */
    fun validate(): String? {
        SudokuSpec.unsupportedReason(size, variantSet())?.let { return it }
        if (solutionPolicy() == null) return "The solution-count settings are not valid."
        symbolError()?.let { return it }
        return null
    }

    /** Builds the generator config; call only when [validate] is null. */
    fun toConfig(seed: Long): GeneratorConfig {
        val spec = spec() ?: error("Invalid form")
        val range = spec.clueRange
        return GeneratorConfig(
            difficulty = difficultyValue(),
            targetClues = if (autoClues) null else clues.coerceIn(range.first, range.last),
            seed = seed,
            spec = spec,
            policy = solutionPolicy() ?: error("Invalid form")
        )
    }

    /** Clamps values that depend on each other (size, variants, clue range, policy parameters). */
    fun normalized(): GeneratorForm {
        val sz = if (size in SudokuSpec.SIZES) size else 9
        val vs = variants.mapNotNull { SudokuVariant.fromName(it) }
            .filter { it != SudokuVariant.WINDOKU || sz == 9 }.distinct().map { it.name }
        val range = SudokuSpec.boxShape(sz).let { SudokuSpec(sz).clueRange }
        val n = policyN.coerceIn(2, SolutionPolicy.MAX_COUNT)
        val lo = policyMin.coerceIn(1, SolutionPolicy.MAX_COUNT - 1)
        val hi = policyMax.coerceIn(lo + 1, SolutionPolicy.MAX_COUNT)
        return copy(
            size = sz, variants = vs, clues = clues.coerceIn(range.first, range.last),
            policyN = n, policyMin = lo, policyMax = hi
        )
    }

    companion object {
        const val DIGITS = "DIGITS"
        const val LETTERS = "LETTERS"
        const val CUSTOM = "CUSTOM"

        fun symbolsFor(mode: String, custom: String, size: Int): String = when (mode) {
            LETTERS -> "ABCDEFGHI".take(size)
            CUSTOM -> custom.trim()
            else -> "123456789".take(size)
        }
    }
}
