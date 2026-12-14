package com.dazzle.puzzlev.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dazzle.puzzlev.R
import com.dazzle.puzzlev.core.SettingsStore
import com.dazzle.puzzlev.core.db.PuzzleStatus
import com.dazzle.puzzlev.core.review.MoveReplay
import com.dazzle.puzzlev.puzzles.sudoku.HintKind
import com.dazzle.puzzlev.ui.components.AppIcon
import com.dazzle.puzzlev.ui.components.IconTextButton
import com.dazzle.puzzlev.ui.components.SecureWindow
import com.dazzle.puzzlev.ui.components.SudokuBoard
import com.dazzle.puzzlev.ui.formatDuration

private enum class Confirm { NEW_GAME, RESTART, GIVE_UP, SAVE_QUIT }

@Composable
fun SudokuScreen(
    vm: SudokuViewModel,
    highlightSame: Boolean,
    numberCounter: Boolean,
    onHighlightSameChange: (Boolean) -> Unit,
    onNumberCounterChange: (Boolean) -> Unit,
    budgetSeconds: Int,
    onBudgetChange: (Int) -> Unit,
    onHome: () -> Unit,
    onNewGame: () -> Unit,
    onReview: (Long) -> Unit
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    var showDetails by rememberSaveable { mutableStateOf(false) }
    var showOptions by rememberSaveable { mutableStateOf(false) }
    var showSavedHints by rememberSaveable { mutableStateOf(false) }
    var showWinDetails by rememberSaveable { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<Confirm?>(null) }

    // No screenshots, screen recording or recent-apps preview while a puzzle is open.
    SecureWindow()

    // Leaving the app or this screen pauses the game (the clock stops and the board is hidden).
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> vm.onScreenStart()
                Lifecycle.Event.ON_STOP -> vm.onScreenStop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            vm.onScreenStop()
        }
    }

    // Back opens the pause menu instead of leaving the game by accident.
    BackHandler(enabled = !ui.noPuzzle) { if (ui.paused) vm.resume() else vm.pause() }

    val playable = ui.loaded && !ui.noPuzzle
    val solved = ui.status == PuzzleStatus.SOLVED
    GameScaffold(
        title = ui.title,
        onTitleClick = if (playable && !ui.paused && !solved) ({ vm.pause(); showDetails = true }) else null,
        leading = {
            if (playable && !solved) {
                IconButton(
                    enabled = !ui.paused,
                    onClick = {
                        if (ui.savedHints.isEmpty()) {
                            Toast.makeText(context, "No saved hints", Toast.LENGTH_SHORT).show()
                        } else {
                            showSavedHints = true
                        }
                    }
                ) {
                    BadgedBox(badge = { if (ui.savedHints.isNotEmpty()) Badge { Text(ui.savedHints.size.toString()) } }) {
                        AppIcon(R.drawable.ic_bulb, size = 24)
                    }
                }
            }
        },
        trailing = {
            if (playable) {
                IconButton(onClick = { if (ui.paused) vm.resume() else vm.pause() }) {
                    AppIcon(if (ui.paused) R.drawable.ic_play else R.drawable.ic_pause, size = 24)
                }
            }
        }
    ) { inner ->
        when {
            ui.noPuzzle -> Column(
                Modifier.padding(inner).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("No puzzle in progress.")
                IconTextButton("New game", R.drawable.ic_plus, onNewGame, filled = true)
                IconTextButton("Home", R.drawable.ic_home, onHome)
            }
            ui.paused -> PauseMenu(
                inner = inner,
                inProgress = ui.status == PuzzleStatus.IN_PROGRESS,
                onResume = vm::resume,
                onNewGame = { confirm = Confirm.NEW_GAME },
                onRestart = { confirm = Confirm.RESTART },
                onSettings = { showOptions = true },
                onGiveUp = { confirm = Confirm.GIVE_UP },
                onSaveQuit = { confirm = Confirm.SAVE_QUIT },
                onHome = onHome
            )
            solved -> WinScreen(
                inner = inner,
                ui = ui,
                onNewGame = onNewGame,
                onReview = { onReview(ui.recordId) },
                onHome = onHome,
                onRetry = vm::restart,
                onShowDetails = { showWinDetails = true }
            )
            else -> GameBody(
                inner = inner,
                ui = ui,
                vm = vm,
                highlightSame = highlightSame,
                numberCounter = numberCounter,
                budgetSeconds = budgetSeconds
            )
        }
    }

    // ---- pop-ups ----

    if (showDetails) {
        AlertDialog(
            onDismissRequest = { showDetails = false; vm.resume() },
            confirmButton = { TextButton(onClick = { showDetails = false; vm.resume() }) { Text("Close") } },
            title = { Text("Game details") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((label, value) in ui.details) DetailLine(label, value)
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
                    for ((label, value) in ui.details) DetailLine(label, value)
                    Text("Performance", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                    if (ui.performance.isEmpty()) Text("Loading…", style = MaterialTheme.typography.bodySmall)
                    for ((label, value) in ui.performance) DetailLine(label, value)
                }
            }
        )
    }

    if (showOptions) {
        OptionsDialog(
            highlightSame = highlightSame,
            numberCounter = numberCounter,
            onHighlightSameChange = onHighlightSameChange,
            onNumberCounterChange = onNumberCounterChange,
            budgetSeconds = budgetSeconds,
            onBudgetChange = onBudgetChange,
            onDismiss = { showOptions = false }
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
                    for (h in ui.savedHints) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth().clickable { showSavedHints = false; vm.openSavedHint(h) }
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
            Confirm.NEW_GAME -> "Start a new game?" to "You will go to the New Sudoku screen. An unfinished game is only marked as abandoned once a new puzzle is actually created."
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
                        Confirm.NEW_GAME -> onNewGame()
                        Confirm.RESTART -> vm.restart()
                        Confirm.GIVE_UP -> { vm.giveUp(); onHome() }
                        Confirm.SAVE_QUIT -> { vm.saveAndQuit(); onHome() }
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
        modifier = Modifier
            .padding(inner)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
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

@Composable
private fun GameBody(
    inner: PaddingValues,
    ui: SudokuUiState,
    vm: SudokuViewModel,
    highlightSame: Boolean,
    numberCounter: Boolean,
    budgetSeconds: Int
) {
    val finished = ui.status == PuzzleStatus.SOLVED
    Box(Modifier.padding(inner).fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Time ${formatDuration(ui.elapsedMs)}", style = MaterialTheme.typography.titleMedium)
                Text("Moves ${ui.moves}", style = MaterialTheme.typography.titleMedium)
            }

            SudokuBoard(
                layout = ui.layout, symbols = ui.symbols, cells = ui.cells, givens = ui.givens,
                selected = ui.selected, conflicts = ui.conflicts, hintCells = ui.hintCells,
                highlightSame = highlightSame, onSelect = vm::select
            )

            Text(
                text = when {
                    finished -> "Solved in ${formatDuration(ui.elapsedMs)} with ${ui.moves} moves."
                    else -> ui.message ?: " "
                },
                color = if (finished) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Keypad(ui, enabled = !finished, showCounter = numberCounter, onDigit = vm::input, modifier = Modifier.weight(3f))
                Column(Modifier.weight(1.4f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = { vm.input(0) },
                        enabled = !finished,
                        modifier = Modifier.fillMaxWidth().height(KEY_HEIGHT)
                    ) { Text("Erase") }
                    HintMenuButton(
                        enabled = !finished && !ui.busy,
                        onHint = vm::hint,
                        modifier = Modifier.fillMaxWidth().height(KEY_HEIGHT)
                    )
                    Button(
                        onClick = vm::check,
                        enabled = !finished && !ui.busy,
                        modifier = Modifier.fillMaxWidth().height(KEY_HEIGHT)
                    ) { Text("Check") }
                }
            }

            // Room for the hint pop-up so it never hides the last controls permanently.
            if (ui.busy || ui.hintText != null) Box(Modifier.height(140.dp))
        }

        // Hint pop-up: over the bottom of the screen, never over the grid.
        if (ui.busy || ui.hintText != null) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = MaterialTheme.shapes.large,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (ui.busy) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            CircularProgressIndicator(modifier = Modifier.padding(4.dp))
                            Text("Thinking (up to $budgetSeconds s)…", modifier = Modifier.weight(1f))
                            OutlinedButton(onClick = vm::cancelHint) { Text("Cancel") }
                        }
                    } else {
                        Text(ui.hintText ?: "", color = MaterialTheme.colorScheme.onSecondaryContainer)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = vm::dismissHint) { Text("Dismiss") }
                        }
                    }
                }
            }
        }
    }
}

/** Shown in place of the board when the puzzle is solved. */
@Composable
private fun WinScreen(
    inner: PaddingValues,
    ui: SudokuUiState,
    onNewGame: () -> Unit,
    onReview: () -> Unit,
    onHome: () -> Unit,
    onRetry: () -> Unit,
    onShowDetails: () -> Unit
) {
    Column(
        modifier = Modifier
            .padding(inner)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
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

        // game name and seed, with the full stats one tap away
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(ui.title, style = MaterialTheme.typography.titleLarge)
            Text(
                ui.seed?.let { "Seed $it" } ?: "Built-in puzzle",
                style = MaterialTheme.typography.bodyMedium
            )
            TextButton(onClick = onShowDetails) { Text("Show more details") }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            WinStat("Total time", formatDuration(ui.elapsedMs))
            WinStat("Total moves", ui.moves.toString())
            WinStat("Hints used", ui.hintsUsed.toString())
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
private fun DetailLine(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
    }
}

private val KEY_HEIGHT = 52.dp

/** Digit buttons laid out like the box: 2x2 for 4x4, 3x2 for 6x6, 3x3 for 9x9, filling row by row. */
@Composable
private fun Keypad(ui: SudokuUiState, enabled: Boolean, showCounter: Boolean, onDigit: (Int) -> Unit, modifier: Modifier) {
    val n = ui.layout.size
    val columns = MoveReplay.padColumns(n, ui.layout.boxCols)
    val placed = IntArray(n + 1)
    for (v in ui.cells) if (v in 1..n) placed[v]++

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (rowDigits in (1..n).chunked(columns)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (d in rowDigits) {
                    KeyButton(
                        label = ui.symbols.getOrNull(d - 1)?.toString() ?: d.toString(),
                        badge = if (showCounter) n - placed[d] else null,
                        enabled = enabled,
                        modifier = Modifier.weight(1f)
                    ) { onDigit(d) }
                }
            }
        }
    }
}

/** [badge] is the small remaining-count number at the top-right corner; hidden when null or not positive. */
@Composable
private fun KeyButton(label: String, badge: Int?, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.height(KEY_HEIGHT)) {
        FilledTonalButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(0.dp)
        ) { Text(label, maxLines = 1, fontSize = 20.sp) }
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

/** Hint button with its menu of hint types. */
@Composable
private fun HintMenuButton(enabled: Boolean, onHint: (HintKind) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, enabled = enabled, modifier = Modifier.fillMaxSize()) {
            Text("Hint ▾")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val solving = listOf(
                "Progress check" to HintKind.PROGRESS,
                "Highlight a forced cell" to HintKind.FORCED_CELL,
                "Reveal a forced value" to HintKind.REVEAL,
                "Technique hint" to HintKind.TECHNIQUE
            )
            for ((label, kind) in solving) {
                DropdownMenuItem(text = { Text(label) }, onClick = { open = false; onHint(kind) })
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text("Count solutions (starting puzzle)") },
                onClick = { open = false; onHint(HintKind.COUNT) }
            )
        }
    }
}

/** Options pop-up (opened from the pause menu): collapsible Accessibility and Solver sections. */
@Composable
private fun OptionsDialog(
    highlightSame: Boolean,
    numberCounter: Boolean,
    onHighlightSameChange: (Boolean) -> Unit,
    onNumberCounterChange: (Boolean) -> Unit,
    budgetSeconds: Int,
    onBudgetChange: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var accessibilityOpen by rememberSaveable { mutableStateOf(false) }
    var solverOpen by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        title = { Text("Settings") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                CollapsibleHeader("Accessibility", accessibilityOpen) { accessibilityOpen = !accessibilityOpen }
                if (accessibilityOpen) {
                    CheckRow("Highlight same numbers", highlightSame, onHighlightSameChange)
                    CheckRow("Number counter (how many of each number are left)", numberCounter, onNumberCounterChange)
                }
                HorizontalDivider()
                CollapsibleHeader("Solver", solverOpen) { solverOpen = !solverOpen }
                if (solverOpen) {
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
        }
    )
}

@Composable
private fun CollapsibleHeader(title: String, expanded: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(if (expanded) "▾" else "▸", style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(label, modifier = Modifier.padding(start = 12.dp))
    }
}
