package com.dazzle.puzzlev.core

import com.dazzle.puzzlev.core.db.PuzzleDao
import com.dazzle.puzzlev.core.db.PuzzleRecord
import com.dazzle.puzzlev.core.db.PuzzleStatus
import com.dazzle.puzzlev.core.stats.Stats
import com.dazzle.puzzlev.puzzles.sudoku.SudokuEngine
import com.dazzle.puzzlev.puzzles.sudoku.SudokuSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class PuzzleRepository(private val dao: PuzzleDao) {

    // Writes run on a repository-level scope so a save is not lost when a screen's ViewModel
    // is cleared right after the user navigates away. The lock keeps writes in submission order.
    private val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeLock = Mutex()

    val history: Flow<List<PuzzleRecord>> = dao.observeAll()
    val stats: Flow<Stats> = dao.observeStats().map { it.toStats() }

    /** Resume the latest unfinished Sudoku, or start the built-in test puzzle. */
    suspend fun resumeOrStartSudoku(now: Long = System.currentTimeMillis()): PuzzleRecord =
        dao.latestInProgress(SudokuEngine.typeId) ?: startSudoku(now)

    /** Always creates a fresh record of the built-in test puzzle. */
    suspend fun startSudoku(now: Long = System.currentTimeMillis()): PuzzleRecord {
        val start = SudokuSnapshot(cells = SudokuEngine.TEST_PUZZLE).toJson()
        val record = PuzzleRecord(
            typeId = SudokuEngine.typeId,
            seed = null,
            generatorVersion = SudokuEngine.generatorVersion,
            configJson = """{"puzzleId":"${SudokuEngine.TEST_PUZZLE_ID}"}""",
            startStateJson = start,
            currentStateJson = start,
            createdAt = now,
            lastPlayedAt = now
        )
        return record.copy(id = dao.insert(record))
    }

    fun saveAsync(record: PuzzleRecord) {
        writeScope.launch { writeLock.withLock { dao.update(record) } }
    }

    /** Marks an unfinished puzzle abandoned (used by Restart). */
    suspend fun abandon(record: PuzzleRecord, now: Long = System.currentTimeMillis()) {
        if (record.status == PuzzleStatus.IN_PROGRESS) {
            writeLock.withLock {
                dao.update(record.copy(status = PuzzleStatus.ABANDONED, lastPlayedAt = now))
            }
        }
    }
}
