package com.dazzle.puzzlev.core.stats

/** Aggregates computed directly from history rows; there are no separate counters to drift. */
data class Stats(
    val started: Int = 0,
    val solved: Int = 0,
    val abandoned: Int = 0,
    val inProgress: Int = 0,
    val totalPlaytimeMs: Long = 0,
    val totalMoves: Int = 0,
    val hintsUsed: Int = 0,
    val averageSolveMs: Long? = null,
    val fastestSolveMs: Long? = null,
    val slowestSolveMs: Long? = null,
    val averageSolveMoves: Int? = null
) {
    /** Share of finished games (solved or abandoned) that were solved, 0..100; null if none finished. */
    val solveRatePercent: Int? get() {
        val finished = solved + abandoned
        return if (finished == 0) null else (solved * 100 + finished / 2) / finished
    }
}

/** Raw SQL aggregate row; mapped to [Stats]. Column names must match the constructor parameters. */
data class StatsRow(
    val started: Int,
    val solved: Int,
    val abandoned: Int,
    val inProgress: Int,
    val totalPlaytimeMs: Long,
    val totalMoves: Int,
    val hintsUsed: Int,
    val averageSolveMs: Double?,
    val fastestSolveMs: Long?,
    val slowestSolveMs: Long?,
    val averageSolveMoves: Double?
) {
    fun toStats() = Stats(
        started, solved, abandoned, inProgress, totalPlaytimeMs, totalMoves, hintsUsed,
        averageSolveMs?.toLong(), fastestSolveMs, slowestSolveMs, averageSolveMoves?.let { Math.round(it).toInt() }
    )
}
