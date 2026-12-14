package com.dazzle.puzzlev.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dazzle.puzzlev.core.PuzzleRepository
import com.dazzle.puzzlev.core.review.GameSummary

/** Every game of every type, newest first; tap one to review it. */
@Composable
fun HistoryScreen(repo: PuzzleRepository, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val history by repo.history.collectAsStateWithLifecycle(initialValue = emptyList())
    ScreenScaffold("History", onBack) { inner ->
        if (history.isEmpty()) {
            Text("No puzzles played yet.", modifier = Modifier.padding(inner).padding(16.dp))
        } else {
            LazyColumn(
                modifier = Modifier.padding(inner),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(history, key = { it.id }) { r -> GameRow(r, if (GameSummary.isReviewable(r.status)) ({ onOpen(r.id) }) else null) }
            }
        }
    }
}
