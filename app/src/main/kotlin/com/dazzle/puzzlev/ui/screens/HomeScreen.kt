package com.dazzle.puzzlev.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dazzle.puzzlev.R
import com.dazzle.puzzlev.core.PuzzleCatalog
import com.dazzle.puzzlev.core.PuzzleRepository
import com.dazzle.puzzlev.core.db.PuzzleStatus

/** Banner artwork per puzzle type. Replace the drawable to change a game's picture. */
private fun bannerFor(typeId: String): Int = when (typeId) {
    "akari" -> R.drawable.banner_akari
    else -> R.drawable.banner_sudoku
}

/**
 * Home: Statistics and History buttons on top, then one big picture row per puzzle.
 * Tapping a row resumes that puzzle if a game is in progress, otherwise opens its New game screen.
 */
@Composable
fun HomeScreen(
    repo: PuzzleRepository,
    onStats: () -> Unit,
    onHistory: () -> Unit,
    onResume: (typeId: String) -> Unit,
    onNewGame: (typeId: String) -> Unit
) {
    val history by repo.history.collectAsStateWithLifecycle(initialValue = emptyList())

    Column(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Puzzle Vault", style = MaterialTheme.typography.headlineMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onStats, modifier = Modifier.weight(1f)) { Text("Statistics") }
            OutlinedButton(onClick = onHistory, modifier = Modifier.weight(1f)) { Text("History") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(PuzzleCatalog.all, key = { it.typeId }) { entry ->
                val inProgress = history.any { it.typeId == entry.typeId && it.status == PuzzleStatus.IN_PROGRESS }
                Column {
                    GameRowCard(
                        name = entry.name,
                        subtitle = if (inProgress) "Resume game" else "New game",
                        bannerRes = bannerFor(entry.typeId),
                        onClick = { if (inProgress) onResume(entry.typeId) else onNewGame(entry.typeId) }
                    )
                    HorizontalDivider(Modifier.padding(top = 10.dp))
                }
            }
        }
    }
}

@Composable
private fun GameRowCard(name: String, subtitle: String, bannerRes: Int, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(140.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Image(
            painter = painterResource(bannerRes),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize()
        )
        // darkens the left side so the name stays readable on any picture
        Box(
            Modifier
                .matchParentSize()
                .background(Brush.horizontalGradient(listOf(Color(0xB3000000), Color.Transparent)))
        )
        Column(Modifier.align(Alignment.CenterStart).padding(horizontal = 20.dp)) {
            Text(name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
        }
    }
}
