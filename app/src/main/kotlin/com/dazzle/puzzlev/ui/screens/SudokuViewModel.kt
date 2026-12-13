package com.dazzle.puzzlev.ui.screens

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dazzle.puzzlev.core.PuzzleRepository
import com.dazzle.puzzlev.core.SettingsStore
import com.dazzle.puzzlev.core.db.PuzzleRecord
import com.dazzle.puzzlev.core.db.PuzzleStatus
import com.dazzle.puzzlev.engine.SearchLimits
import com.dazzle.puzzlev.puzzles.sudoku.HintEngine
import com.dazzle.puzzlev.puzzles.sudoku.HintKind
import com.dazzle.puzzlev.puzzles.sudoku.HintOutcome
import com.dazzle.puzzlev.puzzles.sudoku.HintRequest
import com.dazzle.puzzlev.puzzles.sudoku.SolutionCache
import com.dazzle.puzzlev.puzzles.sudoku.SudokuLayout
import com.dazzle.puzzlev.puzzles.sudoku.SudokuPuzzleInfo
import com.dazzle.puzzlev.puzzles.sudoku.SudokuRules
import com.dazzle.puzzlev.puzzles.sudoku.SudokuSnapshot
import com.dazzle.puzzlev.puzzles.sudoku.SudokuSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val message: String? = null,
    /** A hint is being computed (off the main thread; can be cancelled). */
    val busy: Boolean = false,
    val hintText: String? = null,
    val hintCells: Set<Int> = emptySet()
)

class SudokuViewModel(
    private val repo: PuzzleRepository,
    private val settings: SettingsStore
) : ViewModel() {

    private var record: PuzzleRecord? = null
    private var layout = SudokuLayout.CLASSIC
    private var symbols = "123456789"
    private var cells = IntArray(layout.cells)
    private var givens = BooleanArray(layout.cells)
    private var selected: Int? = null
    private var message: String? = null
    private var playtimeMs = 0L
    private var infoLine = ""

    // ---- hints / solver ----
    private var startGrid = IntArray(layout.cells)
    /** Verified solutions of this puzzle, kept in memory for the session only. */
    private var cache = SolutionCache(layout, startGrid)
    private var hintJob: Job? = null
    private var busy = false
    private var hintText: String? = null
    private var hintCells: Set<Int> = emptySet()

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
        clearHint()
        record = rec.copy(moves = rec.moves + 1)
        publish()
        persist()
    }

    fun check() {
        val rec = record ?: return
        if (rec.status != PuzzleStatus.IN_PROGRESS) return
        accumulate()
        clearHint()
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

    /** Runs a hint on a background thread. The answer is discarded if the grid changes meanwhile. */
    fun hint(kind: HintKind) {
        val rec = record ?: return
        if (rec.status != PuzzleStatus.IN_PROGRESS || busy) return
        val request = HintRequest(
            kind = kind, layout = layout, symbols = symbols, grid = cells.copyOf(), start = startGrid.copyOf(),
            selected = selected, cache = cache, budgetSeconds = settings.solverBudgetSeconds.value
        )
        busy = true
        hintText = null
        hintCells = emptySet()
        message = null
        publish()
        hintJob = viewModelScope.launch {
            try {
                val outcome = withContext(Dispatchers.Default) {
                    HintEngine.run(request, SearchLimits.withTimeoutMs(request.budgetSeconds * 1000L) { !isActive })
                }
                applyHint(outcome)
            } catch (e: CancellationException) {
                throw e
            } finally {
                busy = false
                hintJob = null
                publish()
            }
        }
    }

    /** Cancel button: stops the search and says so. (Editing the grid also cancels, silently.) */
    fun cancelHint() {
        if (hintJob?.isActive == true) {
            hintJob?.cancel()
            hintText = "Cancelled."
        }
    }

    private fun applyHint(outcome: HintOutcome) {
        val rec = record ?: return
        when (outcome) {
            is HintOutcome.Message -> {
                hintText = outcome.text
                hintCells = outcome.cells
                outcome.select?.let { selected = it }
                if (outcome.countsAsHint) record = rec.copy(hintsUsed = rec.hintsUsed + 1)
            }
            is HintOutcome.Reveal -> {
                if (cells[outcome.cell] == 0 && !givens[outcome.cell]) {
                    cells[outcome.cell] = outcome.digit
                    selected = outcome.cell
                    hintText = outcome.text
                    hintCells = setOf(outcome.cell)
                    record = rec.copy(hintsUsed = rec.hintsUsed + 1)
                } else {
                    hintText = "The grid changed while I was thinking, so that hint was discarded."
                }
            }
        }
        persist()
    }

    private fun clearHint() {
        hintJob?.cancel()
        hintText = null
        hintCells = emptySet()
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
        startGrid = SudokuSnapshot.fromJson(rec.startStateJson).toIntArray()
        givens = BooleanArray(layout.cells) { startGrid[it] != 0 }
        cache = SolutionCache(layout, startGrid)
        hintJob?.cancel()
        hintText = null
        hintCells = emptySet()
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
            message = message,
            busy = busy,
            hintText = hintText,
            hintCells = hintCells
        )
    }

    class Factory(private val repo: PuzzleRepository, private val settings: SettingsStore) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = SudokuViewModel(repo, settings) as T
    }
}
