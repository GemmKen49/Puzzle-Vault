package com.dazzle.puzzlev.puzzles.akari

/**
 * Human-style solving used for difficulty grading and technique hints.
 * Level 1: the propagation rules (numbers, line of sight, "only one cell can light this").
 * Level 2: level 1 plus a few contradiction tests ("if this cell had a bulb, something breaks"), at most [MEDIUM_PROBES].
 * Level 3 ("Hard"): needs more contradiction tests than that, or deeper reasoning. Sound: it only makes forced deductions.
 */
object AkariLogic {

    class Chain(val steps: List<AkariStep>, val solved: Boolean, val contradiction: Boolean, val state: IntArray)

    /** Most contradiction tests a Medium puzzle may need. */
    const val MEDIUM_PROBES = 4

    fun chain(p: AkariPuzzle, initial: IntArray, maxLevel: Int, maxProbes: Int = Int.MAX_VALUE): Chain {
        var probes = 0
        val s = initial.copyOf()
        val steps = ArrayList<AkariStep>()
        while (true) {
            if (!AkariSolver.propagate(p, s) { steps += it }) return Chain(steps, false, true, s)
            if (isDone(p, s)) return Chain(steps, AkariRules.isSolved(p, AkariSolver.bulbsOf(p, s)), false, s)
            if (maxLevel < 2 || probes >= maxProbes) return Chain(steps, false, false, s)
            // probing: a cell whose assumed value breaks propagation must have the other value
            var progressed = false
            probe@ for (x in p.whiteCells) {
                if (s[x] != 0) continue
                for (v in 1..2) {
                    val t = s.copyOf(); t[x] = v
                    if (!AkariSolver.propagate(p, t)) {
                        s[x] = 3 - v
                        steps += AkariStep(x, 3 - v, AkariTechnique.PROBE, reason = x, probeCell = x, probeValue = v)
                        probes++
                        progressed = true
                        break@probe
                    }
                }
            }
            if (!progressed) return Chain(steps, false, false, s)
        }
    }

    /** Nothing unknown is left among cells that still matter (every white cell decided). */
    private fun isDone(p: AkariPuzzle, s: IntArray): Boolean = p.whiteCells.none { s[it] == 0 }

    /** 1, 2 or 3 (see above). Meaningful only for puzzles with a unique solution. */
    fun grade(p: AkariPuzzle): Int = when {
        solvesWithin(p, 1) -> 1
        solvesWithin(p, 2) -> 2
        else -> 3
    }

    /**
     * Can the puzzle be solved by logic at [level]? Level 3 means "any amount of contradiction tests";
     * a puzzle solved that way is certainly unique, which the generator uses as a cheap uniqueness proof.
     */
    fun solvesWithin(p: AkariPuzzle, level: Int): Boolean {
        val start = AkariSolver.initialState(p)
        return when (level) {
            1 -> chain(p, start, 1).solved
            2 -> chain(p, start, 2, MEDIUM_PROBES).solved
            else -> chain(p, start, 2).solved
        }
    }

    /**
     * The next bulb a person could deduce from the bulbs placed so far, or null. "No bulb" deductions are
     * treated as already known (dots are only notes), so the answer is always something to place.
     */
    fun nextBulbStep(p: AkariPuzzle, bulbs: BooleanArray, maxLevel: Int = 2): AkariStep? {
        val c = chain(p, AkariSolver.initialState(p, bulbs), maxLevel)
        if (c.contradiction) return null
        return c.steps.firstOrNull { it.value == 1 && !bulbs[it.cell] }
    }
}
