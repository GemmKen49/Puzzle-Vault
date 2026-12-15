package com.dazzle.puzzlev.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dazzle.puzzlev.core.PuzzleCatalog
import com.dazzle.puzzlev.core.PuzzleRepository
import com.dazzle.puzzlev.core.db.PuzzleRecord
import com.dazzle.puzzlev.core.review.GameSummary
import com.dazzle.puzzlev.core.stats.Stats
import com.dazzle.puzzlev.ui.formatDate
import com.dazzle.puzzlev.ui.formatDuration

fun statusLabel(status: String) = GameSummary.statusLabel(status)

/** Everything for one puzzle type: its statistics, then every game ever played (tap one to review it). */
@Composable
fun GameHistoryScreen(typeId: String, repo: PuzzleRepository, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val statsFlow = remember(typeId) { repo.statsOf(typeId) }
    val kindsFlow = remember(typeId) { repo.hintKindsOfType(typeId) }
    val hintKinds by kindsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val gamesFlow = remember(typeId) { repo.historyOf(typeId) }
    val stats by statsFlow.collectAsStateWithLifecycle(initialValue = Stats())
    val games by gamesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    ScreenScaffold("${PuzzleCatalog.nameOf(typeId)} history", onBack) { inner ->
        LazyColumn(
            modifier = Modifier.padding(inner),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            item { StatRows(stats, hintKinds.map { it.kind to it.uses }) }
            item { Text("All games", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 20.dp, bottom = 4.dp)) }
            if (games.isEmpty()) item { Text("No games yet.") }
            items(games, key = { it.id }) { r -> GameRow(r, if (GameSummary.isReviewable(r.status)) ({ onOpen(r.id) }) else null) }
        }
    }
}

/** One history row: game name, what it was, how it ended. Only finished games are tappable (review). */
@Composable
fun GameRow(r: PuzzleRecord, onClick: (() -> Unit)?) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = onClick != null) { onClick?.invoke() }
            .padding(vertical = 10.dp)
    ) {
        Text(PuzzleCatalog.nameOf(r.typeId), style = MaterialTheme.typography.titleMedium)
        Text(PuzzleCatalog.describe(r), style = MaterialTheme.typography.titleSmall)
        Text(
            "${statusLabel(r.status)} · ${formatDate(r.lastPlayedAt)}",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            "${formatDuration(r.playtimeMs)} · ${r.moves} moves · ${r.hintsUsed} hints" +
                if (onClick == null) " · resume it from Home to finish" else "",
            style = MaterialTheme.typography.bodySmall
        )
        HorizontalDivider(Modifier.padding(top = 10.dp))
    }
}
