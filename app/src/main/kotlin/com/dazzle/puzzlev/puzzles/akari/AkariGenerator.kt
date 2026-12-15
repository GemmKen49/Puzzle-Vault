package com.dazzle.puzzlev.puzzles.akari

import com.dazzle.puzzlev.engine.SearchLimits
import com.dazzle.puzzlev.engine.StopReason
import com.dazzle.puzzlev.puzzles.sudoku.CountOutcome
import com.dazzle.puzzlev.puzzles.sudoku.Difficulty
import com.dazzle.puzzlev.puzzles.sudoku.PolicyKind
import com.dazzle.puzzlev.puzzles.sudoku.SolutionPolicy
import java.util.Random

/**
 * @property blackPercent share of cells that are black before numbers are placed.
 * @property cluePercent null = automatic; otherwise the share of black cells that keep their number (20..100).
 * @property difficulty only used when the policy is "exactly one".
 */
data class AkariConfig(
    val size: Int,
    val blackPercent: Int,
    val difficulty: Difficulty,
    val cluePercent: Int?,
    val seed: Long,
    val policy: SolutionPolicy = SolutionPolicy.ONE
) {
    init {
        require(size in SIZES) { "Unsupported board size $size" }
        require(blackPercent in MIN_BLACK..MAX_BLACK) { "Black cells must be $MIN_BLACK..$MAX_BLACK%" }
        require(cluePercent == null || cluePercent in MIN_CLUE_PERCENT..100)
    }

    companion object {
        val SIZES = listOf(5, 7, 10, 14)
        const val MIN_BLACK = 10
        const val MAX_BLACK = 40
        const val MIN_CLUE_PERCENT = 20
        /** Bigger boards need more black cells before a unique solution becomes likely. */
        fun defaultBlackPercent(size: Int) = when (size) { 5 -> 25; 7 -> 25; 10 -> 32; else -> 36 }
    }
}

class GeneratedAkari(
    val config: AkariConfig,
    val puzzle: AkariPuzzle,
    val solution: BooleanArray,
    val grade: Int?,
    val attempts: Int,
    val solutionCount: Int?,
    /** Number of numbered black cells before any were removed. */
    val allClues: Int
) {
    val clues: Int get() = puzzle.clueCells.size
    val blackCells: Int get() = puzzle.black.count { it }
    val difficultyMatched: Boolean get() = grade == null || grade == config.difficulty.level
    val cluesMatched: Boolean get() = config.cluePercent == null || clues == targetClues(config.cluePercent, allClues)

    companion object {
        fun targetClues(percent: Int, all: Int): Int = ((all * percent + 99) / 100).coerceIn(1, all.coerceAtLeast(1))
    }
}

sealed interface AkariOutcome {
    data class Success(val puzzle: GeneratedAkari) : AkariOutcome
    data object TimedOut : AkariOutcome
    data object Cancelled : AkariOutcome
    /** No attempt produced a puzzle meeting the solution-count policy (e.g. black cells too sparse for a unique solution). */
    data object NotFound : AkariOutcome
    data object Failed : AkariOutcome
}

/** Seeded Akari generator; a pure function of (VERSION, config). Wall-clock time can abort a run but never changes its result. */
object AkariGenerator {
    const val VERSION = 1
    private const val MAX_ATTEMPTS_UNIQUE = 40
    private const val MAX_ATTEMPTS_OTHER = 80

    fun generate(config: AkariConfig, limits: SearchLimits = SearchLimits()): AkariOutcome {
        val rng = Random(config.seed)
        val policy = config.policy
        val maxAttempts = if (policy.kind == PolicyKind.ONE) MAX_ATTEMPTS_UNIQUE else MAX_ATTEMPTS_OTHER
        var best: GeneratedAkari? = null
        var bestScore = Int.MIN_VALUE

        for (attempt in 1..maxAttempts) {
            limits.stopReason()?.let { return stop(it) }
            val n = config.size
            val chars = CharArray(n * n) { if (rng.nextInt(100) < config.blackPercent) '#' else '.' }
            val bare = AkariPuzzle(n, String(chars))
            if (bare.whiteCells.size < n * n / 2) continue

            val bulbs = randomLighting(bare, rng)
            // number every black cell from the lighting, so the lighting is a solution of the puzzle
            val full = AkariPuzzle(n, String(CharArray(n * n) { i ->
                if (!bare.black[i]) '.' else '0' + bare.adjacent[i].count { bulbs[it] }
            }))
            val allClues = full.clueCells.size
            if (allClues == 0) continue

            // the fully numbered puzzle must already satisfy the policy's upper bound
            if (policy.kind != PolicyKind.ANY) {
                when (val c = AkariSolver.countSolutions(full, limit = policy.upper + 1, limits = limits)) {
                    is CountOutcome.Counted -> if (c.capped) continue
                    CountOutcome.TimedOut -> return AkariOutcome.TimedOut
                    CountOutcome.Cancelled -> return AkariOutcome.Cancelled
                }
            }

            val puzzle = removeClues(full, allClues, config, rng, limits)
                ?: return limits.stopReason()?.let { stop(it) } ?: AkariOutcome.Cancelled

            var count: Int? = null
            if (policy.kind != PolicyKind.ANY) {
                when (val c = AkariSolver.countSolutions(puzzle, limit = policy.upper + 1, limits = limits)) {
                    is CountOutcome.Counted -> {
                        if (c.capped || !policy.accepts(c.count)) continue
                        count = c.count
                    }
                    CountOutcome.TimedOut -> return AkariOutcome.TimedOut
                    CountOutcome.Cancelled -> return AkariOutcome.Cancelled
                }
            }
            val grade = if (policy.kind == PolicyKind.ONE) AkariLogic.grade(puzzle) else null
            val candidate = GeneratedAkari(config, puzzle, bulbs, grade, attempt, count, allClues)
            val accepted = if (policy.kind == PolicyKind.ONE && config.cluePercent == null) candidate.difficultyMatched else candidate.cluesMatched
            if (accepted) return AkariOutcome.Success(candidate)
            val score = (if (candidate.difficultyMatched) 1000 else 0) + (if (candidate.cluesMatched) 500 else 0)
            if (score > bestScore) { best = candidate; bestScore = score }
        }
        return best?.let { AkariOutcome.Success(it) } ?: AkariOutcome.NotFound
    }

    private fun stop(r: StopReason) = if (r == StopReason.TIMED_OUT) AkariOutcome.TimedOut else AkariOutcome.Cancelled

    /** A random valid lighting: bulbs are only ever placed on unlit cells, so none sees another, and every cell ends up lit. */
    private fun randomLighting(p: AkariPuzzle, rng: Random): BooleanArray {
        val bulbs = BooleanArray(p.cells)
        val lit = BooleanArray(p.cells)
        val order = p.whiteCells.copyOf()
        for (a in order.size - 1 downTo 1) {
            val b = rng.nextInt(a + 1)
            val t = order[a]; order[a] = order[b]; order[b] = t
        }
        for (c in order) {
            if (lit[c]) continue
            val cands = ArrayList<Int>()
            cands += c
            for (v in p.visible[c]) if (!lit[v]) cands += v
            val x = cands[rng.nextInt(cands.size)]
            bulbs[x] = true
            lit[x] = true
            for (v in p.visible[x]) lit[v] = true
        }
        return bulbs
    }

    private fun removeClues(full: AkariPuzzle, allClues: Int, config: AkariConfig, rng: Random, limits: SearchLimits): AkariPuzzle? {
        val policy = config.policy
        val order = full.clueCells.copyOf()
        for (a in order.size - 1 downTo 1) {
            val b = rng.nextInt(a + 1)
            val t = order[a]; order[a] = order[b]; order[b] = t
        }
        val target: Int? = when {
            config.cluePercent != null -> GeneratedAkari.targetClues(config.cluePercent, allClues)
            policy.kind == PolicyKind.ONE && config.difficulty == Difficulty.EASY -> GeneratedAkari.targetClues(70, allClues)
            policy.kind == PolicyKind.ANY -> GeneratedAkari.targetClues(50, allClues)
            else -> null
        }
        var puzzle = full
        var clues = allClues
        for (cell in order) {
            if (target != null && clues <= target) break
            if (limits.stopReason() != null) return null
            val trial = puzzle.withClue(cell, -1)
            val keep = when (policy.kind) {
                PolicyKind.ANY -> true
                PolicyKind.ONE ->
                    if (config.difficulty == Difficulty.HARD) {
                        if (AkariLogic.solvesWithin(trial, 3)) true
                        else when (val c = AkariSolver.countSolutions(trial, limit = 2, limits = limits)) {
                            is CountOutcome.Counted -> c.count == 1
                            else -> return null
                        }
                    } else {
                        AkariLogic.solvesWithin(trial, config.difficulty.level) // logic-solvable implies unique
                    }
                else -> when (val c = AkariSolver.countSolutions(trial, limit = policy.upper + 1, limits = limits)) {
                    is CountOutcome.Counted -> !c.capped
                    else -> return null
                }
            }
            if (keep) { puzzle = trial; clues-- }
        }
        return puzzle
    }
}
