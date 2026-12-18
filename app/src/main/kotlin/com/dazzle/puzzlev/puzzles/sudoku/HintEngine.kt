package com.dazzle.puzzlev.puzzles.sudoku

import com.dazzle.puzzlev.engine.SearchLimits
import com.dazzle.puzzlev.engine.SolveResult
import com.dazzle.puzzlev.engine.StopReason

/**
 * FORCED_CELL highlights a cell: normally one whose value is forced (a correct cell to fill next), but if any entry is
 * provably wrong it highlights the wrong entries instead. REVEAL fills in the forced value of a cell, or, if an entry is
 * provably wrong, replaces that entry with the right value (or removes it when the right value is not forced).
 */
enum class HintKind { PROGRESS, FORCED_CELL, REVEAL, TECHNIQUE, COUNT }

sealed interface HintOutcome {
    /**
     * A message to show. [cells] are highlighted, [select] (if any) becomes the selected cell.
     * [countsAsHint] is false for non-answers (timeouts, cancellations, "nothing applies") and for puzzle analysis.
     */
    data class Message(
        val text: String,
        val cells: Set<Int> = emptySet(),
        val select: Int? = null,
        val countsAsHint: Boolean = true
    ) : HintOutcome

    /** [digit] is forced in [cell]; the caller writes it into the grid. */
    data class Reveal(val cell: Int, val digit: Int, val text: String) : HintOutcome

    /**
     * A wrong entry in [cell] is replaced by [digit]; digit 0 means "just remove it" (the right value is not forced).
     * For Akari: the bulb is removed and, if [digit] is 2, a "no bulb" dot is left.
     */
    data class Replace(val cell: Int, val digit: Int, val text: String) : HintOutcome
}

class HintRequest(
    val kind: HintKind,
    val layout: SudokuLayout,
    /** Display symbols for digits 1..size. */
    val symbols: String,
    /** Current grid: givens plus the player's entries. */
    val grid: IntArray,
    /** The starting puzzle (givens only). */
    val start: IntArray,
    val selected: Int?,
    val cache: SolutionCache,
    val budgetSeconds: Int
)

/**
 * Turns the possibility analysis into player-facing hints. Every statement is backed by a
 * completed search, a rule check or a cached verified solution; when the budget runs out the
 * answer says so instead of guessing.
 */
object HintEngine {

    const val ALREADY_COMPLETE = "The puzzle is already complete and correct. Press Check to finish it."

    fun run(req: HintRequest, limits: SearchLimits): HintOutcome {
        // A finished, correct grid has nothing left to hint at; say so instead of "no safe cells".
        if (req.kind != HintKind.COUNT && SudokuRules.isSolved(req.layout, req.grid)) {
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

    // ---- wrong entries ----

    private sealed interface WrongScan {
        /** Every entry fits at least one valid solution (and so do they all together). */
        data object Fine : WrongScan
        /** Entries that appear in no valid solution at all. */
        data class Definite(val cells: List<Int>) : WrongScan
        /** Each entry fits some solution alone, but these cannot all hold together. */
        data class Combination(val core: Set<Int>, val minimal: Boolean) : WrongScan
        data class Unknown(val reason: StopReason) : WrongScan
    }

    private fun entriesOf(req: HintRequest): List<Int> = req.grid.indices.filter { req.grid[it] != 0 && req.start[it] == 0 }

    /**
     * An entry is *provably wrong* when the puzzle's own numbers plus that single entry have no solution,
     * whatever else the player has entered. Nothing is compared with one arbitrary solution, so in a puzzle with
     * several solutions an entry that belongs to any of them is never called wrong.
     */
    private fun scanWrong(req: HintRequest, limits: SearchLimits): WrongScan {
        val layout = req.layout
        when (val c = PossibilityAnalyzer.completion(layout, req.grid, req.cache, limits)) {
            is PossibilityAnalyzer.Completion.Compatible -> return WrongScan.Fine
            is PossibilityAnalyzer.Completion.Unknown -> return WrongScan.Unknown(c.reason)
            is PossibilityAnalyzer.Completion.Contradiction -> Unit
        }
        val entries = entriesOf(req)
        val definite = ArrayList<Int>()
        var stop: StopReason? = null
        for (e in entries) {
            limits.stopReason()?.let { stop = it }
            if (stop != null) break
            val trial = req.start.copyOf()
            trial[e] = req.grid[e]
            if (req.cache.findCompatible(trial) != null) continue
            when (val r = SudokuSolver.solve(layout, trial, null, limits)) {
                is SolveResult.Solved -> req.cache.add(r.solution)
                SolveResult.NoSolutionProven -> definite += e
                SolveResult.TimedOut -> stop = StopReason.TIMED_OUT
                SolveResult.Cancelled -> stop = StopReason.CANCELLED
                else -> stop = StopReason.TIMED_OUT
            }
        }
        // anything proven wrong before a stop is still true; report it
        if (definite.isNotEmpty()) return WrongScan.Definite(definite)
        stop?.let { return WrongScan.Unknown(it) }

        // no entry is wrong alone: shrink the set of entries to a core that is still contradictory
        var core = entries.toMutableList()
        var minimal = true
        for (e in entries) {
            if (limits.stopReason() != null) { minimal = false; break }
            val without = core - e
            val trial = req.start.copyOf()
            for (x in without) trial[x] = req.grid[x]
            when (PossibilityAnalyzer.completion(layout, trial, req.cache, limits)) {
                is PossibilityAnalyzer.Completion.Contradiction -> core = without.toMutableList()
                is PossibilityAnalyzer.Completion.Compatible -> Unit
                is PossibilityAnalyzer.Completion.Unknown -> { minimal = false; break }
            }
        }
        return WrongScan.Combination(core.toSet(), minimal)
    }

    private fun wrongCell(req: HintRequest, limits: SearchLimits, scan: WrongScan): HintOutcome = when (scan) {
        WrongScan.Fine -> HintOutcome.Message("Nothing is provably wrong: every entry fits at least one valid solution.")
        is WrongScan.Definite -> HintOutcome.Message(
            (if (scan.cells.size == 1) "This entry cannot be right" else "${scan.cells.size} entries cannot be right") +
                ": no valid solution has ${if (scan.cells.size == 1) "it" else "them"} (highlighted).",
            cells = scan.cells.toSet(), select = scan.cells.first()
        )
        is WrongScan.Combination -> HintOutcome.Message(
            "No single entry is wrong on its own, but these ${scan.core.size} cannot all be right together (highlighted)" +
                (if (scan.minimal) "." else "; the set may include more than strictly necessary."),
            cells = scan.core
        )
        is WrongScan.Unknown -> unknown(scan.reason, req.budgetSeconds)
    }

    private fun fixWrong(req: HintRequest, limits: SearchLimits, scan: WrongScan): HintOutcome {
        val layout = req.layout
        return when (scan) {
            WrongScan.Fine -> HintOutcome.Message("Nothing to fix: every entry fits at least one valid solution.", countsAsHint = false)
            is WrongScan.Combination -> HintOutcome.Message(
                "No single entry is provably wrong, so I cannot pick one to replace. They only conflict together (highlighted).",
                cells = scan.core, countsAsHint = false
            )
            is WrongScan.Unknown -> unknown(scan.reason, req.budgetSeconds)
            is WrongScan.Definite -> {
                val target = req.selected?.takeIf { it in scan.cells } ?: scan.cells.first()
                val name = layout.cellName(target).replaceFirstChar { it.uppercase() }
                // the right value is judged from the puzzle's own numbers, so other wrong entries cannot mislead it
                val a = PossibilityAnalyzer.analyze(layout, req.start, req.cache, limits, onlyCells = setOf(target))
                val found = (a as? PossibilityAnalyzer.Analysis.Found)?.possibilities
                val forced = found?.forcedValue(target)
                when {
                    forced != null -> HintOutcome.Replace(
                        target, forced, "$name was wrong. Replaced it: ${sym(req, forced)} is the value in every valid solution."
                    )
                    found != null && found.complete -> HintOutcome.Replace(
                        target, 0,
                        "$name was wrong, so I removed it. Valid solutions use " +
                            found.possibleDigits(target).joinToString(", ") { sym(req, it) } +
                            " there; the value is not forced, so nothing was filled in."
                    )
                    else -> HintOutcome.Replace(target, 0, "$name was wrong, so I removed it.")
                }
            }
        }
    }

    // ---- hint kinds ----

    private fun progress(req: HintRequest, limits: SearchLimits): HintOutcome =
        when (val c = PossibilityAnalyzer.completion(req.layout, req.grid, req.cache, limits)) {
            is PossibilityAnalyzer.Completion.Compatible -> HintOutcome.Message(
                when {
                    c.exact && c.count == 1 -> "Your entries are consistent: exactly one way to complete the puzzle remains."
                    c.exact -> "Your entries are consistent: ${c.count} different completions remain."
                    else -> "Your entries are consistent: at least ${c.count} completions remain."
                }
            )
            is PossibilityAnalyzer.Completion.Contradiction -> contradiction(c.byRules, c.conflictingCells)
            is PossibilityAnalyzer.Completion.Unknown -> unknown(c.reason, req.budgetSeconds)
        }

    private fun forcedCell(req: HintRequest, limits: SearchLimits): HintOutcome {
        // Wrong entries come first: if something is provably wrong, that is what to look at.
        when (val scan = scanWrong(req, limits)) {
            is WrongScan.Definite, is WrongScan.Combination -> return wrongCell(req, limits, scan)
            is WrongScan.Unknown -> return unknown(scan.reason, req.budgetSeconds)
            WrongScan.Fine -> Unit
        }
        val a = PossibilityAnalyzer.analyze(req.layout, req.grid, req.cache, limits)
        return when (a) {
            is PossibilityAnalyzer.Analysis.Contradiction -> contradiction(a.byRules, a.conflictingCells)
            is PossibilityAnalyzer.Analysis.Unknown -> unknown(a.reason, req.budgetSeconds)
            is PossibilityAnalyzer.Analysis.Found -> {
                val p = a.possibilities
                val forced = p.forcedCells()
                when {
                    forced.isNotEmpty() -> {
                        val cell = chooseForced(req.layout, req.grid, forced)
                        HintOutcome.Message(
                            "Look at ${req.layout.cellName(cell)}: only one number fits there in every valid completion.",
                            cells = setOf(cell), select = cell
                        )
                    }
                    p.complete -> HintOutcome.Message(
                        "No cell is forced yet: every empty cell can still take two or more values in some valid completion.",
                        countsAsHint = false
                    )
                    else -> unknown(p.stop ?: StopReason.TIMED_OUT, req.budgetSeconds)
                }
            }
        }
    }

    private fun reveal(req: HintRequest, limits: SearchLimits): HintOutcome {
        when (val scan = scanWrong(req, limits)) {
            is WrongScan.Definite, is WrongScan.Combination -> return fixWrong(req, limits, scan)
            is WrongScan.Unknown -> return unknown(scan.reason, req.budgetSeconds)
            WrongScan.Fine -> Unit
        }
        val layout = req.layout
        val sel = req.selected?.takeIf { it in req.grid.indices && req.grid[it] == 0 }
        val a = PossibilityAnalyzer.analyze(layout, req.grid, req.cache, limits, onlyCells = sel?.let { setOf(it) })
        return when (a) {
            is PossibilityAnalyzer.Analysis.Contradiction -> contradiction(a.byRules, a.conflictingCells)
            is PossibilityAnalyzer.Analysis.Unknown -> unknown(a.reason, req.budgetSeconds)
            is PossibilityAnalyzer.Analysis.Found -> {
                val p = a.possibilities
                if (sel != null) {
                    val v = p.forcedValue(sel)
                    when {
                        v != null -> HintOutcome.Reveal(
                            sel, v, "Revealed ${layout.cellName(sel)}: it is ${sym(req, v)} in every valid completion."
                        )
                        p.complete -> HintOutcome.Message(
                            "${layout.cellName(sel).replaceFirstChar { it.uppercase() }} is not forced: valid completions use " +
                                p.possibleDigits(sel).joinToString(", ") { sym(req, it) } +
                                " there. Nothing was revealed, so no possibility is lost.",
                            cells = setOf(sel), select = sel, countsAsHint = true
                        )
                        else -> unknown(p.stop ?: StopReason.TIMED_OUT, req.budgetSeconds)
                    }
                } else {
                    val forced = p.forcedCells()
                    when {
                        forced.isNotEmpty() -> {
                            val cell = chooseForced(layout, req.grid, forced)
                            val v = p.forcedValue(cell)!!
                            HintOutcome.Reveal(
                                cell, v, "Revealed ${layout.cellName(cell)}: it is ${sym(req, v)} in every valid completion."
                            )
                        }
                        p.complete -> HintOutcome.Message(
                            "No cell is forced yet, so there is nothing safe to reveal.", countsAsHint = false
                        )
                        else -> unknown(p.stop ?: StopReason.TIMED_OUT, req.budgetSeconds)
                    }
                }
            }
        }
    }

    private fun technique(req: HintRequest, limits: SearchLimits): HintOutcome {
        // A logical step is only meaningful if the entries so far can still be completed.
        when (val c = PossibilityAnalyzer.completion(req.layout, req.grid, req.cache, limits, maxCount = 2)) {
            is PossibilityAnalyzer.Completion.Contradiction -> return contradiction(c.byRules, c.conflictingCells)
            is PossibilityAnalyzer.Completion.Unknown -> return unknown(c.reason, req.budgetSeconds)
            is PossibilityAnalyzer.Completion.Compatible -> Unit
        }
        val step = LogicSteps.next(req.layout, req.grid, 2) ?: return HintOutcome.Message(
            "No basic technique applies right now (singles, locked candidates, naked pairs). " +
                "Try the forced-cell hint instead, which searches rather than reasons step by step.",
            countsAsHint = false
        )
        val highlight = HashSet<Int>().apply {
            add(step.cell)
            step.prerequisites.takeLast(2).forEach { addAll(it.patternCells) }
        }
        return HintOutcome.Message(describe(req, step), cells = highlight, select = step.cell)
    }

    private fun countStart(req: HintRequest, limits: SearchLimits): HintOutcome {
        val cached = req.cache.startCount
        val c = cached ?: when (val r = SudokuSolver.countSolutions(req.layout, req.start, COUNT_CAP, limits)) {
            is CountOutcome.Counted -> r.also { req.cache.startCount = it }
            CountOutcome.TimedOut -> return unknown(StopReason.TIMED_OUT, req.budgetSeconds, countsAsHint = false)
            CountOutcome.Cancelled -> return unknown(StopReason.CANCELLED, req.budgetSeconds, countsAsHint = false)
        }
        val text = when {
            c.capped -> "The starting puzzle has at least ${c.count} solutions (I stopped counting there)."
            c.count == 0 -> "The starting puzzle has no solution."
            c.count == 1 -> "The starting puzzle has exactly one solution (verified by a complete search)."
            else -> "The starting puzzle has exactly ${c.count} solutions (verified by a complete search)."
        }
        return HintOutcome.Message(text, countsAsHint = false)
    }

    // ---- helpers ----

    const val COUNT_CAP = 500

    private fun sym(req: HintRequest, d: Int) = req.symbols.getOrNull(d - 1)?.toString() ?: d.toString()

    private fun contradiction(byRules: Boolean, cells: Set<Int>): HintOutcome.Message =
        if (byRules) {
            HintOutcome.Message("Two or more entries break a rule (highlighted). Fix those first.", cells = cells)
        } else {
            HintOutcome.Message(
                "Contradiction: no valid completion exists with your current entries, so at least one of them is wrong."
            )
        }

    private fun unknown(reason: StopReason, budgetSeconds: Int, countsAsHint: Boolean = false): HintOutcome.Message =
        when (reason) {
            StopReason.CANCELLED -> HintOutcome.Message("Cancelled.", countsAsHint = false)
            StopReason.TIMED_OUT -> HintOutcome.Message(
                "I couldn't decide within $budgetSeconds s. That proves nothing either way. " +
                    "Raise the time limit in the ⚙ menu to try again.",
                countsAsHint = countsAsHint
            )
        }

    private fun candidateCount(layout: SudokuLayout, grid: IntArray, cell: Int): Int {
        var used = 0
        for (p in layout.peers[cell]) if (grid[p] != 0) used = used or (1 shl grid[p])
        return Integer.bitCount(layout.allMask and used.inv())
    }

    /** Prefers the cell a logical technique would fill next (easiest to explain), else the most constrained forced cell. */
    private fun chooseForced(layout: SudokuLayout, grid: IntArray, forced: List<Int>): Int {
        LogicSteps.next(layout, grid, 2)?.cell?.takeIf { it in forced }?.let { return it }
        return forced.minByOrNull { candidateCount(layout, grid, it) }!!
    }

    private fun describe(req: HintRequest, step: Step): String {
        val layout = req.layout
        val head = when (step.technique) {
            Technique.NAKED_SINGLE ->
                "Naked single: ${layout.cellName(step.cell)} can only be ${sym(req, step.digit)}."
            Technique.HIDDEN_SINGLE ->
                "Hidden single: in ${layout.unitName(step.unit)}, ${sym(req, step.digit)} can only go in ${layout.cellName(step.cell)}."
            else -> error("A placement is always a single")
        }
        val reasons = step.prerequisites.takeLast(2).map { e ->
            when (e.technique) {
                Technique.NAKED_PAIR ->
                    "${layout.cellName(e.patternCells[0])} and ${layout.cellName(e.patternCells[1])} can only be " +
                        "${sym(req, e.digits[0])} or ${sym(req, e.digits[1])}, so those cannot appear elsewhere in ${layout.unitName(e.patternUnit)}"
                else ->
                    "${sym(req, e.digits[0])} in ${layout.unitName(e.patternUnit)} can only be in ${layout.unitName(e.targetUnit)}, " +
                        "so it cannot appear elsewhere in ${layout.unitName(e.targetUnit)}"
            }
        }
        return if (reasons.isEmpty()) head
        else "First: " + reasons.joinToString("; then ") { it.replaceFirstChar { c -> c.lowercase() } } + ".\n" + head
    }
}
