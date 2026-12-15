package com.dazzle.puzzlev.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dazzle.puzzlev.R
import com.dazzle.puzzlev.ui.components.AkariBoard
import com.dazzle.puzzlev.ui.components.AppIcon
import com.dazzle.puzzlev.ui.components.SudokuBoard

/**
 * Match review. The board (read-only) stays on top; the bottom tabs switch between the game's
 * statistics and its move list. Deliberately not a secure window: this is where screenshots for
 * bug reports are taken.
 */
@Composable
fun ReviewScreen(vm: ReviewViewModel, onBack: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(0) }

    ScreenScaffold(
        title = ui.title,
        onBack = onBack,
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0, onClick = { tab = 0 },
                    icon = { AppIcon(R.drawable.ic_chart, size = 24) }, label = { Text("Stats") }
                )
                NavigationBarItem(
                    selected = tab == 1, onClick = { tab = 1 },
                    icon = { AppIcon(R.drawable.ic_list, size = 24) }, label = { Text("Moves") }
                )
            }
        }
    ) { inner ->
        when {
            ui.loading -> Text("Loading…", modifier = Modifier.padding(inner).padding(16.dp))
            ui.notFound -> Text(ui.message ?: "This game could not be found.", modifier = Modifier.padding(inner).padding(16.dp))
            else -> Column(Modifier.padding(inner).fillMaxSize()) {
                val akari = ui.akari
                if (akari != null) {
                    AkariBoard(
                        puzzle = akari, bulbs = ui.cells.map { it == 1 }, dots = emptyList(), bad = emptySet(),
                        hintCells = emptySet(), focus = ui.lastCell, holdMs = 300, onTap = null, onHold = null,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                } else {
                    SudokuBoard(
                        layout = ui.layout, symbols = ui.symbols, cells = ui.cells, givens = ui.givens,
                        selected = ui.lastCell, conflicts = emptySet(), hintCells = emptySet(),
                        highlightSame = false, onSelect = null,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
                if (tab == 0) StatsTab(ui) else MovesTab(ui, vm)
            }
        }
    }
}

@Composable
private fun StatsTab(ui: ReviewUiState) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Game", style = MaterialTheme.typography.titleMedium)
        for ((label, value) in ui.gameInfo) StatRow(label, value)
        Text("Performance", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
        for ((label, value) in ui.performance) StatRow(label, value)
    }
}

@Composable
private fun MovesTab(ui: ReviewUiState, vm: ReviewViewModel) {
    val listState = rememberLazyListState()
    // Keep the current move in view when stepping with Prev/Next.
    LaunchedEffect(ui.index) {
        if (ui.rows.isNotEmpty()) listState.animateScrollToItem((ui.index - 1).coerceIn(0, ui.rows.lastIndex))
    }
    Column(Modifier.fillMaxSize()) {
        Text(
            ui.position,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(onClick = vm::prev, enabled = ui.index > 0, modifier = Modifier.weight(1f)) { Text("◀ Prev") }
            Button(onClick = vm::next, enabled = ui.index < ui.total, modifier = Modifier.weight(1f)) { Text("Next ▶") }
        }
        if (ui.rows.isEmpty()) {
            Text(
                "No move history was recorded for this game (it was played before move logging existed).",
                modifier = Modifier.padding(16.dp)
            )
        } else {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize().padding(top = 8.dp)) {
                itemsIndexed(ui.rows) { i, row ->
                    val current = ui.index == i + 1
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(if (current) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
                            .clickable { vm.goTo(i + 1) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(row.text, fontFamily = FontFamily.Monospace)
                        Text(row.time, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }
    }
}
