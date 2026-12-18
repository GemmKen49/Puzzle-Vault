package com.dazzle.puzzlev.puzzles.akari

import com.dazzle.puzzlev.engine.SearchLimits
import com.dazzle.puzzlev.engine.SolveResult
import com.dazzle.puzzlev.engine.StopReason
import com.dazzle.puzzlev.puzzles.sudoku.CountOutcome
import com.dazzle.puzzlev.puzzles.sudoku.HintKind
import com.dazzle.puzzlev.puzzles.sudoku.HintOutcome
import com.dazzle.puzzlev.puzzles.sudoku.PossibilityAnalyzer.Completion

/** In-memory verified solutions of one Akari puzzle (session only). A solution containing all of the player's bulbs proves they are completable. */
class AkariSolutionCache(private val p: AkariPuzzle, private val capacity: Int = 64) {
    private val solutions = ArrayList<IntArray>()

    @get:Synchronized @set:Synchronized
    var startCount: CountOutcome.Counted? = null

    @get:Synchronized
    val size: Int get() = solutions.size

    @Synchronized
    fun add(solution: IntArray): Boolean {
        if (solution.size != p.cells || !AkariRules.isSolved(p, AkariSolver.bulbsOf(p, solution))) return false
        if (solutions.any { it.contentEquals(solution) }) return false
        if (solutions.size >= capacity) solutions.removeAt(0)
        solutions.add(solution.copyOf())
        return true
    }

    @Synchronized
    fun addAll(list: List<IntArray>) { list.forEach { add(it) } }

    private fun contains(sol: IntArray, bulbs: BooleanArray) = p.whiteCells.all { !bulbs[it] || sol[it] == 1 }

    @Synchronized
    fun findCompatible(bulbs: BooleanArray): IntArray? = solutions.firstOrNull { contains(it, bulbs) }?.copyOf()

    @Synchronized
    fun compatible(bulbs: BooleanArray): List<IntArray> = solutions.filter { contains(it, bulbs) }.map { it.copyOf() }
}

/**
 * Possibility-aware analysis of the player's bulbs (dots are only notes and are ignored).
 * Same proof rules as for Sudoku: a contradiction needs a completed search or a broken rule; a stopped search is "unknown".
 */
object AkariAnalyzer {
    const val ENUMERATION_CAP = 64

    fun completion(p: AkariPuzzle, bulbs: BooleanArray, cache: AkariSolutionCache?, limits: SearchLimits, maxCount: Int = ENUMERATION_CAP): Completion {
        val broken = AkariRules.violations(p, bulbs)
        if (broken.isNotEmpty()) return Completion.Contradiction(byRules = true, conflictingCells = broken)
        val e = AkariSolver.enumerate(p, AkariSolver.initialState(p, bulbs), maxCount, limits)
        cache?.addAll(e.solutions)
        return when {
            e.solutions.isNotEmpty() -> Completion.Compatible(e.solutions.size, exact = e.complete)
            e.complete -> Completion.Contradiction(byRules = false)
            else -> if (cache?.findCompatible(bulbs) != null) Completion.Compatible(1, exact = false)
                    else Completion.Unknown(e.stop ?: StopReason.TIMED_OUT)
        }
    }

    /** For each cell the player has not put a bulb on: what is seen in valid solutions, and what is proven impossible. */
    class Possibilities(
        val p: AkariPuzzle,
        val bulbs: BooleanArray,
        val canBulb: BooleanArray,
        val canNone: BooleanArray,
        val bulbImpossible: BooleanArray,
        val noneImpossible: BooleanArray,
        val complete: Boolean,
        val stop: StopReason?
    ) {
        /** 1 = a bulb belongs here in every valid solution, 2 = no bulb does, null = not (yet) proven forced. */
        fun forcedValue(cell: Int): Int? {
            if (p.black[cell] || bulbs[cell]) return null
            return when {
                canBulb[cell] && noneImpossible[cell] -> 1
                canNone[cell] && bulbImpossible[cell] -> 2
                else -> null
            }
        }
        fun forcedCells(): List<Int> = p.whiteCells.filter { forcedValue(it) != null }
    }

    sealed interface Analysis {
        data class Found(val possibilities: Possibilities) : Analysis
        data class Contradiction(val byRules: Boolean, val cells: Set<Int>) : Analysis
        data class Unknown(val reason: StopReason) : Analysis
    }

    fun analyze(
        p: AkariPuzzle,
        bulbs: BooleanArray,
        cache: AkariSolutionCache?,
        limits: SearchLimits,
        onlyCells: Set<Int>? = null,
        enumerationCap: Int = ENUMERATION_CAP
    ): Analysis {
        val broken = AkariRules.violations(p, bulbs)
        if (broken.isNotEmpty()) return Analysis.Contradiction(true, broken)

        val n = p.cells
        val canBulb = BooleanArray(n); val canNone = BooleanArray(n)
        val bulbImpossible = BooleanArray(n); val noneImpossible = BooleanArray(n)
        fun learn(sol: IntArray) {
            for (c in p.whiteCells) if (!bulbs[c]) { if (sol[c] == 1) canBulb[c] = true else canNone[c] = true }
        }
        cache?.compatible(bulbs)?.forEach { learn(it) }

        val initial = AkariSolver.initialState(p, bulbs)
        val e = AkariSolver.enumerate(p, initial, enumerationCap, limits)
        cache?.addAll(e.solutions)
        e.solutions.forEach { learn(it) }

        if (e.solutions.isEmpty()) {
            return when {
                e.complete -> Analysis.Contradiction(false, emptySet())
                !p.whiteCells.any { canBulb[it] || canNone[it] } -> Analysis.Unknown(e.stop ?: StopReason.TIMED_OUT)
                else -> Analysis.Found(Possibilities(p, bulbs, canBulb, canNone, bulbImpossible, noneImpossible, false, e.stop))
            }
        }
        if (e.complete) {
            for (c in p.whiteCells) if (!bulbs[c]) { bulbImpossible[c] = !canBulb[c]; noneImpossible[c] = !canNone[c] }
            return Analysis.Found(Possibilities(p, bulbs, canBulb, canNone, bulbImpossible, noneImpossible, true, null))
        }

        var stop: StopReason? = null
        var complete = true
        val targets = p.whiteCells.filter { !bulbs[it] && (onlyCells == null || it in onlyCells) }
        outer@ for (c in targets) {
            for (v in 1..2) {
                val seen = if (v == 1) canBulb[c] else canNone[c]
                val proven = if (v == 1) bulbImpossible[c] else noneImpossible[c]
                if (seen || proven) continue
                val reason = limits.stopReason()
                if (reason != null) { stop = reason; complete = false; break@outer }
                val trial = initial.copyOf(); trial[c] = v
                when (val r = AkariSolver.solve(p, trial, limits)) {
                    is SolveResult.Solved -> { learn(r.solution); cache?.add(r.solution) }
                    SolveResult.NoSolutionProven -> if (v == 1) bulbImpossible[c] = true else noneImpossible[c] = true
                    SolveResult.TimedOut -> { stop = StopReason.TIMED_OUT; complete = false; break@outer }
                    SolveResult.Cancelled -> { stop = StopReason.CANCELLED; complete = false; break@outer }
                    else -> { stop = StopReason.TIMED_OUT; complete = false; break@outer }
                }
            }
        }
        return Analysis.Found(Possibilities(p, bulbs, canBulb, canNone, bulbImpossible, noneImpossible, complete, stop))
    }
}

class AkariHintRequest(
    val kind: HintKind,
    val puzzle: AkariPuzzle,
    /** The player's bulbs. */
    val bulbs: BooleanArray,
    /** The player's "no bulb" dots (notes). */
    val dots: BooleanArray,
    val cache: AkariSolutionCache,
    val budgetSeconds: Int
)

/** Player-facing Akari hints. Reveal uses digit 1 = bulb, 2 = dot. */
object AkariHintEngine {
    const val COUNT_CAP = 500

    const val ALREADY_COMPLETE = "The puzzle is already complete and correct. Press Check to finish it."

    fun run(req: AkariHintRequest, limits: SearchLimits): HintOutcome {
        // A finished, correct board has nothing left to hint at; say so instead of "no safe cells".
        if (req.kind != HintKind.COUNT && AkariRules.isSolved(req.puzzle, req.bulbs)) {
            return HintOutcome.Message(ALREADY_COMPLETE, countsAsHint = false)
        }
        return when (req.kind) {
            HintKind.PROGRESS -> progress(req, limits)
            HintKind.FORCED_CELL -> forcedCell(req, limits)
            HintKind.REVEAL -> reveal(req, limits)
            HintKind.TECHNIQUE -> technique(req, limits)
            HintKind.COUNT -> countStart(req, limits)
        }
    }

    // ---- wrong bulbs ----

    private sealed interface WrongScan {
        data object Fine : WrongScan
        data class Definite(val cells: List<Int>) : WrongScan
        data class Combination(val core: Set<Int>, val minimal: Boolean) : WrongScan
        data class Unknown(val reason: StopReason) : WrongScan
    }

    /**
     * A bulb is *provably wrong* when the puzzle with only that bulb placed has no solution, whatever else the player
     * placed. A bulb that belongs to any valid solution is never called wrong.
     */
    private fun scanWrong(req: AkariHintRequest, limits: SearchLimits): WrongScan {
        val p = req.puzzle
        when (val c = AkariAnalyzer.completion(p, req.bulbs, req.cache, limits)) {
            is Completion.Compatible -> return WrongScan.Fine
            is Completion.Unknown -> return WrongScan.Unknown(c.reason)
            is Completion.Contradiction -> Unit
        }
        val entries = p.whiteCells.filter { req.bulbs[it] }
        val definite = ArrayList<Int>()
        var stop: StopReason? = null
        for (e in entries) {
            limits.stopReason()?.let { stop = it }
            if (stop != null) break
            val alone = BooleanArray(p.cells).also { it[e] = true }
            if (req.cache.findCompatible(alone) != null) continue
            when (val r = AkariSolver.solve(p, AkariSolver.initialState(p, alone), limits)) {
                is SolveResult.Solved -> req.cache.add(r.solution)
                SolveResult.NoSolutionProven -> definite += e
                SolveResult.TimedOut -> stop = StopReason.TIMED_OUT
                SolveResult.Cancelled -> stop = StopReason.CANCELLED
                else -> stop = StopReason.TIMED_OUT
            }
        }
        if (definite.isNotEmpty()) return WrongScan.Definite(definite)
        stop?.let { return WrongScan.Unknown(it) }

        var core = entries.toMutableList()
        var minimal = true
        for (e in entries) {
            if (limits.stopReason() != null) { minimal = false; break }
            val without = core - e
            val trial = BooleanArray(p.cells).also { b -> without.forEach { b[it] = true } }
            when (AkariAnalyzer.completion(p, trial, req.cache, limits)) {
                is Completion.Contradiction -> core = without.toMutableList()
                is Completion.Compatible -> Unit
                is Completion.Unknown -> { minimal = false; break }
            }
        }
        return WrongScan.Combination(core.toSet(), minimal)
    }

    private fun wrongCell(req: AkariHintRequest, scan: WrongScan): HintOutcome = when (scan) {
        WrongScan.Fine -> HintOutcome.Message("Nothing is provably wrong: every bulb fits at least one valid solution.")
        is WrongScan.Definite -> HintOutcome.Message(
            (if (scan.cells.size == 1) "This bulb cannot be right" else "${scan.cells.size} bulbs cannot be right") +
                ": no valid solution has a bulb ${if (scan.cells.size == 1) "there" else "in those cells"} (highlighted).",
            cells = scan.cells.toSet()
        )
        is WrongScan.Combination -> HintOutcome.Message(
            "No single bulb is wrong on its own, but these ${scan.core.size} cannot all be right together (highlighted)" +
                (if (scan.minimal) "." else "; the set may include more than strictly necessary."),
            cells = scan.core
        )
        is WrongScan.Unknown -> unknown(scan.reason, req.budgetSeconds)
    }

    private fun fixWrong(req: AkariHintRequest, scan: WrongScan): HintOutcome = when (scan) {
        WrongScan.Fine -> HintOutcome.Message("Nothing to fix: every bulb fits at least one valid solution.", countsAsHint = false)
        is WrongScan.Combination -> HintOutcome.Message(
            "No single bulb is provably wrong, so I cannot pick one to remove. They only conflict together (highlighted).",
            cells = scan.core, countsAsHint = false
        )
        is WrongScan.Unknown -> unknown(scan.reason, req.budgetSeconds)
        // a bulb that no solution has means "no bulb" is the right state there, so the fix is always determined
        is WrongScan.Definite -> HintOutcome.Replace(
            scan.cells.first(), 2,
            "The bulb at ${req.puzzle.cellName(scan.cells.first())} was wrong: no valid solution has one there. I removed it and marked a dot."
        )
    }

    private fun progress(req: AkariHintRequest, limits: SearchLimits): HintOutcome =
        when (val c = AkariAnalyzer.completion(req.puzzle, req.bulbs, req.cache, limits)) {
            is Completion.Compatible -> HintOutcome.Message(
                when {
                    c.exact && c.count == 1 -> "Your bulbs are consistent: exactly one way to finish the puzzle remains."
                    c.exact -> "Your bulbs are consistent: ${c.count} different solutions remain."
                    else -> "Your bulbs are consistent: at least ${c.count} solutions remain."
                }
            )
            is Completion.Contradiction -> contradiction(c.byRules, c.conflictingCells)
            is Completion.Unknown -> unknown(c.reason, req.budgetSeconds)
        }

    private fun forcedCell(req: AkariHintRequest, limits: SearchLimits): HintOutcome {
        when (val scan = scanWrong(req, limits)) {
            is WrongScan.Definite, is WrongScan.Combination -> return wrongCell(req, scan)
            is WrongScan.Unknown -> return unknown(scan.reason, req.budgetSeconds)
            WrongScan.Fine -> Unit
        }
        return forcedCorrectCell(req, limits)
    }

    private fun forcedCorrectCell(req: AkariHintRequest, limits: SearchLimits): HintOutcome =
        when (val a = AkariAnalyzer.analyze(req.puzzle, req.bulbs, req.cache, limits)) {
            is AkariAnalyzer.Analysis.Contradiction -> contradiction(a.byRules, a.cells)
            is AkariAnalyzer.Analysis.Unknown -> unknown(a.reason, req.budgetSeconds)
            is AkariAnalyzer.Analysis.Found -> {
                val forced = a.possibilities.forcedCells()
                when {
                    forced.isNotEmpty() -> {
                        val cell = chooseForced(req, a.possibilities, forced)
                        HintOutcome.Message(
                            "Look at ${req.puzzle.cellName(cell)}: it is the same in every valid solution (either always a bulb or never one).",
                            cells = setOf(cell)
                        )
                    }
                    a.possibilities.complete -> HintOutcome.Message(
                        "No cell is forced yet: every undecided cell can still go either way in some valid solution.",
                        countsAsHint = false
                    )
                    else -> unknown(a.possibilities.stop ?: StopReason.TIMED_OUT, req.budgetSeconds)
                }
            }
        }

    private fun reveal(req: AkariHintRequest, limits: SearchLimits): HintOutcome {
        when (val scan = scanWrong(req, limits)) {
            is WrongScan.Definite, is WrongScan.Combination -> return fixWrong(req, scan)
            is WrongScan.Unknown -> return unknown(scan.reason, req.budgetSeconds)
            WrongScan.Fine -> Unit
        }
        return revealCorrect(req, limits)
    }

    private fun revealCorrect(req: AkariHintRequest, limits: SearchLimits): HintOutcome =
        when (val a = AkariAnalyzer.analyze(req.puzzle, req.bulbs, req.cache, limits)) {
            is AkariAnalyzer.Analysis.Contradiction -> contradiction(a.byRules, a.cells)
            is AkariAnalyzer.Analysis.Unknown -> unknown(a.reason, req.budgetSeconds)
            is AkariAnalyzer.Analysis.Found -> {
                val p = a.possibilities
                // something to reveal: a forced bulb not placed yet, else a forced "no bulb" not dotted yet
                val forced = p.forcedCells().filter { p.forcedValue(it) == 1 || !req.dots[it] }
                if (forced.isNotEmpty()) {
                    val cell = chooseForced(req, p, forced)
                    val v = p.forcedValue(cell)!!
                    HintOutcome.Reveal(
                        cell, v,
                        if (v == 1) "Revealed ${req.puzzle.cellName(cell)}: a bulb belongs here in every valid solution."
                        else "Revealed ${req.puzzle.cellName(cell)}: no valid solution has a bulb here (marked with a dot)."
                    )
                } else if (p.complete) {
                    HintOutcome.Message("No cell is forced yet, so there is nothing safe to reveal.", countsAsHint = false)
                } else unknown(p.stop ?: StopReason.TIMED_OUT, req.budgetSeconds)
            }
        }

    private fun technique(req: AkariHintRequest, limits: SearchLimits): HintOutcome {
        val pz = req.puzzle
        when (val c = AkariAnalyzer.completion(pz, req.bulbs, req.cache, limits, maxCount = 2)) {
            is Completion.Contradiction -> return contradiction(c.byRules, c.conflictingCells)
            is Completion.Unknown -> return unknown(c.reason, req.budgetSeconds)
            is Completion.Compatible -> Unit
        }
        val step = AkariLogic.nextBulbStep(pz, req.bulbs, 2) ?: return HintOutcome.Message(
            "No basic technique applies right now. Try the forced-cell hint instead, which searches rather than reasons step by step.",
            countsAsHint = false
        )
        val cells = HashSet<Int>().apply { add(step.cell); if (step.reason >= 0) add(step.reason) }
        val text = when (step.technique) {
            AkariTechnique.ONLY_LIGHT_SOURCE ->
                "Only light source: a bulb goes at ${pz.cellName(step.cell)}. It is the only cell left that can light ${pz.cellName(step.reason)}; " +
                    "every other cell that could light it is ruled out by a number or by another bulb's line of sight."
            AkariTechnique.CLUE_NEEDS_ALL ->
                "Number needs every free neighbour: a bulb goes at ${pz.cellName(step.cell)}. The ${pz.clue[step.reason]} at ${pz.cellName(step.reason)} " +
                    "needs ${pz.clue[step.reason]} more bulb(s) and that many neighbours are still free."
            else ->
                "Contradiction test: a bulb goes at ${pz.cellName(step.cell)}. Assuming there is no bulb there leads to a cell that can never be lit " +
                    "or a number that can never be reached."
        }
        return HintOutcome.Message(text, cells = cells)
    }

    private fun countStart(req: AkariHintRequest, limits: SearchLimits): HintOutcome {
        val c = req.cache.startCount ?: when (val r = AkariSolver.countSolutions(req.puzzle, AkariSolver.initialState(req.puzzle), COUNT_CAP, limits)) {
            is CountOutcome.Counted -> r.also { req.cache.startCount = it }
            CountOutcome.TimedOut -> return unknown(StopReason.TIMED_OUT, req.budgetSeconds)
            CountOutcome.Cancelled -> return unknown(StopReason.CANCELLED, req.budgetSeconds)
        }
        val text = when {
            c.capped -> "The starting puzzle has at least ${c.count} solutions (I stopped counting there)."
            c.count == 0 -> "The starting puzzle has no solution."
            c.count == 1 -> "The starting puzzle has exactly one solution (verified by a complete search)."
            else -> "The starting puzzle has exactly ${c.count} solutions (verified by a complete search)."
        }
        return HintOutcome.Message(text, countsAsHint = false)
    }

    private fun chooseForced(req: AkariHintRequest, p: AkariAnalyzer.Possibilities, forced: List<Int>): Int {
        AkariLogic.nextBulbStep(req.puzzle, req.bulbs, 2)?.cell?.takeIf { it in forced }?.let { return it }
        return forced.firstOrNull { p.forcedValue(it) == 1 } ?: forced.first()
    }

    private fun contradiction(byRules: Boolean, cells: Set<Int>): HintOutcome.Message =
        if (byRules) HintOutcome.Message(
            "Some bulbs break a rule (highlighted): they light each other, or a number has too many bulbs. Fix those first.", cells = cells
        ) else HintOutcome.Message(
            "Contradiction: no valid solution contains your current bulbs, so at least one of them is wrong."
        )

    private fun unknown(reason: StopReason, budgetSeconds: Int): HintOutcome.Message = when (reason) {
        StopReason.CANCELLED -> HintOutcome.Message("Cancelled.", countsAsHint = false)
        StopReason.TIMED_OUT -> HintOutcome.Message(
            "I couldn't decide within $budgetSeconds s. That proves nothing either way. Raise the time limit in Settings to try again.",
            countsAsHint = false
        )
    }
}
