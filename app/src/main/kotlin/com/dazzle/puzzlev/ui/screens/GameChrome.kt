package com.dazzle.puzzlev.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.dazzle.puzzlev.R
import com.dazzle.puzzlev.core.SettingsStore
import com.dazzle.puzzlev.core.db.PuzzleStatus
import com.dazzle.puzzlev.core.db.SavedHint
import com.dazzle.puzzlev.puzzles.sudoku.HintKind
import com.dazzle.puzzlev.ui.components.AppIcon
import com.dazzle.puzzlev.ui.components.IconTextButton
import com.dazzle.puzzlev.ui.components.SecureWindow
import com.dazzle.puzzlev.ui.formatDuration

/** What the shared game frame needs to know about the running game. */
class GameChromeState(
    val title: String,
    val loaded: Boolean,
    val noPuzzle: Boolean,
    val paused: Boolean,
    val status: String,
    val recordId: Long,
    val seed: Long?,
    val elapsedMs: Long,
    val moves: Int,
    val hintsUsed: Int,
    val details: List<Pair<String, String>>,
    val performance: List<Pair<String, String>>,
    val savedHints: List<SavedHint>
)

class GameChromeActions(
    val onScreenStart: () -> Unit,
    val onScreenStop: () -> Unit,
    val pause: () -> Unit,
    val resume: () -> Unit,
    val restart: () -> Unit,
    val giveUp: () -> Unit,
    val saveAndQuit: () -> Unit,
    val openSavedHint: (SavedHint) -> Unit,
    val onHome: () -> Unit,
    val onNewGame: () -> Unit,
    val onReview: (Long) -> Unit
)

private enum class Confirm { NEW_GAME, RESTART, GIVE_UP, SAVE_QUIT }

/**
 * Everything every puzzle screen shares: secure window, pause on leaving, back = pause menu, top bar
 * (saved hints, centered name, pause), pause menu, win screen and all pop-ups.
 * The puzzle itself is drawn by [body], which is only shown while the game is running.
 */
@Composable
fun GameChrome(
    state: GameChromeState,
    actions: GameChromeActions,
    settingsContent: @Composable ColumnScope.() -> Unit,
    body: @Composable (PaddingValues) -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    var showDetails by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showSavedHints by rememberSaveable { mutableStateOf(false) }
    var showWinDetails by rememberSaveable { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<Confirm?>(null) }

    // No screenshots, screen recording or recent-apps preview while a puzzle is open.
    SecureWindow()

    // Leaving the app or this screen pauses the game (the clock stops and the board is hidden).
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> actions.onScreenStart()
                Lifecycle.Event.ON_STOP -> actions.onScreenStop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            actions.onScreenStop()
        }
    }

    // Back opens the pause menu instead of leaving the game by accident.
    BackHandler(enabled = !state.noPuzzle) { if (state.paused) actions.resume() else actions.pause() }

    val playable = state.loaded && !state.noPuzzle
    val solved = state.status == PuzzleStatus.SOLVED
    GameScaffold(
        title = state.title,
        onTitleClick = if (playable && !state.paused && !solved) ({ actions.pause(); showDetails = true }) else null,
        leading = {
            if (playable && !solved) {
                IconButton(
                    enabled = !state.paused,
                    onClick = {
                        if (state.savedHints.isEmpty()) Toast.makeText(context, "No saved hints", Toast.LENGTH_SHORT).show()
                        else showSavedHints = true
                    }
                ) {
                    BadgedBox(badge = { if (state.savedHints.isNotEmpty()) Badge { Text(state.savedHints.size.toString()) } }) {
                        AppIcon(R.drawable.ic_bulb, size = 24)
                    }
                }
            }
        },
        trailing = {
            if (playable) {
                IconButton(onClick = { if (state.paused) actions.resume() else actions.pause() }) {
                    AppIcon(if (state.paused) R.drawable.ic_play else R.drawable.ic_pause, size = 24)
                }
            }
        }
    ) { inner ->
        when {
            state.noPuzzle -> Column(Modifier.padding(inner).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("No puzzle in progress.")
                IconTextButton("New game", R.drawable.ic_plus, actions.onNewGame, filled = true)
                IconTextButton("Home", R.drawable.ic_home, actions.onHome)
            }
            state.paused -> PauseMenu(
                inner = inner,
                inProgress = state.status == PuzzleStatus.IN_PROGRESS,
                onResume = actions.resume,
                onNewGame = { confirm = Confirm.NEW_GAME },
                onRestart = { confirm = Confirm.RESTART },
                onSettings = { showSettings = true },
                onGiveUp = { confirm = Confirm.GIVE_UP },
                onSaveQuit = { confirm = Confirm.SAVE_QUIT },
                onHome = actions.onHome
            )
            solved -> WinScreen(
                inner = inner,
                state = state,
                onNewGame = actions.onNewGame,
                onReview = { actions.onReview(state.recordId) },
                onHome = actions.onHome,
                onRetry = actions.restart,
                onShowDetails = { showWinDetails = true }
            )
            else -> body(inner)
        }
    }

    // ---- pop-ups ----

    if (showDetails) {
        AlertDialog(
            onDismissRequest = { showDetails = false; actions.resume() },
            confirmButton = { TextButton(onClick = { showDetails = false; actions.resume() }) { Text("Close") } },
            title = { Text("Game details") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((label, value) in state.details) DetailLine(label, value)
                }
            }
        )
    }

    if (showWinDetails) {
        AlertDialog(
            onDismissRequest = { showWinDetails = false },
            confirmButton = { TextButton(onClick = { showWinDetails = false }) { Text("Close") } },
            title = { Text("Game stats") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Game", style = MaterialTheme.typography.titleSmall)
                    for ((label, value) in state.details) DetailLine(label, value)
                    Text("Performance", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                    if (state.performance.isEmpty()) Text("Loading…", style = MaterialTheme.typography.bodySmall)
                    for ((label, value) in state.performance) DetailLine(label, value)
                }
            }
        )
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            confirmButton = { TextButton(onClick = { showSettings = false }) { Text("Close") } },
            title = { Text("Settings") },
            text = { Column(Modifier.verticalScroll(rememberScrollState()), content = settingsContent) }
        )
    }

    if (showSavedHints) {
        AlertDialog(
            onDismissRequest = { showSavedHints = false },
            confirmButton = { TextButton(onClick = { showSavedHints = false }) { Text("Close") } },
            title = { Text("Saved hints") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Tap one to show it again.", style = MaterialTheme.typography.bodySmall)
                    for (h in state.savedHints) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth().clickable { showSavedHints = false; actions.openSavedHint(h) }
                        ) {
                            Text(h.text, modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                    }
                }
            }
        )
    }

    confirm?.let { action ->
        val (title, body) = when (action) {
            Confirm.NEW_GAME -> "Start a new game?" to "You will go to the setup screen. An unfinished game is only marked as abandoned once a new puzzle is actually created."
            Confirm.RESTART -> "Restart this puzzle?" to "This attempt is marked as abandoned and the same puzzle starts again from the beginning."
            Confirm.GIVE_UP -> "Give up?" to "The game ends and counts as abandoned. You can still review it in Statistics."
            Confirm.SAVE_QUIT -> "Save & quit?" to "Your progress is saved. You can resume this game from Home."
        }
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(title) },
            text = { Text(body) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    when (action) {
                        Confirm.NEW_GAME -> actions.onNewGame()
                        Confirm.RESTART -> actions.restart()
                        Confirm.GIVE_UP -> { actions.giveUp(); actions.onHome() }
                        Confirm.SAVE_QUIT -> { actions.saveAndQuit(); actions.onHome() }
                    }
                }) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun PauseMenu(
    inner: PaddingValues,
    inProgress: Boolean,
    onResume: () -> Unit,
    onNewGame: () -> Unit,
    onRestart: () -> Unit,
    onSettings: () -> Unit,
    onGiveUp: () -> Unit,
    onSaveQuit: () -> Unit,
    onHome: () -> Unit
) {
    Column(
        modifier = Modifier.padding(inner).fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Paused", style = MaterialTheme.typography.headlineSmall)
        Text("The board is hidden and the clock is stopped.", style = MaterialTheme.typography.bodySmall)
        val width = Modifier.fillMaxWidth().widthIn(max = 360.dp)
        IconTextButton("Resume", R.drawable.ic_play, onResume, width, filled = true)
        IconTextButton("New game", R.drawable.ic_plus, onNewGame, width)
        IconTextButton("Restart", R.drawable.ic_restart, onRestart, width)
        IconTextButton("Settings", R.drawable.ic_settings, onSettings, width)
        if (inProgress) {
            IconTextButton("Give up", R.drawable.ic_flag, onGiveUp, width)
            IconTextButton("Save & quit", R.drawable.ic_save, onSaveQuit, width)
        } else {
            IconTextButton("Home", R.drawable.ic_home, onHome, width)
        }
    }
}

/** Shown in place of the board when the puzzle is solved. */
@Composable
private fun WinScreen(
    inner: PaddingValues,
    state: GameChromeState,
    onNewGame: () -> Unit,
    onReview: () -> Unit,
    onHome: () -> Unit,
    onRetry: () -> Unit,
    onShowDetails: () -> Unit
) {
    Column(
        modifier = Modifier.padding(inner).fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            "Solved!",
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 8.dp)
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(state.title, style = MaterialTheme.typography.titleLarge)
            Text(state.seed?.let { "Seed $it" } ?: "Built-in puzzle", style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onShowDetails) { Text("Show more details") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            WinStat("Total time", formatDuration(state.elapsedMs))
            WinStat("Total moves", state.moves.toString())
            WinStat("Hints used", state.hintsUsed.toString())
        }
        val width = Modifier.fillMaxWidth().widthIn(max = 420.dp)
        Row(width, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTextButton("New game", R.drawable.ic_plus, onNewGame, Modifier.weight(1f), filled = true)
            IconTextButton("Review game", R.drawable.ic_list, onReview, Modifier.weight(1f))
        }
        Row(width, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTextButton("Home", R.drawable.ic_home, onHome, Modifier.weight(1f))
            // small retry: plays the same puzzle again from the start
            FilledTonalIconButton(onClick = onRetry) { AppIcon(R.drawable.ic_restart, size = 24) }
        }
    }
}

@Composable
private fun WinStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun DetailLine(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
    }
}

// ---- pieces shared by the puzzle screens ----

/** Hint button with its menu of hint types. */
@Composable
fun HintMenuButton(enabled: Boolean, onHint: (HintKind) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, enabled = enabled, modifier = Modifier.fillMaxSize()) { Text("Hint ▾") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val solving = listOf(
                "Progress check" to HintKind.PROGRESS,
                "Highlight a forced cell" to HintKind.FORCED_CELL,
                "Reveal a forced value" to HintKind.REVEAL,
                "Technique hint" to HintKind.TECHNIQUE,
                "Highlight a wrong cell" to HintKind.WRONG_CELL,
                "Fix a wrong cell" to HintKind.FIX_WRONG
            )
            for ((label, kind) in solving) DropdownMenuItem(text = { Text(label) }, onClick = { open = false; onHint(kind) })
            HorizontalDivider()
            DropdownMenuItem(text = { Text("Count solutions (starting puzzle)") }, onClick = { open = false; onHint(HintKind.COUNT) })
        }
    }
}

/** Hint pop-up shown over the bottom of the screen (never over the board). */
@Composable
fun BoxScope.HintPopup(
    busy: Boolean,
    text: String?,
    budgetSeconds: Int,
    onCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!busy && text == null) return
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.large,
        shadowElevation = 6.dp,
        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (busy) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.padding(4.dp))
                    Text("Thinking (up to $budgetSeconds s)…", modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = onCancel) { Text("Cancel") }
                }
            } else {
                Text(text ?: "", color = MaterialTheme.colorScheme.onSecondaryContainer)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Dismiss") }
                }
            }
        }
    }
}

@Composable
fun CollapsibleHeader(title: String, expanded: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(if (expanded) "▾" else "▸", style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(label, modifier = Modifier.padding(start = 12.dp))
    }
}

/** Accessibility section: [content] holds the puzzle-specific options; the hold-time slider is always there. */
@Composable
fun ColumnScope.AccessibilitySection(
    holdMs: Int,
    onHoldChange: (Int) -> Unit,
    holdLabel: String,
    content: @Composable ColumnScope.() -> Unit = {}
) {
    var open by rememberSaveable { mutableStateOf(false) }
    CollapsibleHeader("Accessibility", open) { open = !open }
    if (open) {
        content()
        Text("Hold time: $holdMs ms", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp))
        Slider(
            value = holdMs.toFloat(),
            onValueChange = { onHoldChange(it.toInt()) },
            valueRange = SettingsStore.MIN_HOLD_MS.toFloat()..SettingsStore.MAX_HOLD_MS.toFloat(),
            steps = (SettingsStore.MAX_HOLD_MS - SettingsStore.MIN_HOLD_MS) / 10 - 1
        )
        Text(holdLabel, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun ColumnScope.SolverSection(budgetSeconds: Int, onBudgetChange: (Int) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    HorizontalDivider()
    CollapsibleHeader("Solver", open) { open = !open }
    if (open) {
        Text("Time limit for hints: $budgetSeconds s", style = MaterialTheme.typography.bodyLarge)
        Slider(
            value = budgetSeconds.toFloat(),
            onValueChange = { onBudgetChange(it.toInt()) },
            valueRange = SettingsStore.MIN_BUDGET_SECONDS.toFloat()..SettingsStore.MAX_BUDGET_SECONDS.toFloat(),
            steps = SettingsStore.MAX_BUDGET_SECONDS - SettingsStore.MIN_BUDGET_SECONDS - 1
        )
        Text(
            "If a hint needs longer, it stops and says it could not decide. That never means a move is wrong.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}
