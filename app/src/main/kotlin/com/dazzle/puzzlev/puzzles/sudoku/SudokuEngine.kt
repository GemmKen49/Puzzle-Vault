package com.dazzle.puzzlev.puzzles.sudoku

import com.dazzle.puzzlev.engine.PuzzleEngine

/** Built-in Sudoku type. Milestone 1 ships one deterministic puzzle and no generator. */
object SudokuEngine : PuzzleEngine {
    override val typeId = "sudoku"
    override val generatorVersion = 0 // 0 = hand-supplied puzzle, no generator yet

    const val TEST_PUZZLE_ID = "classic-test-1"

    /** Well-known classic puzzle with exactly one solution. */
    const val TEST_PUZZLE =
        "530070000600195000098000060800060003400803001700020006060000280000419005000080079"
    const val TEST_SOLUTION =
        "534678912672195348198342567859761423426853791713924856961537284287419635345286179"

    fun testPuzzle(): IntArray = SudokuSnapshot(cells = TEST_PUZZLE).toIntArray()
}
