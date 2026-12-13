package com.dazzle.puzzlev.core

import com.dazzle.puzzlev.core.db.PuzzleDao
import com.dazzle.puzzlev.core.db.PuzzleRecord
import com.dazzle.puzzlev.core.db.PuzzleStatus
import com.dazzle.puzzlev.core.db.SavedConfig
import com.dazzle.puzzlev.core.db.SavedConfigDao
import com.dazzle.puzzlev.core.stats.Stats
import com.dazzle.puzzlev.puzzles.sudoku.GeneratedPuzzle
import com.dazzle.puzzlev.puzzles.sudoku.SudokuEngine
import com.dazzle.puzzlev.puzzles.sudoku.SudokuGenerator
import com.dazzle.puzzlev.puzzles.sudoku.SudokuPuzzleInfo
import com.dazzle.puzzlev.puzzles.sudoku.SudokuSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class PuzzleRepository(private val dao: PuzzleDao, private val savedConfigDao: SavedConfigDao) {

    // Writes run on a repository-level scope so a save is not lost when a screen's ViewModel
    // is cleared right after the user navigates away. The lock keeps writes in submission order.
    private val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeLock = Mutex()

    val history: Flow<List<PuzzleRecord>> = dao.observeAll()
    val stats: Flow<Stats> = dao.observeStats().map { it.toStats() }

    val savedSudokuConfigs: Flow<List<SavedConfig>> = savedConfigDao.observe(SudokuEngine.typeId)

    /** Saves (or replaces, by name) a Sudoku generator configuration. */
    suspend fun saveSudokuConfig(name: String, configJson: String, now: Long = System.currentTimeMillis()) {
        savedConfigDao.upsert(
            SavedConfig(typeId = SudokuEngine.typeId, name = name, configJson = configJson, createdAt = now, updatedAt = now)
        )
    }

    suspend fun deleteSavedConfig(id: Long) = savedConfigDao.delete(id)

    suspend fun latestInProgressSudoku(): PuzzleRecord? = dao.latestInProgress(SudokuEngine.typeId)

    /** Starts a freshly generated puzzle. Any unfinished Sudoku is marked abandoned first. */
    suspend fun startGenerated(
        g: GeneratedPuzzle,
        symbols: String? = null,
        now: Long = System.currentTimeMillis()
    ): PuzzleRecord =
        startNew(
            seed = g.config.seed,
            generatorVersion = SudokuGenerator.VERSION,
            configJson = SudokuPuzzleInfo.fromGenerated(g, symbols).toJson(),
            startStateJson = SudokuSnapshot.of(g.puzzle).toJson(),
            now = now
        )

    /** Starts the built-in Milestone 1 test puzzle (kept so nothing from M1 is lost). */
    suspend fun startTestPuzzle(now: Long = System.currentTimeMillis()): PuzzleRecord =
        startNew(
            seed = null,
            generatorVersion = SudokuEngine.generatorVersion,
            configJson = SudokuPuzzleInfo.testPuzzle().toJson(),
            startStateJson = SudokuSnapshot(cells = SudokuEngine.TEST_PUZZLE).toJson(),
            now = now
        )

    /** Restart: abandons [record] and starts a new record with the same starting grid, seed and config. */
    suspend fun restart(record: PuzzleRecord, now: Long = System.currentTimeMillis()): PuzzleRecord {
        writeLock.withLock {
            if (record.status == PuzzleStatus.IN_PROGRESS) {
                dao.update(record.copy(status = PuzzleStatus.ABANDONED, lastPlayedAt = now))
            }
        }
        return insert(record.seed, record.generatorVersion, record.configJson, record.startStateJson, now)
    }

    fun saveAsync(record: PuzzleRecord) {
        writeScope.launch { writeLock.withLock { dao.update(record) } }
    }

    private suspend fun startNew(
        seed: Long?, generatorVersion: Int, configJson: String, startStateJson: String, now: Long
    ): PuzzleRecord {
        // Queued behind any pending saves so a late save cannot revive an abandoned record.
        writeLock.withLock { dao.abandonAllInProgress(SudokuEngine.typeId, now) }
        return insert(seed, generatorVersion, configJson, startStateJson, now)
    }

    private suspend fun insert(
        seed: Long?, generatorVersion: Int, configJson: String, startStateJson: String, now: Long
    ): PuzzleRecord {
        val record = PuzzleRecord(
            typeId = SudokuEngine.typeId,
            seed = seed,
            generatorVersion = generatorVersion,
            configJson = configJson,
            startStateJson = startStateJson,
            currentStateJson = startStateJson,
            createdAt = now,
            lastPlayedAt = now
        )
        return record.copy(id = dao.insert(record))
    }
}
