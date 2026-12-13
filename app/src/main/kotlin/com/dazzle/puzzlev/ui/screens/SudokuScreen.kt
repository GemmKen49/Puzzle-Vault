package com.dazzle.puzzlev.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dazzle.puzzlev.core.db.PuzzleStatus
import com.dazzle.puzzlev.ui.formatDuration

@Composable
fun SudokuScreen(
    vm: SudokuViewModel,
    highlightSame: Boolean,
    numberCounter: Boolean,
    onHighlightSameChange: (Boolean) -> Unit,
    onNumberCounterChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onNewPuzzle: () -> Unit
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    // Timer runs only while the screen is visible; state is saved on stop.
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

    ScreenScaffold("Sudoku", onBack) { inner ->
        if (ui.noPuzzle) {
            Column(Modifier.padding(inner).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("No puzzle in progress.")
                Button(onClick = onNewPuzzle) { Text("New puzzle") }
            }
            return@ScreenScaffold
        }
        Column(
            modifier = Modifier
                .padding(inner)
                .padding(horizontal = 12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (ui.infoLine.isNotEmpty()) {
                Text(ui.infoLine, style = MaterialTheme.typography.bodyMedium)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Time ${formatDuration(ui.elapsedMs)}", style = MaterialTheme.typography.titleMedium)
                Text("Moves ${ui.moves}", style = MaterialTheme.typography.titleMedium)
            }

            SudokuGrid(ui, highlightSame = highlightSame, onSelect = vm::select)

            val finished = ui.status == PuzzleStatus.SOLVED
            Text(
                text = when {
                    finished -> "Solved in ${formatDuration(ui.elapsedMs)} with ${ui.moves} moves."
                    else -> ui.message ?: " "
                },
                color = if (finished) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )

            NumberPad(ui, enabled = !finished, showCounter = numberCounter, onDigit = vm::input)

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = vm::check, enabled = !finished, modifier = Modifier.weight(1f)) {
                    Text("Check")
                }
                if (finished) {
                    OutlinedButton(onClick = onNewPuzzle, modifier = Modifier.weight(1f)) { Text("New puzzle") }
                } else {
                    OutlinedButton(onClick = vm::restart, modifier = Modifier.weight(1f)) { Text("Restart") }
                }
            }
            if (!finished) {
                TextButton(onClick = onNewPuzzle, modifier = Modifier.fillMaxWidth()) { Text("New puzzle") }
            }

            AccessibilitySection(
                highlightSame = highlightSame,
                numberCounter = numberCounter,
                onHighlightSameChange = onHighlightSameChange,
                onNumberCounterChange = onNumberCounterChange
            )
        }
    }
}

@Composable
private fun AccessibilitySection(
    highlightSame: Boolean,
    numberCounter: Boolean,
    onHighlightSameChange: (Boolean) -> Unit,
    onNumberCounterChange: (Boolean) -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Accessibility", style = MaterialTheme.typography.titleMedium)
            Text(if (expanded) "▾" else "▸", style = MaterialTheme.typography.titleMedium)
        }
        if (expanded) {
            CheckRow("Highlight same numbers", highlightSame, onHighlightSameChange)
            CheckRow("Number counter (how many of each number are left)", numberCounter, onNumberCounterChange)
        }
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

@Composable
private fun SudokuGrid(ui: SudokuUiState, highlightSame: Boolean, onSelect: (Int) -> Unit) {
    val layout = ui.layout
    val n = layout.size
    val lineColor = MaterialTheme.colorScheme.outline
    val selectedBg = MaterialTheme.colorScheme.primaryContainer
    val peerBg = MaterialTheme.colorScheme.surfaceVariant
    val errorBg = MaterialTheme.colorScheme.errorContainer
    val sameBg = MaterialTheme.colorScheme.tertiaryContainer
    val baseBg = MaterialTheme.colorScheme.surface
    val variantBg = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f).compositeOver(baseBg)
    val selectedValue = ui.selected?.let { ui.cells[it] } ?: 0
    val fontSize = when (n) { 4 -> 32.sp; 6 -> 26.sp; else -> 20.sp }

    // Cells that share a row, column, box or variant rule with the selected cell.
    val peerFlags = remember(ui.selected, layout) {
        BooleanArray(layout.cells).also { flags ->
            ui.selected?.let { sel -> for (p in layout.peers[sel]) flags[p] = true }
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .border(2.dp, lineColor)
    ) {
        for (r in 0 until n) {
            Row(Modifier.weight(1f).fillMaxWidth()) {
                for (c in 0 until n) {
                    val i = r * n + c
                    val sel = ui.selected
                    val bg: Color = when {
                        i in ui.conflicts -> errorBg
                        sel == i -> selectedBg
                        highlightSame && selectedValue != 0 && ui.cells[i] == selectedValue -> sameBg
                        peerFlags[i] -> peerBg
                        layout.shaded[i] -> variantBg
                        else -> baseBg
                    }
                    val thickRight = c % layout.boxCols == layout.boxCols - 1 && c < n - 1
                    val thickBottom = r % layout.boxRows == layout.boxRows - 1 && r < n - 1
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(bg)
                            .drawBehind {
                                val thin = 0.5.dp.toPx()
                                val thick = 2.dp.toPx()
                                val rw = if (thickRight) thick else thin
                                val bw = if (thickBottom) thick else thin
                                drawLine(lineColor, Offset(size.width, 0f), Offset(size.width, size.height), rw)
                                drawLine(lineColor, Offset(0f, size.height), Offset(size.width, size.height), bw)
                            }
                            .clickable { onSelect(i) },
                        contentAlignment = Alignment.Center
                    ) {
                        val v = ui.cells[i]
                        if (v != 0) {
                            Text(
                                text = ui.symbols.getOrNull(v - 1)?.toString() ?: v.toString(),
                                fontSize = fontSize,
                                fontWeight = if (ui.givens[i]) FontWeight.Bold else FontWeight.Normal,
                                color = when {
                                    i in ui.conflicts -> MaterialTheme.colorScheme.error
                                    ui.givens[i] -> MaterialTheme.colorScheme.onSurface
                                    else -> MaterialTheme.colorScheme.primary
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NumberPad(ui: SudokuUiState, enabled: Boolean, showCounter: Boolean, onDigit: (Int) -> Unit) {
    val n = ui.layout.size
    val placed = IntArray(n + 1)
    for (v in ui.cells) if (v in 1..n) placed[v]++
    val rows = (1..n).toList().chunked(5)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEachIndexed { index, digits ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (d in digits) {
                    PadButton(
                        label = ui.symbols.getOrNull(d - 1)?.toString() ?: d.toString(),
                        badge = if (showCounter) n - placed[d] else null,
                        enabled = enabled
                    ) { onDigit(d) }
                }
                if (index == rows.lastIndex) PadButton("Erase", badge = null, enabled = enabled) { onDigit(0) }
            }
        }
    }
}

/** [badge] is the small number shown at the top-right corner; hidden when null or not positive. */
@Composable
private fun RowScope.PadButton(label: String, badge: Int?, enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.weight(1f)) {
        FilledTonalButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(0.dp)
        ) { Text(label, maxLines = 1) }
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
