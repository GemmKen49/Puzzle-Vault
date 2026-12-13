package com.dazzle.puzzlev.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dazzle.puzzlev.core.PuzzleCatalog
import com.dazzle.puzzlev.core.PuzzleRepository
import com.dazzle.puzzlev.core.db.PuzzleRecord
import com.dazzle.puzzlev.core.db.PuzzleStatus
import com.dazzle.puzzlev.core.review.LoggedMove
import com.dazzle.puzzlev.core.review.MoveReplay
import com.dazzle.puzzlev.puzzles.sudoku.SudokuLayout
import com.dazzle.puzzlev.puzzles.sudoku.SudokuPuzzleInfo
import com.dazzle.puzzlev.puzzles.sudoku.SudokuSnapshot
import com.dazzle.puzzlev.puzzles.sudoku.SudokuSpec
import com.dazzle.puzzlev.ui.formatDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ReviewRow(val text: String, val time: String)

data class ReviewUiState(
    val loading: Boolean = true,
    val notFound: Boolean = false,
    val title: String = "Game review",
    val layout: SudokuLayout = SudokuLayout.CLASSIC,
    val symbols: String = "123456789",
    val givens: List<Boolean> = List(81) { false },
    /** The board after [index] moves. */
    val cells: List<Int> = List(81) { 0 },
    /** The cell changed by the move at [index] (null at the start position). */
    val lastCell: Int? = null,
    val index: Int = 0,
    val total: Int = 0,
    val rows: List<ReviewRow> = emptyList(),
    val position: String = "",
    val gameInfo: List<Pair<String, String>> = emptyList(),
    val performance: List<Pair<String, String>> = emptyList()
)

/** Replays a finished or saved game move by move. Read-only. */
class ReviewViewModel(private val repo: PuzzleRepository, private val recordId: Long) : ViewModel() {

    private var moves: List<LoggedMove> = emptyList()
    private var start = IntArray(81)
    private var base = ReviewUiState()

    private val _ui = MutableStateFlow(ReviewUiState())
    val ui: StateFlow<ReviewUiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            val rec = repo.record(recordId)
            if (rec == null) {
                _ui.value = ReviewUiState(loading = false, notFound = true)
                return@launch
            }
            moves = repo.moves(recordId)
            val info = SudokuPuzzleInfo.parse(rec.configJson)
            start = SudokuSnapshot.fromJson(rec.startStateJson).toIntArray()
            val spec = info.spec().takeIf { it.cells == start.size }
                ?: SudokuSpec(SudokuSpec.SIZES.firstOrNull { it * it == start.size } ?: 9)
            val layout = SudokuLayout.of(spec)
            val symbols = info.symbolString().takeIf { it.length == layout.size } ?: "123456789".take(layout.size)
            val rows = moves.map { ReviewRow(MoveReplay.describe(it, layout.size, symbols), MoveReplay.clock(it.elapsedMs)) }

            base = ReviewUiState(
                loading = false,
                title = "${PuzzleCatalog.nameOf(rec.typeId)} review",
                layout = layout,
                symbols = symbols,
                givens = start.map { it != 0 },
                total = moves.size,
                rows = rows,
                gameInfo = listOf("Puzzle" to PuzzleCatalog.nameOf(rec.typeId)) + info.details(rec.seed, rec.generatorVersion),
                performance = performance(rec, moves)
            )
            // Open at the final position, like the end of a match.
            goTo(moves.size)
        }
    }

    fun goTo(index: Int) {
        val i = index.coerceIn(0, moves.size)
        val grid = MoveReplay.gridAt(start, moves, i)
        _ui.value = base.copy(
            cells = grid.toList(),
            index = i,
            lastCell = if (i == 0) null else moves[i - 1].cell,
            position = when {
                moves.isEmpty() -> "No moves were recorded for this game."
                i == 0 -> "Start position"
                else -> "Move $i of ${moves.size} · took ${MoveReplay.clock(MoveReplay.timeTaken(moves, i - 1))}"
            }
        )
    }

    fun next() = goTo(_ui.value.index + 1)
    fun prev() = goTo(_ui.value.index - 1)

    private fun performance(rec: PuzzleRecord, moves: List<LoggedMove>): List<Pair<String, String>> {
        val rows = mutableListOf<Pair<String, String>>()
        rows += "Result" to statusLabel(rec.status)
        rows += "Play time" to MoveReplay.clock(rec.playtimeMs)
        rows += "Moves" to rec.moves.toString()
        rows += "Hints used" to rec.hintsUsed.toString()
        rows += "Started" to formatDate(rec.createdAt)
        if (rec.status == PuzzleStatus.SOLVED && rec.completedAt != null) rows += "Finished" to formatDate(rec.completedAt)
        else rows += "Last played" to formatDate(rec.lastPlayedAt)
        if (moves.isEmpty()) {
            rows += "Move log" to "None (this game was played before move logging existed)"
        } else {
            rows += "Logged moves" to moves.size.toString()
            rows += "Erases" to moves.count { it.digit == 0 }.toString()
            rows += "Hint reveals" to moves.count { it.isHint }.toString()
            rows += "Time to first move" to MoveReplay.clock(moves.first().elapsedMs)
            val gaps = moves.indices.map { MoveReplay.timeTaken(moves, it) }
            rows += "Average time per move" to MoveReplay.clock(gaps.average().toLong())
            rows += "Longest gap between moves" to MoveReplay.clock(gaps.max())
        }
        return rows
    }

    class Factory(private val repo: PuzzleRepository, private val recordId: Long) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = ReviewViewModel(repo, recordId) as T
    }
}
