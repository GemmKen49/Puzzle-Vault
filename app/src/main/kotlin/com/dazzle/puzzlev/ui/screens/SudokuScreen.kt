package com.dazzle.puzzlev.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dazzle.puzzlev.core.db.PuzzleStatus
import com.dazzle.puzzlev.core.review.MoveReplay
import com.dazzle.puzzlev.ui.components.SudokuBoard
import com.dazzle.puzzlev.ui.components.tapOrHold
import com.dazzle.puzzlev.ui.formatDuration

/** Settings that only change how Sudoku is played. */
class SudokuPrefs(
    val highlightSame: Boolean,
    val numberCounter: Boolean,
    val autoClearNotes: Boolean,
    val holdMs: Int,
    val budgetSeconds: Int,
    val onHighlightSameChange: (Boolean) -> Unit,
    val onNumberCounterChange: (Boolean) -> Unit,
    val onAutoClearNotesChange: (Boolean) -> Unit,
    val onHoldChange: (Int) -> Unit,
    val onBudgetChange: (Int) -> Unit
)

@Composable
fun SudokuScreen(
    vm: SudokuViewModel,
    prefs: SudokuPrefs,
    onHome: () -> Unit,
    onNewGame: () -> Unit,
    onReview: (Long) -> Unit
) {
    val ui by vm.ui.collectAsStateWithLifecycle()

    GameChrome(
        state = GameChromeState(
            title = ui.title, loaded = ui.loaded, noPuzzle = ui.noPuzzle, paused = ui.paused, status = ui.status,
            recordId = ui.recordId, seed = ui.seed, elapsedMs = ui.elapsedMs, moves = ui.moves, hintsUsed = ui.hintsUsed,
            details = ui.details, performance = ui.performance, savedHints = ui.savedHints
        ),
        actions = GameChromeActions(
            onScreenStart = vm::onScreenStart, onScreenStop = vm::onScreenStop, pause = vm::pause, resume = vm::resume,
            restart = vm::restart, giveUp = vm::giveUp, saveAndQuit = vm::saveAndQuit, openSavedHint = vm::openSavedHint,
            onHome = onHome, onNewGame = onNewGame, onReview = onReview
        ),
        settingsContent = {
            AccessibilitySection(
                holdMs = prefs.holdMs,
                onHoldChange = prefs.onHoldChange,
                holdLabel = "Hold a number button this long to add a pencil mark to the selected cell (a short tap places the number)."
            ) {
                CheckRow("Highlight same numbers", prefs.highlightSame, prefs.onHighlightSameChange)
                CheckRow("Number counter (how many of each number are left)", prefs.numberCounter, prefs.onNumberCounterChange)
                CheckRow(
                    "Clear pencil marks automatically (placing a number removes it from the marks of its row, column and box)",
                    prefs.autoClearNotes, prefs.onAutoClearNotesChange
                )
            }
            SolverSection(prefs.budgetSeconds, prefs.onBudgetChange)
        }
    ) { inner ->
        GameBody(inner, ui, vm, prefs)
    }
}

@Composable
private fun GameBody(inner: PaddingValues, ui: SudokuUiState, vm: SudokuViewModel, prefs: SudokuPrefs) {
    Box(Modifier.padding(inner).fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Time ${formatDuration(ui.elapsedMs)}", style = MaterialTheme.typography.titleMedium)
                Text("Moves ${ui.moves}", style = MaterialTheme.typography.titleMedium)
            }

            SudokuBoard(
                layout = ui.layout, symbols = ui.symbols, cells = ui.cells, givens = ui.givens,
                selected = ui.selected, conflicts = ui.conflicts, hintCells = ui.hintCells,
                highlightSame = prefs.highlightSame, onSelect = vm::select, notes = ui.notes
            )

            Text(text = ui.message ?: " ", color = MaterialTheme.colorScheme.onSurface)

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Keypad(ui, prefs, onDigit = vm::input, onNote = vm::toggleNote, modifier = Modifier.weight(3f))
                Column(Modifier.weight(1.4f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = { vm.input(0) },
                        modifier = Modifier.fillMaxWidth().height(KEY_HEIGHT)
                    ) { Text("Erase") }
                    HintMenuButton(
                        enabled = !ui.busy,
                        onHint = vm::hint,
                        modifier = Modifier.fillMaxWidth().height(KEY_HEIGHT)
                    )
                    Button(
                        onClick = vm::check,
                        enabled = !ui.busy,
                        modifier = Modifier.fillMaxWidth().height(KEY_HEIGHT)
                    ) { Text("Check") }
                }
            }
            // Room for the hint pop-up so it never hides the last controls permanently.
            if (ui.busy || ui.hintText != null) Box(Modifier.height(140.dp))
        }

        // Hint pop-up: over the bottom of the screen, never over the grid.
        HintPopup(
            busy = ui.busy, text = ui.hintText, budgetSeconds = prefs.budgetSeconds,
            onCancel = vm::cancelHint, onDismiss = vm::dismissHint
        )
    }
}

private val KEY_HEIGHT = 52.dp

/**
 * Digit buttons laid out like the box: 2x2 for 4x4, 3x2 for 6x6, 3x3 for 9x9, filling row by row.
 * Tap places the number; holding adds a pencil mark.
 */
@Composable
private fun Keypad(
    ui: SudokuUiState,
    prefs: SudokuPrefs,
    onDigit: (Int) -> Unit,
    onNote: (Int) -> Unit,
    modifier: Modifier
) {
    val n = ui.layout.size
    val columns = MoveReplay.padColumns(n, ui.layout.boxCols)
    val placed = IntArray(n + 1)
    for (v in ui.cells) if (v in 1..n) placed[v]++

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (rowDigits in (1..n).chunked(columns)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (d in rowDigits) {
                    KeyCap(
                        label = ui.symbols.getOrNull(d - 1)?.toString() ?: d.toString(),
                        badge = if (prefs.numberCounter) n - placed[d] else null,
                        holdMs = prefs.holdMs,
                        modifier = Modifier.weight(1f),
                        onTap = { onDigit(d) },
                        onHold = { onNote(d) }
                    )
                }
            }
        }
    }
}

/** A key that distinguishes a tap from a hold. [badge] is the small remaining-count number at the top-right; hidden when null or not positive. */
@Composable
private fun KeyCap(label: String, badge: Int?, holdMs: Int, modifier: Modifier, onTap: () -> Unit, onHold: () -> Unit) {
    Box(
        modifier
            .height(KEY_HEIGHT)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .tapOrHold(enabled = true, holdMs = holdMs, onTap = onTap, onHold = onHold),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 20.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSecondaryContainer)
        if (badge != null && badge > 0) {
            Text(
                text = badge.toString(),
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 3.dp, end = 6.dp)
            )
        }
    }
}
