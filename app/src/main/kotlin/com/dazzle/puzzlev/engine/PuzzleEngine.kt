package com.dazzle.puzzlev.engine

/**
 * Minimal contract every puzzle type implements. Deliberately small in Milestone 1;
 * it is formalised into the module SDK in Milestone 9.
 */
interface PuzzleEngine {
    /** Stable identifier stored in history records (never change once released). */
    val typeId: String

    /** Bump when generation logic changes, so seeds stay reproducible per version. */
    val generatorVersion: Int
}

/**
 * Outcome of a solver query. Defined now so a timeout can never be confused with
 * proof of impossibility. Used by the solver infrastructure from Milestone 4.
 */
sealed interface SolveResult<out S> {
    data class Solved<S>(val solution: S) : SolveResult<S>
    /** Search completed and proved that no solution exists. */
    data object NoSolutionProven : SolveResult<Nothing>
    data object TimedOut : SolveResult<Nothing>
    data object Cancelled : SolveResult<Nothing>
    data object CountUnknown : SolveResult<Nothing>
}
