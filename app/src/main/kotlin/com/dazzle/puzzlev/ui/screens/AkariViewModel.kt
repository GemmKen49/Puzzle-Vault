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
import com.dazzle.puzzlev.puzzles.akari.AkariHintEngine
import com.dazzle.puzzlev.puzzles.akari.AkariHintRequest
import com.dazzle.puzzlev.puzzles.akari.AkariPuzzle
import com.dazzle.puzzlev.puzzles.akari.AkariPuzzleInfo
import com.dazzle.puzzlev.puzzles.akari.AkariRules
import com.dazzle.puzzlev.puzzles.akari.AkariSnapshot
import com.dazzle.puzzlev.puzzles.akari.AkariSolutionCache
import com.dazzle.puzzlev.puzzles.sudoku.HintKind
import com.dazzle.puzzlev.puzzles.sudoku.HintOutcome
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

data class AkariUiState(
    val loaded: Boolean = false,
    val noPuzzle: Boolean = false,
    val title: String = "Akari",
    val recordId: Long = -1,
    val seed: Long? = null,
    val hintsUsed: Int = 0,
    val performance: List<Pair<String, String>> = emptyList(),
    val details: List<Pair<String, String>> = emptyList(),
    val puzzle: AkariPuzzle? = null,
    val bulbs: List<Boolean> = emptyList(),
    /** "No bulb" dots: the player's notes (not moves). */
    val dots: List<Boolean> = emptyList(),
    /** Bulbs that light each other and numbers with too many bulbs. */
    val violations: Set<Int> = emptySet(),
    val status: String = PuzzleStatus.IN_PROGRESS,
    val moves: Int = 0,
    val elapsedMs: Long = 0,
    val message: String? = null,
    val paused: Boolean = false,
    val busy: Boolean = false,
    val hintText: String? = null,
    val hintCells: Set<Int> = emptySet(),
    val savedHints: List<SavedHint> = emptyList()
)

/** Akari game state. Mirrors [SudokuViewModel]: pause, move log, hints (background, cancellable), saved hints, win stats. */
class AkariViewModel(
    private val repo: PuzzleRepository,
    private val settings: SettingsStore
) : ViewModel() {

    private var record: PuzzleRecord? = null
    private var puzzle: AkariPuzzle? = null
    private var bulbs = BooleanArray(0)
    private var dots = BooleanArray(0)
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

    private var cache: AkariSolutionCache? = null
    private var hintJob: Job? = null
    private var busy = false
    private var lastHintKind: HintKind = HintKind.PROGRESS
    private var hintText: String? = null
    private var hintCells: Set<Int> = emptySet()
    private var hintSavable = false
    private var savedHints: List<SavedHint> = emptyList()
    private var savedHintsJob: Job? = null

    private val _ui = MutableStateFlow(AkariUiState())
    val ui: StateFlow<AkariUiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            val rec = repo.latestInProgressAkari()
            if (rec == null) {
                _ui.value = AkariUiState(loaded = true, noPuzzle = true)
            } else {
                adopt(rec)
                startTickerIfNeeded()
            }
        }
    }

    // ---- lifecycle ----

    fun onScreenStart() { visible = true; startTickerIfNeeded() }

    fun onScreenStop() {
        visible = false
        val rec = record
        if (rec != null && rec.status == PuzzleStatus.IN_PROGRESS && !paused) pause() else { stopTicker(); persist() }
    }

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

    // ---- input: tap = bulb, hold = "no bulb" dot ----

    /** Tap: puts a bulb on an empty or dotted cell, or takes the bulb off. Each is one move. */
    fun tap(cell: Int) {
        val rec = record ?: return
        val p = puzzle ?: return
        if (paused || rec.status != PuzzleStatus.IN_PROGRESS || p.black[cell]) return
        accumulate()
        clearHint()
        message = null
        if (bulbs[cell]) {
            bulbs[cell] = false
            logMove(rec, cell, 0, LoggedMove.SOURCE_PLAYER)
        } else {
            bulbs[cell] = true
            dots[cell] = false
            logMove(rec, cell, 1, LoggedMove.SOURCE_PLAYER)
        }
        record = rec.copy(moves = rec.moves + 1)
        publish()
        persist()
    }

    /** Hold: toggles a "no bulb" dot (a note, not a move). Holding a bulb removes it (one move) and leaves a dot. */
    fun hold(cell: Int) {
        val rec = record ?: return
        val p = puzzle ?: return
        if (paused || rec.status != PuzzleStatus.IN_PROGRESS || p.black[cell]) return
        accumulate()
        clearHint()
        message = null
        if (bulbs[cell]) {
            bulbs[cell] = false
            dots[cell] = true
            logMove(rec, cell, 0, LoggedMove.SOURCE_PLAYER)
            record = rec.copy(moves = rec.moves + 1)
        } else {
            dots[cell] = !dots[cell]
        }
        publish()
        persist()
    }

    fun check() {
        val rec = record ?: return
        val p = puzzle ?: return
        if (paused || rec.status != PuzzleStatus.IN_PROGRESS) return
        accumulate()
        clearHint()
        val bad = AkariRules.violations(p, bulbs)
        when {
            bad.isNotEmpty() -> message = "Something breaks a rule — highlighted in red."
            AkariRules.unlitCount(p, bulbs) > 0 -> message = "No rule broken so far, but ${AkariRules.unlitCount(p, bulbs)} cells are still dark."
            AkariRules.unsatisfiedClues(p, bulbs).isNotEmpty() -> message = "Every cell is lit, but some numbers do not match their bulbs yet."
            else -> {
                record = rec.copy(status = PuzzleStatus.SOLVED, completedAt = System.currentTimeMillis())
                message = "Solved!"
                stopTicker()
            }
        }
        publish()
        persist()
        if (record?.status == PuzzleStatus.SOLVED) buildPerformance()
    }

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

    // ---- hints ----

    fun hint(kind: HintKind) {
        val rec = record ?: return
        val p = puzzle ?: return
        val c = cache ?: return
        if (paused || rec.status != PuzzleStatus.IN_PROGRESS || busy) return
        val request = AkariHintRequest(kind, p, bulbs.copyOf(), dots.copyOf(), c, settings.solverBudgetSeconds.value)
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
                    AkariHintEngine.run(request, SearchLimits.withTimeoutMs(request.budgetSeconds * 1000L) { !isActive })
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
                if (outcome.countsAsHint) {
                    record = rec.copy(hintsUsed = rec.hintsUsed + 1)
                    accumulate()
                    repo.recordHintUseAsync(rec.id, lastHintKind.name, playtimeMs)
                }
            }
            is HintOutcome.Reveal -> {
                val cell = outcome.cell
                accumulate()
                if (outcome.digit == 1 && !bulbs[cell]) {
                    bulbs[cell] = true
                    dots[cell] = false
                    logMove(rec, cell, 1, LoggedMove.SOURCE_HINT)
                } else if (outcome.digit == 2) {
                    dots[cell] = true
                }
                hintText = outcome.text
                hintCells = setOf(cell)
                hintSavable = true
                record = rec.copy(hintsUsed = rec.hintsUsed + 1)
                repo.recordHintUseAsync(rec.id, lastHintKind.name, playtimeMs)
            }
            is HintOutcome.Replace -> {
                val cell = outcome.cell
                if (bulbs[cell]) {
                    accumulate()
                    bulbs[cell] = false
                    logMove(rec, cell, 0, LoggedMove.SOURCE_HINT)
                    if (outcome.digit == 2) dots[cell] = true
                    hintText = outcome.text
                    hintCells = setOf(cell)
                    hintSavable = true
                    record = rec.copy(hintsUsed = rec.hintsUsed + 1)
                    repo.recordHintUseAsync(rec.id, lastHintKind.name, playtimeMs)
                } else {
                    hintText = "The board changed while I was thinking, so that hint was discarded."
                    hintSavable = false
                }
            }
        }
        persist()
    }

    fun dismissHint() {
        val text = hintText
        val rec = record
        if (hintSavable && text != null && rec != null) repo.saveHintAsync(rec.id, text, hintCells)
        hintText = null
        hintCells = emptySet()
        hintSavable = false
        publish()
    }

    fun openSavedHint(hint: SavedHint) {
        if (paused || busy) return
        hintText = hint.text
        hintCells = hint.cellSet()
        hintSavable = false
        publish()
    }

    private fun clearHint() {
        hintJob?.cancel()
        hintText = null
        hintCells = emptySet()
        hintSavable = false
    }

    // ---- game lifecycle ----

    fun restart() {
        val rec = record ?: return
        viewModelScope.launch {
            accumulate()
            stopTicker()
            adopt(repo.restart(currentRecord(rec)))
            startTickerIfNeeded()
        }
    }

    fun giveUp() {
        val rec = record ?: return
        accumulate()
        stopTicker()
        clearHint()
        record = rec.copy(status = PuzzleStatus.ABANDONED)
        persist()
        publish()
    }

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
        val info = AkariPuzzleInfo.parse(rec.configJson)
        val current = AkariSnapshot.fromJson(rec.currentStateJson)
        val p = current.puzzle()
        puzzle = p
        bulbs = current.bulbArray().let { if (it.size == p.cells) it else BooleanArray(p.cells) }
        dots = current.dotArray().let { if (it.size == p.cells) it else BooleanArray(p.cells) }
        cache = AkariSolutionCache(p)
        hintJob?.cancel()
        hintText = null
        hintCells = emptySet()
        hintSavable = false
        playtimeMs = rec.playtimeMs
        details = info.details(rec.seed, rec.generatorVersion)
        performance = emptyList()
        message = null
        paused = false
        moveSeq = repo.moveCount(rec.id)
        savedHints = emptyList()
        savedHintsJob?.cancel()
        savedHintsJob = viewModelScope.launch {
            repo.savedHints(rec.id).collect { list -> savedHints = list; publish() }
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

    private fun currentRecord(base: PuzzleRecord): PuzzleRecord {
        val p = puzzle
        return base.copy(
            currentStateJson = if (p != null) AkariSnapshot.of(p, bulbs, dots).toJson() else base.currentStateJson,
            playtimeMs = playtimeMs,
            lastPlayedAt = System.currentTimeMillis()
        )
    }

    private fun persist() {
        val rec = record ?: return
        accumulate()
        val toSave = currentRecord(rec)
        record = toSave
        repo.saveAsync(toSave)
    }

    private fun publish() {
        val rec = record
        val p = puzzle
        _ui.value = AkariUiState(
            loaded = rec != null,
            recordId = rec?.id ?: -1,
            seed = rec?.seed,
            hintsUsed = rec?.hintsUsed ?: 0,
            performance = performance,
            details = details,
            puzzle = p,
            bulbs = bulbs.toList(),
            dots = dots.toList(),
            violations = if (p != null) AkariRules.violations(p, bulbs) else emptySet(),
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
        override fun <T : ViewModel> create(modelClass: Class<T>): T = AkariViewModel(repo, settings) as T
    }
}
