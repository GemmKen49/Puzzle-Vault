package com.dazzle.puzzlev.core

import com.dazzle.puzzlev.core.db.PuzzleRecord
import com.dazzle.puzzlev.puzzles.akari.AkariPuzzleInfo
import com.dazzle.puzzlev.puzzles.sudoku.SudokuEngine
import com.dazzle.puzzlev.puzzles.sudoku.SudokuPuzzleInfo

/** The puzzle types that exist in this build. New puzzle types add an entry here and appear in Statistics automatically. */
object PuzzleCatalog {
    class Entry(val typeId: String, val name: String)

    val all: List<Entry> = listOf(Entry(SudokuEngine.typeId, "Sudoku"), Entry(PuzzleRepository.AKARI_TYPE, "Akari"))

    fun nameOf(typeId: String): String = all.firstOrNull { it.typeId == typeId }?.name
        ?: typeId.replaceFirstChar { it.uppercase() }

    /** One-line description of a stored game, e.g. for history rows. */
    fun describe(record: PuzzleRecord): String = when (record.typeId) {
        SudokuEngine.typeId -> SudokuPuzzleInfo.parse(record.configJson).describe(record.seed)
        PuzzleRepository.AKARI_TYPE -> AkariPuzzleInfo.parse(record.configJson).describe(record.seed)
        else -> nameOf(record.typeId)
    }
}
