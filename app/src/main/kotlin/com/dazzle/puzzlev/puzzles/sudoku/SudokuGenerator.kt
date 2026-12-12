package com.dazzle.puzzlev.puzzles.sudoku

import com.dazzle.puzzlev.engine.SearchLimits
import com.dazzle.puzzlev.engine.SolveResult
import java.util.Random

/**
 * Difficulty is graded by the techniques needed (see [LogicSolver]), not by clue count.
 * [autoClues] is the starting-number target in automatic mode; null means "remove as many numbers
 * as the technique ceiling allows" (such puzzles are sparse, around 22-26 numbers).
 */
enum class Difficulty(val level: Int, val label: String, val autoClues: Int?) {
    EASY(1, "Easy", 36),
    MEDIUM(2, "Medium", null),
    HARD(3, "Hard", null);

    companion object {
        fun fromLevel(level: Int?): Difficulty? = entries.firstOrNull { it.level == level }
        fun fromName(name: String?): Difficulty? = entries.firstOrNull { it.name == name }
    }
}

/**
 * @property targetClues null = automatic (use [Difficulty.autoClues], and for Medium/Hard require
 * the puzzle to actually grade at that level). A number = manual: stop at exactly that many
 * starting numbers if reachable, with [difficulty] acting only as a ceiling (the actual grade is
 * reported).
 */
data class GeneratorConfig(
    val difficulty: Difficulty,
    val targetClues: Int?,
    val seed: Long
) {
    init {
        require(targetClues == null || targetClues in MIN_CLUES..MAX_CLUES)
    }

    companion object {
        const val MIN_CLUES = 22
        const val MAX_CLUES = 60
    }
}

class GeneratedPuzzle(
    val config: GeneratorConfig,
    val puzzle: IntArray,
    val solution: IntArray,
    val grade: Int,
    val attempts: Int
) {
    val clues: Int get() = puzzle.count { it != 0 }
    val difficultyMatched: Boolean get() = grade == config.difficulty.level
    val cluesMatched: Boolean get() = config.targetClues == null || clues == config.targetClues
}

sealed interface GenerationOutcome {
    data class Success(val puzzle: GeneratedPuzzle) : GenerationOutcome
    data object TimedOut : GenerationOutcome
    data object Cancelled : GenerationOutcome
    /** Internal inconsistency (every attempt failed the uniqueness safety check). Should not happen. */
    data object Failed : GenerationOutcome
}

/**
 * Seeded Sudoku generator. The result is a pure function of (VERSION, config): wall-clock time
 * can abort a run (TimedOut) but never changes the puzzle a given seed produces.
 */
object SudokuGenerator {
    /** Bump whenever output for an existing (config) would change. */
    const val VERSION = 1

    private const val MAX_ATTEMPTS = 20

    fun generate(config: GeneratorConfig, limits: SearchLimits = SearchLimits()): GenerationOutcome {
        val rng = Random(config.seed)
        var best: GeneratedPuzzle? = null
        var bestScore = Int.MIN_VALUE

        for (attempt in 1..MAX_ATTEMPTS) {
            limits.stopReason()?.let { return stopOutcome(it) }

            val solution = when (val r = SudokuSolver.solve(IntArray(CELLS), rng, limits)) {
                is SolveResult.Solved -> r.solution
                SolveResult.TimedOut -> return GenerationOutcome.TimedOut
                SolveResult.Cancelled -> return GenerationOutcome.Cancelled
                else -> error("An empty grid always has a solution")
            }

            val puzzle = removeCells(solution, config, rng, limits)
                ?: return limits.stopReason()?.let { stopOutcome(it) } ?: GenerationOutcome.Cancelled

            // Independent safety check: the final puzzle must have exactly one solution.
            when (val c = SudokuSolver.countSolutions(puzzle, 2, limits)) {
                is CountOutcome.Counted -> if (c.count != 1) continue
                CountOutcome.TimedOut -> return GenerationOutcome.TimedOut
                CountOutcome.Cancelled -> return GenerationOutcome.Cancelled
            }

            val candidate = GeneratedPuzzle(config, puzzle, solution, LogicSolver.grade(puzzle), attempt)
            val accepted = if (config.targetClues == null) candidate.difficultyMatched else candidate.cluesMatched
            if (accepted) return GenerationOutcome.Success(candidate)

            val score = (if (candidate.difficultyMatched) 1000 else 0) +
                (if (candidate.cluesMatched) 500 else 0) -
                kotlin.math.abs(candidate.clues - (config.targetClues ?: candidate.clues))
            if (score > bestScore) { best = candidate; bestScore = score }
        }

        // No attempt fully satisfied the request; return the closest one. Callers report the mismatch.
        return best?.let { GenerationOutcome.Success(it) } ?: GenerationOutcome.Failed
    }

    private fun stopOutcome(reason: com.dazzle.puzzlev.engine.StopReason) = when (reason) {
        com.dazzle.puzzlev.engine.StopReason.TIMED_OUT -> GenerationOutcome.TimedOut
        com.dazzle.puzzlev.engine.StopReason.CANCELLED -> GenerationOutcome.Cancelled
    }

    /** Greedy removal in a seeded random order, keeping uniqueness and the technique ceiling. */
    private fun removeCells(
        solution: IntArray,
        config: GeneratorConfig,
        rng: Random,
        limits: SearchLimits
    ): IntArray? {
        val puzzle = solution.copyOf()
        val order = IntArray(CELLS) { it }
        for (a in CELLS - 1 downTo 1) {
            val b = rng.nextInt(a + 1)
            val t = order[a]; order[a] = order[b]; order[b] = t
        }
        var clues = CELLS
        val target = config.targetClues ?: config.difficulty.autoClues
        for (cell in order) {
            if (target != null && clues <= target) break
            if (limits.stopReason() != null) return null
            val v = puzzle[cell]
            puzzle[cell] = 0
            val keep = if (config.difficulty == Difficulty.HARD) {
                when (val c = SudokuSolver.countSolutions(puzzle, 2, limits)) {
                    is CountOutcome.Counted -> c.count == 1
                    else -> return null
                }
            } else {
                // Logic-solvable implies unique, so no search is needed here.
                LogicSolver.run(puzzle, config.difficulty.level).solved
            }
            if (keep) clues-- else puzzle[cell] = v
        }
        return puzzle
    }
}
