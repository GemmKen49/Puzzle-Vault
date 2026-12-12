package com.dazzle.puzzlev.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dazzle.puzzlev.core.PuzzleRepository
import com.dazzle.puzzlev.ui.formatDate
import com.dazzle.puzzlev.ui.formatDuration

@Composable
fun HistoryScreen(repo: PuzzleRepository, onBack: () -> Unit) {
    val history by repo.history.collectAsStateWithLifecycle(initialValue = emptyList())
    ScreenScaffold("History", onBack) { inner ->
        if (history.isEmpty()) {
            Text("No puzzles played yet.", modifier = Modifier.padding(inner).padding(16.dp))
        } else {
            LazyColumn(
                modifier = Modifier.padding(inner),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(history, key = { it.id }) { r ->
                    Column(Modifier.fillMaxWidth()) {
                        Text(
                            "${r.typeId.replaceFirstChar { it.uppercase() }} — ${r.status.lowercase().replace('_', ' ')}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            "${formatDate(r.lastPlayedAt)} · ${formatDuration(r.playtimeMs)} · ${r.moves} moves",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
}
