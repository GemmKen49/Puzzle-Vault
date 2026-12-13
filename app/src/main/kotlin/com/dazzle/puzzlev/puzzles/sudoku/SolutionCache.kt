package com.dazzle.puzzlev.puzzles.sudoku

/**
 * In-memory cache of verified solutions of one starting puzzle (lives only for the session).
 *
 * A cached solution that agrees with every number the player has entered is a proof that the
 * entries are still completable, so the check needs no search at all.
 */
class SolutionCache(
    private val layout: SudokuLayout,
    private val start: IntArray,
    private val capacity: Int = 64
) {
    private val solutions = ArrayList<IntArray>()

    /** Verified count of the starting puzzle, once known. */
    @get:Synchronized @set:Synchronized
    var startCount: CountOutcome.Counted? = null

    @get:Synchronized
    val size: Int get() = solutions.size

    /** Adds [solution] if it is a valid, distinct completion of the starting puzzle. Returns true if stored. */
    @Synchronized
    fun add(solution: IntArray): Boolean {
        if (solution.size != layout.cells || !SudokuRules.isSolved(layout, solution)) return false
        for (i in start.indices) if (start[i] != 0 && start[i] != solution[i]) return false
        if (solutions.any { it.contentEquals(solution) }) return false
        if (solutions.size >= capacity) solutions.removeAt(0)
        solutions.add(solution.copyOf())
        return true
    }

    @Synchronized
    fun addAll(list: List<IntArray>) { list.forEach { add(it) } }

    /** A cached solution agreeing with every non-empty cell of [grid], or null. */
    @Synchronized
    fun findCompatible(grid: IntArray): IntArray? =
        solutions.firstOrNull { s -> grid.indices.all { grid[it] == 0 || grid[it] == s[it] } }?.copyOf()

    /** All cached solutions agreeing with [grid]. */
    @Synchronized
    fun compatible(grid: IntArray): List<IntArray> =
        solutions.filter { s -> grid.indices.all { grid[it] == 0 || grid[it] == s[it] } }.map { it.copyOf() }
}
