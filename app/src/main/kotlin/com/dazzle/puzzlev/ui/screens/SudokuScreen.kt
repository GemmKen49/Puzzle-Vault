package com.dazzle.puzzlev.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dazzle.puzzlev.core.db.PuzzleStatus
import com.dazzle.puzzlev.puzzles.sudoku.SIZE
import com.dazzle.puzzlev.puzzles.sudoku.SudokuRules
import com.dazzle.puzzlev.ui.formatDuration

@Composable
fun SudokuScreen(
    vm: SudokuViewModel,
    highlightSame: Boolean,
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

            NumberPad(enabled = !finished, onDigit = vm::input)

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
        }
    }
}

@Composable
private fun SudokuGrid(ui: SudokuUiState, highlightSame: Boolean, onSelect: (Int) -> Unit) {
    val lineColor = MaterialTheme.colorScheme.outline
    val selectedBg = MaterialTheme.colorScheme.primaryContainer
    val peerBg = MaterialTheme.colorScheme.surfaceVariant
    val errorBg = MaterialTheme.colorScheme.errorContainer
    val sameBg = MaterialTheme.colorScheme.tertiaryContainer
    val selectedValue = ui.selected?.let { ui.cells[it] } ?: 0
    val baseBg = MaterialTheme.colorScheme.surface

    Column(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .border(2.dp, lineColor)
    ) {
        for (r in 0 until SIZE) {
            Row(Modifier.weight(1f).fillMaxWidth()) {
                for (c in 0 until SIZE) {
                    val i = r * SIZE + c
                    val sel = ui.selected
                    val bg: Color = when {
                        i in ui.conflicts -> errorBg
                        sel == i -> selectedBg
                        highlightSame && selectedValue != 0 && ui.cells[i] == selectedValue -> sameBg
                        sel != null && SudokuRules.sharesUnit(sel, i) -> peerBg
                        else -> baseBg
                    }
                    val thickRight = c % 3 == 2 && c < SIZE - 1
                    val thickBottom = r % 3 == 2 && r < SIZE - 1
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
                                text = v.toString(),
                                fontSize = 20.sp,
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
private fun NumberPad(enabled: Boolean, onDigit: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (d in 1..5) PadButton(d.toString(), enabled) { onDigit(d) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (d in 6..9) PadButton(d.toString(), enabled) { onDigit(d) }
            PadButton("Erase", enabled) { onDigit(0) }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.PadButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.weight(1f),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
    ) { Text(label, maxLines = 1) }
}
