package com.dazzle.puzzlev.core

import com.dazzle.puzzlev.core.db.GameLogDao
import com.dazzle.puzzlev.core.db.GameMove
import com.dazzle.puzzlev.core.db.HintKindCount
import com.dazzle.puzzlev.core.db.HintUse
import com.dazzle.puzzlev.core.db.PuzzleDao
import com.dazzle.puzzlev.core.db.PuzzleRecord
import com.dazzle.puzzlev.core.db.PuzzleStatus
import com.dazzle.puzzlev.core.db.SavedConfig
import com.dazzle.puzzlev.core.db.SavedConfigDao
import com.dazzle.puzzlev.core.db.SavedHint
import com.dazzle.puzzlev.core.review.LoggedMove
import com.dazzle.puzzlev.core.stats.Stats
import com.dazzle.puzzlev.puzzles.akari.AkariGenerator
import com.dazzle.puzzlev.puzzles.akari.AkariPuzzleInfo
import com.dazzle.puzzlev.puzzles.akari.AkariSnapshot
import com.dazzle.puzzlev.puzzles.akari.GeneratedAkari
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

class PuzzleRepository(
    private val dao: PuzzleDao,
    private val savedConfigDao: SavedConfigDao,
    private val gameLogDao: GameLogDao
) {

    // Writes run on a repository-level scope so a save is not lost when a screen's ViewModel
    // is cleared right after the user navigates away. The lock keeps writes in submission order.
    private val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeLock = Mutex()

    val history: Flow<List<PuzzleRecord>> = dao.observeAll()
    val stats: Flow<Stats> = dao.observeStats().map { it.toStats() }

    fun statsOf(typeId: String): Flow<Stats> = dao.observeStatsForType(typeId).map { it.toStats() }
    fun historyOf(typeId: String): Flow<List<PuzzleRecord>> = dao.observeByType(typeId)
    suspend fun record(id: Long): PuzzleRecord? = dao.byId(id)

    // ---- move log (match review) ----

    suspend fun moveCount(recordId: Long): Int = gameLogDao.moveCount(recordId)

    /** Takes the write lock first, so moves queued a moment ago (e.g. the winning move) are included. */
    suspend fun moves(recordId: Long): List<LoggedMove> = writeLock.withLock {
        gameLogDao.moves(recordId).map { LoggedMove(it.cell, it.digit, it.source, it.elapsedMs) }
    }

    /** Appends a move in order with the other writes. */
    fun appendMoveAsync(recordId: Long, seq: Int, cell: Int, digit: Int, source: String, elapsedMs: Long) {
        writeScope.launch {
            writeLock.withLock {
                gameLogDao.insertMove(GameMove(recordId = recordId, seq = seq, cell = cell, digit = digit, source = source, elapsedMs = elapsedMs))
            }
        }
    }

    // ---- hint log (per-kind statistics) ----

    fun recordHintUseAsync(recordId: Long, kind: String, elapsedMs: Long, now: Long = System.currentTimeMillis()) {
        writeScope.launch {
            writeLock.withLock { gameLogDao.insertHintUse(HintUse(recordId = recordId, kind = kind, elapsedMs = elapsedMs, createdAt = now)) }
        }
    }

    /** Waits for queued writes first, like [moves]. */
    suspend fun hintKindsOf(recordId: Long): List<Pair<String, Int>> =
        writeLock.withLock { gameLogDao.hintKindsOf(recordId).map { it.kind to it.uses } }

    val hintKinds: Flow<List<HintKindCount>> = gameLogDao.observeHintKinds()
    fun hintKindsOfType(typeId: String): Flow<List<HintKindCount>> = gameLogDao.observeHintKindsForType(typeId)

    // ---- saved hints (disk cache, removed when the game ends) ----

    fun savedHints(recordId: Long): Flow<List<SavedHint>> = gameLogDao.observeHints(recordId)

    fun saveHintAsync(recordId: Long, text: String, cells: Set<Int>, now: Long = System.currentTimeMillis()) {
        writeScope.launch {
            writeLock.withLock {
                gameLogDao.insertHint(SavedHint(recordId = recordId, text = text, cells = cells.sorted().joinToString(","), createdAt = now))
            }
        }
    }

    // ---- saved configurations (per puzzle type) ----

    fun savedConfigs(typeId: String): Flow<List<SavedConfig>> = savedConfigDao.observe(typeId)

    val savedSudokuConfigs: Flow<List<SavedConfig>> = savedConfigDao.observe(SudokuEngine.typeId)
    val savedAkariConfigs: Flow<List<SavedConfig>> = savedConfigDao.observe(AKARI_TYPE)

    /** Saves (or replaces, by name) a generator configuration of [typeId]. */
    suspend fun saveConfig(typeId: String, name: String, configJson: String, now: Long = System.currentTimeMillis()) {
        savedConfigDao.upsert(SavedConfig(typeId = typeId, name = name, configJson = configJson, createdAt = now, updatedAt = now))
    }

    suspend fun saveSudokuConfig(name: String, configJson: String) = saveConfig(SudokuEngine.typeId, name, configJson)
    suspend fun saveAkariConfig(name: String, configJson: String) = saveConfig(AKARI_TYPE, name, configJson)

    suspend fun deleteSavedConfig(id: Long) = savedConfigDao.delete(id)

    // ---- starting games ----

    suspend fun latestInProgress(typeId: String): PuzzleRecord? = dao.latestInProgress(typeId)
    suspend fun latestInProgressSudoku(): PuzzleRecord? = latestInProgress(SudokuEngine.typeId)
    suspend fun latestInProgressAkari(): PuzzleRecord? = latestInProgress(AKARI_TYPE)

    /** Starts a freshly generated Sudoku. Any unfinished Sudoku is marked abandoned first. */
    suspend fun startGenerated(
        g: GeneratedPuzzle,
        symbols: String? = null,
        now: Long = System.currentTimeMillis()
    ): PuzzleRecord =
        startNew(
            typeId = SudokuEngine.typeId,
            seed = g.config.seed,
            generatorVersion = SudokuGenerator.VERSION,
            configJson = SudokuPuzzleInfo.fromGenerated(g, symbols).toJson(),
            startStateJson = SudokuSnapshot.of(g.puzzle).toJson(),
            now = now
        )

    /** Starts the built-in Milestone 1 test puzzle (kept so nothing from M1 is lost). */
    suspend fun startTestPuzzle(now: Long = System.currentTimeMillis()): PuzzleRecord =
        startNew(
            typeId = SudokuEngine.typeId,
            seed = null,
            generatorVersion = SudokuEngine.generatorVersion,
            configJson = SudokuPuzzleInfo.testPuzzle().toJson(),
            startStateJson = SudokuSnapshot(cells = SudokuEngine.TEST_PUZZLE).toJson(),
            now = now
        )

    /** Starts a freshly generated Akari. Any unfinished Akari is marked abandoned first. */
    suspend fun startAkari(g: GeneratedAkari, now: Long = System.currentTimeMillis()): PuzzleRecord =
        startNew(
            typeId = AKARI_TYPE,
            seed = g.config.seed,
            generatorVersion = AkariGenerator.VERSION,
            configJson = AkariPuzzleInfo.fromGenerated(g).toJson(),
            startStateJson = AkariSnapshot.of(g.puzzle).toJson(),
            now = now
        )

    /** Restart: abandons [record] and starts a new record with the same starting grid, seed and config. */
    suspend fun restart(record: PuzzleRecord, now: Long = System.currentTimeMillis()): PuzzleRecord {
        writeLock.withLock {
            if (record.status == PuzzleStatus.IN_PROGRESS) {
                dao.update(record.copy(status = PuzzleStatus.ABANDONED, lastPlayedAt = now))
            }
            gameLogDao.deleteHints(record.id)
        }
        return insert(record.typeId, record.seed, record.generatorVersion, record.configJson, record.startStateJson, now)
    }

    fun saveAsync(record: PuzzleRecord) {
        writeScope.launch {
            writeLock.withLock {
                dao.update(record)
                // Saved hints only live while the game is in progress.
                if (record.status != PuzzleStatus.IN_PROGRESS) gameLogDao.deleteHints(record.id)
            }
        }
    }

    private suspend fun startNew(
        typeId: String, seed: Long?, generatorVersion: Int, configJson: String, startStateJson: String, now: Long
    ): PuzzleRecord {
        // Queued behind any pending saves so a late save cannot revive an abandoned record.
        writeLock.withLock {
            gameLogDao.deleteHintsOfUnfinished(typeId)
            dao.abandonAllInProgress(typeId, now)
        }
        return insert(typeId, seed, generatorVersion, configJson, startStateJson, now)
    }

    private suspend fun insert(
        typeId: String, seed: Long?, generatorVersion: Int, configJson: String, startStateJson: String, now: Long
    ): PuzzleRecord {
        val record = PuzzleRecord(
            typeId = typeId,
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

    companion object {
        const val AKARI_TYPE = "akari"
    }
}
