package com.dazzle.puzzlev.puzzles.sudoku

import com.dazzle.puzzlev.engine.SearchLimits
import com.dazzle.puzzlev.engine.StopReason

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

    fun run(req: HintRequest, limits: SearchLimits): HintOutcome = when (req.kind) {
        HintKind.PROGRESS -> progress(req, limits)
        HintKind.FORCED_CELL -> forcedCell(req, limits)
        HintKind.REVEAL -> reveal(req, limits)
        HintKind.TECHNIQUE -> technique(req, limits)
        HintKind.COUNT -> countStart(req, limits)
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
