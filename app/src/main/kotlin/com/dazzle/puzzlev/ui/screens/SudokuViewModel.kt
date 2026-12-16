package com.dazzle.puzzlev.ui.screens

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dazzle.puzzlev.core.PuzzleRepository
import com.dazzle.puzzlev.core.SettingsStore
import com.dazzle.puzzlev.core.db.PuzzleRecord
import com.dazzle.puzzlev.core.db.PuzzleStatus
import com.dazzle.puzzlev.core.db.SavedHint
import com.dazzle.puzzlev.core.review.GameSummary
import com.dazzle.puzzlev.core.review.LoggedMove
import com.dazzle.puzzlev.engine.SearchLimits
import com.dazzle.puzzlev.puzzles.sudoku.HintEngine
import com.dazzle.puzzlev.puzzles.sudoku.HintKind
import com.dazzle.puzzlev.puzzles.sudoku.HintOutcome
import com.dazzle.puzzlev.puzzles.sudoku.HintRequest
import com.dazzle.puzzlev.puzzles.sudoku.PencilNotes
import com.dazzle.puzzlev.puzzles.sudoku.SolutionCache
import com.dazzle.puzzlev.puzzles.sudoku.SudokuLayout
import com.dazzle.puzzlev.puzzles.sudoku.SudokuPuzzleInfo
import com.dazzle.puzzlev.puzzles.sudoku.SudokuRules
import com.dazzle.puzzlev.puzzles.sudoku.SudokuSnapshot
import com.dazzle.puzzlev.puzzles.sudoku.SudokuSpec
import com.dazzle.puzzlev.ui.formatDate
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
    val title: String = "Sudoku",
    val recordId: Long = -1,
    val seed: Long? = null,
    val hintsUsed: Int = 0,
    /** Full performance rows for the win pop-up ("Show more details"); filled in shortly after solving. */
    val performance: List<Pair<String, String>> = emptyList(),
    /** Labelled rows for the "Game details" pop-up (difficulty, numbers, seed, ...). */
    val details: List<Pair<String, String>> = emptyList(),
    val layout: SudokuLayout = SudokuLayout.CLASSIC,
    /** Display symbols for digits 1..size (digit d is shown as symbols[d - 1]). */
    val symbols: String = "123456789",
    val cells: List<Int> = List(81) { 0 },
    /** Pencil marks per cell (digit bitmask). */
    val notes: List<Int> = List(81) { 0 },
    val givens: List<Boolean> = List(81) { false },
    val selected: Int? = null,
    val conflicts: Set<Int> = emptySet(),
    val status: String = PuzzleStatus.IN_PROGRESS,
    val moves: Int = 0,
    val elapsedMs: Long = 0,
    val message: String? = null,
    /** The game is hidden behind the pause menu and the clock is stopped. */
    val paused: Boolean = false,
    /** A hint is being computed (off the main thread; can be cancelled). */
    val busy: Boolean = false,
    val hintText: String? = null,
    val hintCells: Set<Int> = emptySet(),
    /** Hints dismissed to "saved hints" (kept on disk until the game ends). */
    val savedHints: List<SavedHint> = emptyList()
)

class SudokuViewModel(
    private val repo: PuzzleRepository,
    private val settings: SettingsStore
) : ViewModel() {

    private var record: PuzzleRecord? = null
    private var layout = SudokuLayout.CLASSIC
    private var symbols = "123456789"
    private var cells = IntArray(layout.cells)
    private var notes = IntArray(layout.cells)
    private var lastHintKind: HintKind = HintKind.PROGRESS
    private var givens = BooleanArray(layout.cells)
    private var selected: Int? = null
    private var message: String? = null
    private var playtimeMs = 0L
    private var details: List<Pair<String, String>> = emptyList()
    private var performance: List<Pair<String, String>> = emptyList()

    private var visible = false
    private var paused = false
    private var running = false
    private var lastTick = 0L
    private var ticker: Job? = null
    private var moveSeq = 0

    // ---- hints / solver ----
    private var startGrid = IntArray(layout.cells)
    /** Verified solutions of this puzzle, kept in memory for the session only. */
    private var cache = SolutionCache(layout, startGrid)
    private var hintJob: Job? = null
    private var busy = false
    private var hintText: String? = null
    private var hintCells: Set<Int> = emptySet()
    /** True if dismissing the current hint should save it (new, conclusive hints only). */
    private var hintSavable = false
    private var savedHints: List<SavedHint> = emptyList()
    private var savedHintsJob: Job? = null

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

    /** Leaving the screen or the app: the game gets hidden behind the pause menu and the clock stops. */
    fun onScreenStop() {
        visible = false
        val rec = record
        if (rec != null && rec.status == PuzzleStatus.IN_PROGRESS && !paused) {
            pause()
        } else {
            stopTicker()
            persist()
        }
    }

    // ---- pause ----

    fun pause() {
        if (record == null || paused) return
        paused = true
        hintJob?.cancel()
        dismissHint()
        stopTicker()
        persist()
        publish()
    }

    fun resume() {
        if (!paused) return
        paused = false
        startTickerIfNeeded()
        publish()
    }

    // ---- user actions ----

    fun select(index: Int) {
        selected = index
        publish()
    }

    fun input(digit: Int) {
        val rec = record ?: return
        val sel = selected ?: return
        if (paused || rec.status != PuzzleStatus.IN_PROGRESS || givens[sel] || cells[sel] == digit) return
        val old = cells[sel]
        cells[sel] = digit
        message = null
        clearHint()
        accumulate()
        // Replacing one number with a different one is an erase followed by a fill: 2 moves, 1 erase.
        val added = if (old != 0 && digit != 0) {
            logMove(rec, sel, 0, LoggedMove.SOURCE_PLAYER)
            logMove(rec, sel, digit, LoggedMove.SOURCE_PLAYER)
            2
        } else {
            logMove(rec, sel, digit, LoggedMove.SOURCE_PLAYER)
            1
        }
        if (digit != 0) {
            notes[sel] = 0
            if (settings.autoClearNotes.value) PencilNotes.clearFromPeers(layout, notes, sel, digit)
        }
        record = rec.copy(moves = rec.moves + added)
        publish()
        persist()
    }

    /** Holding a digit button: adds or removes that pencil mark on the selected empty cell. Notes are not moves. */
    fun toggleNote(digit: Int) {
        val rec = record ?: return
        val sel = selected ?: return
        if (paused || rec.status != PuzzleStatus.IN_PROGRESS || givens[sel] || cells[sel] != 0 || digit !in 1..layout.size) return
        PencilNotes.toggle(notes, sel, digit)
        publish()
        persist()
    }

    fun check() {
        val rec = record ?: return
        if (paused || rec.status != PuzzleStatus.IN_PROGRESS) return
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
        if (record?.status == PuzzleStatus.SOLVED) buildPerformance()
    }

    /** Collects the full stats for the win pop-up (waits for the last moves to be written first). */
    private fun buildPerformance() {
        val rec = record ?: return
        viewModelScope.launch {
            val moves = repo.moves(rec.id)
            val kinds = repo.hintKindsOf(rec.id)
            performance = GameSummary.performance(
                rec.status, rec.playtimeMs, rec.moves, rec.hintsUsed, rec.createdAt, rec.lastPlayedAt,
                rec.completedAt, moves, ::formatDate, kinds
            )
            publish()
        }
    }

    /** Runs a hint on a background thread. The answer is discarded if the grid changes meanwhile. */
    fun hint(kind: HintKind) {
        val rec = record ?: return
        if (paused || rec.status != PuzzleStatus.IN_PROGRESS || busy) return
        val request = HintRequest(
            kind = kind, layout = layout, symbols = symbols, grid = cells.copyOf(), start = startGrid.copyOf(),
            selected = selected, cache = cache, budgetSeconds = settings.solverBudgetSeconds.value
        )
        lastHintKind = kind
        busy = true
        hintText = null
        hintCells = emptySet()
        hintSavable = false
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
            hintSavable = false
        }
    }

    private fun applyHint(outcome: HintOutcome) {
        val rec = record ?: return
        when (outcome) {
            is HintOutcome.Message -> {
                hintText = outcome.text
                hintCells = outcome.cells
                hintSavable = outcome.countsAsHint
                outcome.select?.let { selected = it }
                if (outcome.countsAsHint) {
                    record = rec.copy(hintsUsed = rec.hintsUsed + 1)
                    accumulate()
                    repo.recordHintUseAsync(rec.id, lastHintKind.name, playtimeMs)
                }
            }
            is HintOutcome.Reveal -> {
                if (cells[outcome.cell] == 0 && !givens[outcome.cell]) {
                    cells[outcome.cell] = outcome.digit
                    selected = outcome.cell
                    hintText = outcome.text
                    hintCells = setOf(outcome.cell)
                    hintSavable = true
                    accumulate()
                    notes[outcome.cell] = 0
                    logMove(rec, outcome.cell, outcome.digit, LoggedMove.SOURCE_HINT)
                    record = rec.copy(hintsUsed = rec.hintsUsed + 1)
                    repo.recordHintUseAsync(rec.id, lastHintKind.name, playtimeMs)
                } else {
                    hintText = "The grid changed while I was thinking, so that hint was discarded."
                    hintSavable = false
                }
            }
            is HintOutcome.Replace -> {
                val c = outcome.cell
                if (!givens[c] && cells[c] != 0) {
                    accumulate()
                    // like any replacement: an erase, then the new number (hint moves are not counted as player moves)
                    logMove(rec, c, 0, LoggedMove.SOURCE_HINT)
                    cells[c] = 0
                    if (outcome.digit != 0) {
                        cells[c] = outcome.digit
                        logMove(rec, c, outcome.digit, LoggedMove.SOURCE_HINT)
                    }
                    notes[c] = 0
                    selected = c
                    hintText = outcome.text
                    hintCells = setOf(c)
                    hintSavable = true
                    record = rec.copy(hintsUsed = rec.hintsUsed + 1)
                    repo.recordHintUseAsync(rec.id, lastHintKind.name, playtimeMs)
                } else {
                    hintText = "The grid changed while I was thinking, so that hint was discarded."
                    hintSavable = false
                }
            }
        }
        persist()
    }

    /** Dismiss button on the hint pop-up: the hint moves to "saved hints" (top-left) if it is a real hint. */
    fun dismissHint() {
        val text = hintText
        val rec = record
        if (hintSavable && text != null && rec != null) repo.saveHintAsync(rec.id, text, hintCells)
        hintText = null
        hintCells = emptySet()
        hintSavable = false
        publish()
    }

    /** Re-opens a saved hint (and re-highlights its cells). It stays saved. */
    fun openSavedHint(hint: SavedHint) {
        if (paused || busy) return
        hintText = hint.text
        hintCells = hint.cellSet()
        hintSavable = false
        publish()
    }

    /** Drops the current hint without saving (the grid it described has changed). */
    private fun clearHint() {
        hintJob?.cancel()
        hintText = null
        hintCells = emptySet()
        hintSavable = false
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

    /** Ends the game as abandoned. The caller navigates Home. */
    fun giveUp() {
        val rec = record ?: return
        accumulate()
        stopTicker()
        clearHint()
        record = rec.copy(status = PuzzleStatus.ABANDONED)
        persist()
        publish()
    }

    /** Saves everything; the game stays in progress and can be resumed. The caller navigates Home. */
    fun saveAndQuit() {
        accumulate()
        stopTicker()
        dismissHint()
        persist()
    }

    // ---- internals ----

    private fun logMove(rec: PuzzleRecord, cell: Int, digit: Int, source: String) {
        moveSeq++
        repo.appendMoveAsync(rec.id, moveSeq, cell, digit, source, playtimeMs)
    }

    private suspend fun adopt(rec: PuzzleRecord) {
        record = rec
        val info = SudokuPuzzleInfo.parse(rec.configJson)
        val state = SudokuSnapshot.fromJson(rec.currentStateJson).toIntArray()
        // Trust the saved grid over the stored config if they ever disagree (then play it as plain classic rules).
        val spec = info.spec().takeIf { it.cells == state.size }
            ?: SudokuSpec(SudokuSpec.SIZES.firstOrNull { it * it == state.size } ?: 9)
        layout = SudokuLayout.of(spec)
        symbols = info.symbolString().takeIf { it.length == layout.size } ?: "123456789".take(layout.size)
        cells = state
        notes = SudokuSnapshot.fromJson(rec.currentStateJson).notesArray().let { if (it.size == layout.cells) it else IntArray(layout.cells) }
        startGrid = SudokuSnapshot.fromJson(rec.startStateJson).toIntArray()
        givens = BooleanArray(layout.cells) { startGrid[it] != 0 }
        cache = SolutionCache(layout, startGrid)
        hintJob?.cancel()
        hintText = null
        hintCells = emptySet()
        hintSavable = false
        playtimeMs = rec.playtimeMs
        details = info.details(rec.seed, rec.generatorVersion)
        performance = emptyList()
        selected = null
        message = null
        paused = false
        moveSeq = repo.moveCount(rec.id)
        savedHints = emptyList()
        savedHintsJob?.cancel()
        savedHintsJob = viewModelScope.launch {
            repo.savedHints(rec.id).collect { list ->
                savedHints = list
                publish()
            }
        }
        publish()
    }

    private fun startTickerIfNeeded() {
        val rec = record ?: return
        if (!visible || paused || ticker != null || rec.status != PuzzleStatus.IN_PROGRESS) return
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
        currentStateJson = SudokuSnapshot.of(cells, notes).toJson(),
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
            recordId = rec?.id ?: -1,
            seed = rec?.seed,
            hintsUsed = rec?.hintsUsed ?: 0,
            performance = performance,
            details = details,
            layout = layout,
            symbols = symbols,
            cells = cells.toList(),
            notes = notes.toList(),
            givens = givens.toList(),
            selected = selected,
            conflicts = SudokuRules.conflicts(layout, cells),
            status = rec?.status ?: PuzzleStatus.IN_PROGRESS,
            moves = rec?.moves ?: 0,
            elapsedMs = playtimeMs,
            message = message,
            paused = paused,
            busy = busy,
            hintText = hintText,
            hintCells = hintCells,
            savedHints = savedHints
        )
    }

    class Factory(private val repo: PuzzleRepository, private val settings: SettingsStore) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = SudokuViewModel(repo, settings) as T
    }
}
