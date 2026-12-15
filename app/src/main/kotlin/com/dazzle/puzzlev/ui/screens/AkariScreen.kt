package com.dazzle.puzzlev.ui.screens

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dazzle.puzzlev.ui.components.AkariBoard
import com.dazzle.puzzlev.ui.formatDuration

class AkariPrefs(
    val holdMs: Int,
    val budgetSeconds: Int,
    val onHoldChange: (Int) -> Unit,
    val onBudgetChange: (Int) -> Unit
)

@Composable
fun AkariScreen(
    vm: AkariViewModel,
    prefs: AkariPrefs,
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
                holdLabel = "Hold a cell this long to place a \"no bulb\" dot (a short tap places a bulb)."
            )
            SolverSection(prefs.budgetSeconds, prefs.onBudgetChange)
        }
    ) { inner ->
        GameBody(inner, ui, vm, prefs)
    }
}

@Composable
private fun GameBody(inner: PaddingValues, ui: AkariUiState, vm: AkariViewModel, prefs: AkariPrefs) {
    val puzzle = ui.puzzle ?: return
    Box(Modifier.padding(inner).fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Time ${formatDuration(ui.elapsedMs)}", style = MaterialTheme.typography.titleMedium)
                Text("Moves ${ui.moves}", style = MaterialTheme.typography.titleMedium)
            }

            AkariBoard(
                puzzle = puzzle, bulbs = ui.bulbs, dots = ui.dots, bad = ui.violations, hintCells = ui.hintCells,
                focus = null, holdMs = prefs.holdMs, onTap = vm::tap, onHold = vm::hold
            )

            Text(text = ui.message ?: " ", color = MaterialTheme.colorScheme.onSurface)
            Text("Tap: light bulb · Hold: \"no bulb\" dot", style = MaterialTheme.typography.bodySmall)

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HintMenuButton(enabled = !ui.busy, onHint = vm::hint, modifier = Modifier.weight(1f).height(52.dp))
                Button(onClick = vm::check, enabled = !ui.busy, modifier = Modifier.weight(1f).height(52.dp)) { Text("Check") }
            }
            if (ui.busy || ui.hintText != null) Box(Modifier.height(140.dp))
        }
        HintPopup(
            busy = ui.busy, text = ui.hintText, budgetSeconds = prefs.budgetSeconds,
            onCancel = vm::cancelHint, onDismiss = vm::dismissHint
        )
    }
}
