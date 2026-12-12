package com.dazzle.puzzlev.core.stats

/** Aggregates computed directly from history rows; there are no separate counters to drift. */
data class Stats(
    val solved: Int = 0,
    val abandoned: Int = 0,
    val totalPlaytimeMs: Long = 0,
    val totalMoves: Int = 0,
    val hintsUsed: Int = 0,
    val averageSolveMs: Long? = null,
    val fastestSolveMs: Long? = null,
    val slowestSolveMs: Long? = null
)

/** Raw SQL aggregate row; mapped to [Stats]. */
data class StatsRow(
    val solved: Int,
    val abandoned: Int,
    val totalPlaytimeMs: Long,
    val totalMoves: Int,
    val hintsUsed: Int,
    val averageSolveMs: Double?,
    val fastestSolveMs: Long?,
    val slowestSolveMs: Long?
) {
    fun toStats() = Stats(
        solved, abandoned, totalPlaytimeMs, totalMoves, hintsUsed,
        averageSolveMs?.toLong(), fastestSolveMs, slowestSolveMs
    )
}
