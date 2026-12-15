package com.dazzle.puzzlev.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dazzle.puzzlev.core.PuzzleCatalog
import com.dazzle.puzzlev.core.PuzzleRepository
import com.dazzle.puzzlev.core.review.GameSummary
import com.dazzle.puzzlev.core.stats.Stats
import com.dazzle.puzzlev.ui.formatDuration

/** Overall statistics plus one clickable row per puzzle type that opens that game's history. */
@Composable
fun StatsScreen(repo: PuzzleRepository, onBack: () -> Unit, onOpenGame: (String) -> Unit) {
    val stats by repo.stats.collectAsStateWithLifecycle(initialValue = Stats())
    val hintKinds by repo.hintKinds.collectAsStateWithLifecycle(initialValue = emptyList())
    ScreenScaffold("Statistics", onBack) { inner ->
        Column(
            modifier = Modifier
                .padding(inner)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Overall", style = MaterialTheme.typography.titleMedium)
            StatRows(stats, hintKinds.map { it.kind to it.uses })

            Text("Games", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp))
            HorizontalDivider()
            for (entry in PuzzleCatalog.all) {
                val flow = remember(entry.typeId) { repo.statsOf(entry.typeId) }
                val s by flow.collectAsStateWithLifecycle(initialValue = Stats())
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpenGame(entry.typeId) }
                        .padding(vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(entry.name, style = MaterialTheme.typography.titleMedium)
                        Text("${s.started} played · ${s.solved} solved", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(">", style = MaterialTheme.typography.titleLarge)
                }
                HorizontalDivider()
            }
        }
    }
}

/** The detailed rows, shared by the overall page and each game's history page. */
@Composable
fun StatRows(stats: Stats, hintKinds: List<Pair<String, Int>> = emptyList()) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StatRow("Games started", stats.started.toString())
        StatRow("Solved", stats.solved.toString())
        StatRow("Abandoned", stats.abandoned.toString())
        StatRow("In progress", stats.inProgress.toString())
        StatRow("Solve rate", stats.solveRatePercent?.let { "$it%" } ?: "—")
        StatRow("Total playtime", formatDuration(stats.totalPlaytimeMs))
        StatRow("Average solve time", stats.averageSolveMs?.let(::formatDuration) ?: "—")
        StatRow("Fastest solve", stats.fastestSolveMs?.let(::formatDuration) ?: "—")
        StatRow("Slowest solve", stats.slowestSolveMs?.let(::formatDuration) ?: "—")
        StatRow("Total moves", stats.totalMoves.toString())
        StatRow("Average moves per solve", stats.averageSolveMoves?.toString() ?: "—")
        StatRow("Hints used", stats.hintsUsed.toString())
        for ((label, uses) in GameSummary.hintBreakdown(stats.hintsUsed, hintKinds)) StatRow("   $label", uses.toString())
    }
}

@Composable
fun StatRow(label: String, value: String) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label)
            Text(value)
        }
        HorizontalDivider()
    }
}
