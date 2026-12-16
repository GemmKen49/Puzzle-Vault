package com.dazzle.puzzlev.core.review

/** Pure helpers shared by the win pop-up and the match review so both show the same numbers. */
object GameSummary {

    fun statusLabel(status: String): String = when (status) {
        "SOLVED" -> "Solved"
        "ABANDONED" -> "Abandoned"
        else -> "In progress"
    }

    /** Display names for hint kinds, in the order they are listed. */
    val HINT_KIND_LABELS: List<Pair<String, String>> = listOf(
        "PROGRESS" to "Progress checks",
        "FORCED_CELL" to "Forced-cell highlights",
        "REVEAL" to "Forced-value reveals",
        "TECHNIQUE" to "Technique hints",
        "WRONG_CELL" to "Wrong-cell highlights",
        "FIX_WRONG" to "Wrong-cell fixes"
    )

    /** Per-kind rows with a non-zero count, plus "Type not recorded" for hints used before types were logged. */
    fun hintBreakdown(hintsUsed: Int, kinds: List<Pair<String, Int>>): List<Pair<String, Int>> {
        val byKind = kinds.toMap()
        val rows = HINT_KIND_LABELS.mapNotNull { (kind, label) -> byKind[kind]?.takeIf { it > 0 }?.let { label to it } }
        val known = rows.sumOf { it.second }
        val unknown = (hintsUsed - known).coerceAtLeast(0)
        return if (unknown > 0) rows + ("Type not recorded" to unknown) else rows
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
        formatDate: (Long) -> String,
        /** Hints used per kind (HintKind names), from the hint log; may be empty for games before it existed. */
        hintKinds: List<Pair<String, Int>> = emptyList()
    ): List<Pair<String, String>> {
        val rows = mutableListOf<Pair<String, String>>()
        rows += "Result" to statusLabel(status)
        rows += "Total time" to MoveReplay.clock(playtimeMs)
        rows += "Total moves" to moveCount.toString()
        rows += "Hints used" to hintsUsed.toString()
        rows += hintBreakdown(hintsUsed, hintKinds).map { "   ${it.first}" to it.second.toString() }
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
