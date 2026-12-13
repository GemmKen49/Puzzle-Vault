package com.dazzle.puzzlev.puzzles.sudoku

import com.dazzle.puzzlev.engine.SearchLimits
import com.dazzle.puzzlev.engine.SolveResult
import com.dazzle.puzzlev.engine.StopReason
import java.util.Random

/**
 * Difficulty is graded by the techniques needed (see [LogicSolver]), not by clue count, and only
 * applies when the solution policy is "exactly one". In automatic mode Easy targets
 * [SudokuSpec.easyClues] numbers; Medium and Hard remove as many as their technique ceiling
 * allows (sparse puzzles).
 */
enum class Difficulty(val level: Int, val label: String) {
    EASY(1, "Easy"),
    MEDIUM(2, "Medium"),
    HARD(3, "Hard");

    fun autoCluesFor(spec: SudokuSpec): Int? = if (this == EASY) spec.easyClues else null

    companion object {
        fun fromLevel(level: Int?): Difficulty? = entries.firstOrNull { it.level == level }
        fun fromName(name: String?): Difficulty? = entries.firstOrNull { it.name == name }
    }
}

/**
 * @property targetClues null = automatic. A number = manual: stop at exactly that many starting
 * numbers if reachable (difficulty is then only a ceiling and the actual grade is reported).
 * @property difficulty only used when [policy] is "exactly one".
 */
data class GeneratorConfig(
    val difficulty: Difficulty,
    val targetClues: Int?,
    val seed: Long,
    val spec: SudokuSpec = SudokuSpec.CLASSIC_9,
    val policy: SolutionPolicy = SolutionPolicy.ONE
) {
    init {
        require(targetClues == null || targetClues in spec.clueRange) {
            "Starting numbers must be in ${spec.clueRange} for ${spec.label}"
        }
    }

    companion object {
        /** Classic 9x9 manual range (see [SudokuSpec.clueRange] for other sizes). */
        const val MIN_CLUES = 22
        const val MAX_CLUES = 60
    }
}

class GeneratedPuzzle(
    val config: GeneratorConfig,
    val puzzle: IntArray,
    val solution: IntArray,
    /** Technique grade 1..3; null when the policy is not "exactly one" (difficulty does not apply). */
    val grade: Int?,
    val attempts: Int,
    /** Verified solution count; null for the unrestricted policy (not counted). */
    val solutionCount: Int?
) {
    val clues: Int get() = puzzle.count { it != 0 }
    val difficultyMatched: Boolean get() = grade == null || grade == config.difficulty.level
    val cluesMatched: Boolean get() = config.targetClues == null || clues == config.targetClues
}

sealed interface GenerationOutcome {
    data class Success(val puzzle: GeneratedPuzzle) : GenerationOutcome
    data object TimedOut : GenerationOutcome
    data object Cancelled : GenerationOutcome
    /** The search finished but no attempt produced a puzzle meeting the solution-count policy. */
    data object NotFound : GenerationOutcome
    /** Internal inconsistency (uniqueness safety check failed, or the spec has no valid grid). Should not happen. */
    data object Failed : GenerationOutcome
}

/**
 * Seeded Sudoku generator. The result is a pure function of (VERSION, config): wall-clock time
 * can abort a run (TimedOut) but never changes the puzzle a given seed produces.
 */
object SudokuGenerator {
    /** Bump whenever output for an existing (config) would change. */
    const val VERSION = 1

    private const val MAX_ATTEMPTS_UNIQUE = 20
    private const val MAX_ATTEMPTS_OTHER = 60

    fun generate(config: GeneratorConfig, limits: SearchLimits = SearchLimits()): GenerationOutcome {
        val layout = SudokuLayout.of(config.spec)
        val policy = config.policy
        val rng = Random(config.seed)
        val maxAttempts = if (policy.kind == PolicyKind.ONE) MAX_ATTEMPTS_UNIQUE else MAX_ATTEMPTS_OTHER
        var best: GeneratedPuzzle? = null
        var bestScore = Int.MIN_VALUE

        for (attempt in 1..maxAttempts) {
            limits.stopReason()?.let { return stopOutcome(it) }

            val solution = when (val r = SudokuSolver.solve(layout, IntArray(layout.cells), rng, limits)) {
                is SolveResult.Solved -> r.solution
                SolveResult.TimedOut -> return GenerationOutcome.TimedOut
                SolveResult.Cancelled -> return GenerationOutcome.Cancelled
                else -> return GenerationOutcome.Failed // proven unsolvable spec (or CountUnknown)
            }

            val puzzle = removeCells(layout, solution, config, rng, limits)
                ?: return limits.stopReason()?.let { stopOutcome(it) } ?: GenerationOutcome.Cancelled

            // Independent safety check of the solution-count policy on the final puzzle.
            var count: Int? = null
            if (policy.kind != PolicyKind.ANY) {
                val limit = policy.upper + 1
                when (val c = SudokuSolver.countSolutions(layout, puzzle, limit, limits)) {
                    is CountOutcome.Counted -> {
                        if (c.capped || !policy.accepts(c.count)) continue
                        count = c.count
                    }
                    CountOutcome.TimedOut -> return GenerationOutcome.TimedOut
                    CountOutcome.Cancelled -> return GenerationOutcome.Cancelled
                }
            }

            val grade = if (policy.kind == PolicyKind.ONE) LogicSolver.grade(layout, puzzle) else null
            val candidate = GeneratedPuzzle(config, puzzle, solution, grade, attempt, count)
            val accepted = if (policy.kind == PolicyKind.ONE && config.targetClues == null) {
                candidate.difficultyMatched
            } else {
                candidate.cluesMatched
            }
            if (accepted) return GenerationOutcome.Success(candidate)

            val score = (if (candidate.difficultyMatched) 1000 else 0) +
                (if (candidate.cluesMatched) 500 else 0) -
                kotlin.math.abs(candidate.clues - (config.targetClues ?: candidate.clues))
            if (score > bestScore) { best = candidate; bestScore = score }
        }

        // No attempt fully satisfied the request; return the closest one. Callers report the mismatch.
        return best?.let { GenerationOutcome.Success(it) }
            ?: if (policy.kind == PolicyKind.ONE) GenerationOutcome.Failed else GenerationOutcome.NotFound
    }

    private fun stopOutcome(reason: StopReason) = when (reason) {
        StopReason.TIMED_OUT -> GenerationOutcome.TimedOut
        StopReason.CANCELLED -> GenerationOutcome.Cancelled
    }

    /**
     * Greedy removal in a seeded random order. A cell stays removed only if the puzzle still
     * meets the policy (and, for "exactly one" Easy/Medium, the technique ceiling). Removing a
     * clue can only increase the solution count, so this never needs to re-add numbers.
     */
    private fun removeCells(
        layout: SudokuLayout,
        solution: IntArray,
        config: GeneratorConfig,
        rng: Random,
        limits: SearchLimits
    ): IntArray? {
        val cells = layout.cells
        val policy = config.policy
        val puzzle = solution.copyOf()
        val order = IntArray(cells) { it }
        for (a in cells - 1 downTo 1) {
            val b = rng.nextInt(a + 1)
            val t = order[a]; order[a] = order[b]; order[b] = t
        }
        var clues = cells
        val target = config.targetClues ?: when (policy.kind) {
            PolicyKind.ONE -> config.difficulty.autoCluesFor(config.spec)
            PolicyKind.ANY -> config.spec.defaultClues
            else -> null
        }
        for (cell in order) {
            if (target != null && clues <= target) break
            if (limits.stopReason() != null) return null
            val v = puzzle[cell]
            puzzle[cell] = 0
            val keep = when (policy.kind) {
                PolicyKind.ANY -> true
                PolicyKind.ONE ->
                    if (config.difficulty == Difficulty.HARD) {
                        // Cheap shortcut first: anything the logic solver completes is unique. Only
                        // puzzles it cannot finish need the (much slower) exhaustive search.
                        if (LogicSolver.run(layout, puzzle, 2).solved) {
                            true
                        } else {
                            when (val c = SudokuSolver.countSolutions(layout, puzzle, 2, limits)) {
                                is CountOutcome.Counted -> c.count == 1
                                else -> return null
                            }
                        }
                    } else {
                        // Logic-solvable implies unique, so no search is needed here.
                        LogicSolver.run(layout, puzzle, config.difficulty.level).solved
                    }
                else ->
                    when (val c = SudokuSolver.countSolutions(layout, puzzle, policy.upper + 1, limits)) {
                        is CountOutcome.Counted -> !c.capped
                        else -> return null
                    }
            }
            if (keep) clues-- else puzzle[cell] = v
        }
        return puzzle
    }
}
