package com.dazzle.puzzlev.ui.screens

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dazzle.puzzlev.core.PuzzleRepository
import com.dazzle.puzzlev.core.db.PuzzleRecord
import com.dazzle.puzzlev.core.db.PuzzleStatus
import com.dazzle.puzzlev.puzzles.sudoku.SudokuLayout
import com.dazzle.puzzlev.puzzles.sudoku.SudokuPuzzleInfo
import com.dazzle.puzzlev.puzzles.sudoku.SudokuRules
import com.dazzle.puzzlev.puzzles.sudoku.SudokuSnapshot
import com.dazzle.puzzlev.puzzles.sudoku.SudokuSpec
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class SudokuUiState(
    val loaded: Boolean = false,
    /** True when no unfinished Sudoku exists (e.g. the screen was opened without one). */
    val noPuzzle: Boolean = false,
    val infoLine: String = "",
    val layout: SudokuLayout = SudokuLayout.CLASSIC,
    /** Display symbols for digits 1..size (digit d is shown as symbols[d - 1]). */
    val symbols: String = "123456789",
    val cells: List<Int> = List(81) { 0 },
    val givens: List<Boolean> = List(81) { false },
    val selected: Int? = null,
    val conflicts: Set<Int> = emptySet(),
    val status: String = PuzzleStatus.IN_PROGRESS,
    val moves: Int = 0,
    val elapsedMs: Long = 0,
    val message: String? = null
)

class SudokuViewModel(private val repo: PuzzleRepository) : ViewModel() {

    private var record: PuzzleRecord? = null
    private var layout = SudokuLayout.CLASSIC
    private var symbols = "123456789"
    private var cells = IntArray(layout.cells)
    private var givens = BooleanArray(layout.cells)
    private var selected: Int? = null
    private var message: String? = null
    private var playtimeMs = 0L
    private var infoLine = ""

    private var visible = false
    private var running = false
    private var lastTick = 0L
    private var ticker: Job? = null

    private val _ui = MutableStateFlow(SudokuUiState())
    val ui: StateFlow<SudokuUiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            val rec = repo.latestInProgressSudoku()
            if (rec == null) {
                _ui.value = SudokuUiState(loaded = true, noPuzzle = true)
            } else {
                adopt(rec)
                startTickerIfNeeded()
            }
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
            SudokuRules.conflicts(layout, cells).isNotEmpty() ->
                message = "Conflicts found — highlighted in red."
            !SudokuRules.isComplete(layout, cells) ->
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

    /** Abandons the current puzzle and starts it again from its original starting grid. */
    fun restart() {
        val rec = record ?: return
        viewModelScope.launch {
            accumulate()
            stopTicker()
            adopt(repo.restart(currentRecord(rec)))
            startTickerIfNeeded()
        }
    }

    // ---- internals ----

    private fun adopt(rec: PuzzleRecord) {
        record = rec
        val info = SudokuPuzzleInfo.parse(rec.configJson)
        val state = SudokuSnapshot.fromJson(rec.currentStateJson).toIntArray()
        // Trust the saved grid over the stored config if they ever disagree (then play it as plain classic rules).
        val spec = info.spec().takeIf { it.cells == state.size }
            ?: SudokuSpec(SudokuSpec.SIZES.firstOrNull { it * it == state.size } ?: 9)
        layout = SudokuLayout.of(spec)
        symbols = info.symbolString().takeIf { it.length == layout.size } ?: "123456789".take(layout.size)
        cells = state
        givens = SudokuSnapshot.fromJson(rec.startStateJson).toIntArray().let { start ->
            BooleanArray(layout.cells) { start[it] != 0 }
        }
        playtimeMs = rec.playtimeMs
        infoLine = info.describe(rec.seed)
        selected = null
        message = null
        publish()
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

    private fun publish() {
        val rec = record
        _ui.value = SudokuUiState(
            loaded = rec != null,
            infoLine = infoLine,
            layout = layout,
            symbols = symbols,
            cells = cells.toList(),
            givens = givens.toList(),
            selected = selected,
            conflicts = SudokuRules.conflicts(layout, cells),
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
