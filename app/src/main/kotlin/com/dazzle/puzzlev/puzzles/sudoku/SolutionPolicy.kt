package com.dazzle.puzzlev.puzzles.sudoku

enum class PolicyKind { ONE, EXACT, RANGE, ANY }

/**
 * How many solutions a generated puzzle may have.
 * ONE = exactly one, EXACT = exactly [min] (== [max]), RANGE = between [min] and [max], ANY = unrestricted.
 */
data class SolutionPolicy(val kind: PolicyKind = PolicyKind.ONE, val min: Int = 1, val max: Int = 1) {

    init {
        when (kind) {
            PolicyKind.ONE -> require(min == 1 && max == 1)
            PolicyKind.EXACT -> require(min == max && min in 2..MAX_COUNT) { "Exact count must be 2..$MAX_COUNT" }
            PolicyKind.RANGE -> require(min in 1 until max && max <= MAX_COUNT) { "Range must satisfy 1 <= min < max <= $MAX_COUNT" }
            PolicyKind.ANY -> Unit
        }
    }

    /** Smallest acceptable solution count. */
    val lower: Int get() = if (kind == PolicyKind.ANY) 1 else min

    /** Largest acceptable solution count (Int.MAX_VALUE = unbounded). */
    val upper: Int get() = if (kind == PolicyKind.ANY) Int.MAX_VALUE else max

    fun accepts(count: Int): Boolean = count in lower..upper

    fun describe(): String = when (kind) {
        PolicyKind.ONE -> "exactly one solution"
        PolicyKind.EXACT -> "exactly $min solutions"
        PolicyKind.RANGE -> "$min–$max solutions"
        PolicyKind.ANY -> "any number of solutions"
    }

    companion object {
        const val MAX_COUNT = 10
        val ONE = SolutionPolicy()
        val ANY = SolutionPolicy(PolicyKind.ANY)
        fun exactly(n: Int) = SolutionPolicy(PolicyKind.EXACT, n, n)
        fun range(min: Int, max: Int) = SolutionPolicy(PolicyKind.RANGE, min, max)
        fun fromName(name: String?): PolicyKind? = PolicyKind.entries.firstOrNull { it.name == name }
    }
}
