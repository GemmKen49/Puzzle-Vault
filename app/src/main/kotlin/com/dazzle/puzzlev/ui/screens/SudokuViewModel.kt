package com.dazzle.puzzlev.ui.screens

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dazzle.puzzlev.core.PuzzleRepository
import com.dazzle.puzzlev.core.db.PuzzleRecord
import com.dazzle.puzzlev.core.db.PuzzleStatus
import com.dazzle.puzzlev.puzzles.sudoku.CELLS
import com.dazzle.puzzlev.puzzles.sudoku.SudokuRules
import com.dazzle.puzzlev.puzzles.sudoku.SudokuSnapshot
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class SudokuUiState(
    val loaded: Boolean = false,
    val cells: List<Int> = List(CELLS) { 0 },
    val givens: List<Boolean> = List(CELLS) { false },
    val selected: Int? = null,
    val conflicts: Set<Int> = emptySet(),
    val status: String = PuzzleStatus.IN_PROGRESS,
    val moves: Int = 0,
    val elapsedMs: Long = 0,
    val message: String? = null
)

class SudokuViewModel(private val repo: PuzzleRepository) : ViewModel() {

    private var record: PuzzleRecord? = null
    private var cells = IntArray(CELLS)
    private var givens = BooleanArray(CELLS)
    private var selected: Int? = null
    private var message: String? = null
    private var playtimeMs = 0L

    private var visible = false
    private var running = false
    private var lastTick = 0L
    private var ticker: Job? = null

    private val _ui = MutableStateFlow(SudokuUiState())
    val ui: StateFlow<SudokuUiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            adopt(repo.resumeOrStartSudoku())
            startTickerIfNeeded()
        }
    }

    // ---- lifecycle hooks (called from the screen) ----

    fun onScreenStart() {
        visible = true
        startTickerIfNeeded()
    }

    fun onScreenStop() {
        visible = false
        stopTicker()
        persist()
    }

    // ---- user actions ----

    fun select(index: Int) {
        selected = index
        publish()
    }

    fun input(digit: Int) {
        val rec = record ?: return
        val sel = selected ?: return
        if (rec.status != PuzzleStatus.IN_PROGRESS || givens[sel] || cells[sel] == digit) return
        cells[sel] = digit
        message = null
        record = rec.copy(moves = rec.moves + 1)
        publish()
        persist()
    }

    fun check() {
        val rec = record ?: return
        if (rec.status != PuzzleStatus.IN_PROGRESS) return
        accumulate()
        when {
            SudokuRules.conflicts(cells).isNotEmpty() ->
                message = "Conflicts found — highlighted in red."
            !SudokuRules.isComplete(cells) ->
                message = "No conflicts so far, but ${cells.count { it == 0 }} cells are still empty."
            else -> {
                val now = System.currentTimeMillis()
                record = rec.copy(status = PuzzleStatus.SOLVED, completedAt = now)
                message = "Solved!"
                stopTicker()
            }
        }
        publish()
        persist()
    }

    fun restart() {
        viewModelScope.launch {
            accumulate()
            stopTicker()
            record?.let { repo.abandon(currentRecord(it)) }
            adopt(repo.startSudoku())
            startTickerIfNeeded()
        }
    }

    // ---- internals ----

    private fun adopt(rec: PuzzleRecord) {
        record = rec
        cells = SudokuSnapshot.fromJson(rec.currentStateJson).toIntArray()
        givens = SudokuSnapshot.fromJson(rec.startStateJson).toIntArray().let { start ->
            BooleanArray(CELLS) { start[it] != 0 }
        }
        playtimeMs = rec.playtimeMs
        selected = null
        message = null
        publish(loaded = true)
    }

    private fun startTickerIfNeeded() {
        val rec = record ?: return
        if (!visible || ticker != null || rec.status != PuzzleStatus.IN_PROGRESS) return
        running = true
        lastTick = SystemClock.elapsedRealtime()
        ticker = viewModelScope.launch {
            var seconds = 0
            while (isActive) {
                delay(1000)
                accumulate()
                publish()
                if (++seconds % 10 == 0) persist()
            }
        }
    }

    private fun stopTicker() {
        accumulate()
        running = false
        ticker?.cancel()
        ticker = null
    }

    private fun accumulate() {
        if (!running) return
        val now = SystemClock.elapsedRealtime()
        playtimeMs += now - lastTick
        lastTick = now
    }

    private fun currentRecord(base: PuzzleRecord): PuzzleRecord = base.copy(
        currentStateJson = SudokuSnapshot.of(cells).toJson(),
        playtimeMs = playtimeMs,
        lastPlayedAt = System.currentTimeMillis()
    )

    private fun persist() {
        val rec = record ?: return
        accumulate()
        val toSave = currentRecord(rec)
        record = toSave
        repo.saveAsync(toSave)
    }

    private fun publish(loaded: Boolean = true) {
        val rec = record
        _ui.value = SudokuUiState(
            loaded = loaded && rec != null,
            cells = cells.toList(),
            givens = givens.toList(),
            selected = selected,
            conflicts = SudokuRules.conflicts(cells),
            status = rec?.status ?: PuzzleStatus.IN_PROGRESS,
            moves = rec?.moves ?: 0,
            elapsedMs = playtimeMs,
            message = message
        )
    }

    class Factory(private val repo: PuzzleRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = SudokuViewModel(repo) as T
    }
}
