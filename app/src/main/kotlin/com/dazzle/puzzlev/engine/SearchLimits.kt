package com.dazzle.puzzlev.engine

enum class StopReason { TIMED_OUT, CANCELLED }

/**
 * Budget for a long-running search. Searches poll [stopReason] periodically and report
 * TimedOut/Cancelled instead of a result, so an expired budget is never mistaken for a proof.
 */
class SearchLimits(
    private val deadlineNanos: Long = Long.MAX_VALUE,
    private val isCancelled: () -> Boolean = { false }
) {
    fun stopReason(): StopReason? = when {
        isCancelled() -> StopReason.CANCELLED
        deadlineNanos != Long.MAX_VALUE && System.nanoTime() - deadlineNanos > 0 -> StopReason.TIMED_OUT
        else -> null
    }

    companion object {
        fun withTimeoutMs(ms: Long, isCancelled: () -> Boolean = { false }) =
            SearchLimits(System.nanoTime() + ms * 1_000_000L, isCancelled)
    }
}
