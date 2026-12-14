package com.dazzle.puzzlev.core.review

/** Pure helpers shared by the win pop-up and the match review so both show the same numbers. */
object GameSummary {

    fun statusLabel(status: String): String = when (status) {
        "SOLVED" -> "Solved"
        "ABANDONED" -> "Abandoned"
        else -> "In progress"
    }

    /** Only finished games (solved or abandoned) can be reviewed. */
    fun isReviewable(status: String): Boolean = status == "SOLVED" || status == "ABANDONED"

    /** Labelled performance rows for one game. [formatDate] turns epoch milliseconds into text. */
    fun performance(
        status: String,
        playtimeMs: Long,
        moveCount: Int,
        hintsUsed: Int,
        createdAt: Long,
        lastPlayedAt: Long,
        completedAt: Long?,
        moves: List<LoggedMove>,
        formatDate: (Long) -> String
    ): List<Pair<String, String>> {
        val rows = mutableListOf<Pair<String, String>>()
        rows += "Result" to statusLabel(status)
        rows += "Total time" to MoveReplay.clock(playtimeMs)
        rows += "Total moves" to moveCount.toString()
        rows += "Hints used" to hintsUsed.toString()
        rows += "Started" to formatDate(createdAt)
        if (status == "SOLVED" && completedAt != null) rows += "Finished" to formatDate(completedAt)
        else rows += "Last played" to formatDate(lastPlayedAt)
        if (moves.isEmpty()) {
            rows += "Move log" to "None (played before move logging existed)"
        } else {
            rows += "Logged moves" to moves.size.toString()
            rows += "Erases" to moves.count { it.digit == 0 }.toString()
            rows += "Hint reveals" to moves.count { it.isHint }.toString()
            rows += "Time to first move" to MoveReplay.clock(moves.first().elapsedMs)
            val gaps = moves.indices.map { MoveReplay.timeTaken(moves, it) }
            rows += "Average time per move" to MoveReplay.clock(gaps.average().toLong())
            rows += "Longest gap between moves" to MoveReplay.clock(gaps.max())
        }
        return rows
    }
}
