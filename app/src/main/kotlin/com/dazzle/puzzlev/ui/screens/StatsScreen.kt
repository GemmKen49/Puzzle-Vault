package com.dazzle.puzzlev.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dazzle.puzzlev.core.PuzzleRepository
import com.dazzle.puzzlev.core.stats.Stats
import com.dazzle.puzzlev.ui.formatDuration

@Composable
fun StatsScreen(repo: PuzzleRepository, onBack: () -> Unit) {
    val stats by repo.stats.collectAsStateWithLifecycle(initialValue = Stats())
    ScreenScaffold("Statistics", onBack) { inner ->
        Column(
            modifier = Modifier.padding(inner).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatRow("Puzzles solved", stats.solved.toString())
            StatRow("Total playtime", formatDuration(stats.totalPlaytimeMs))
            StatRow("Average solve time", stats.averageSolveMs?.let(::formatDuration) ?: "—")
            StatRow("Fastest solve", stats.fastestSolveMs?.let(::formatDuration) ?: "—")
            StatRow("Slowest solve", stats.slowestSolveMs?.let(::formatDuration) ?: "—")
            StatRow("Total moves", stats.totalMoves.toString())
            StatRow("Hints used", stats.hintsUsed.toString())
            StatRow("Abandoned puzzles", stats.abandoned.toString())
        }
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label)
        Text(value)
    }
    HorizontalDivider()
}
