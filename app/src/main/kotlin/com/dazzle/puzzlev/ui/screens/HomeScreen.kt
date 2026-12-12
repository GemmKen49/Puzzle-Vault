package com.dazzle.puzzlev.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dazzle.puzzlev.core.PuzzleRepository
import com.dazzle.puzzlev.core.db.PuzzleStatus
import com.dazzle.puzzlev.puzzles.sudoku.SudokuEngine

@Composable
fun HomeScreen(
    repo: PuzzleRepository,
    onResumeSudoku: () -> Unit,
    onNewSudoku: () -> Unit,
    onSettings: () -> Unit,
    onStats: () -> Unit,
    onHistory: () -> Unit
) {
    val history by repo.history.collectAsStateWithLifecycle(initialValue = emptyList())
    val hasUnfinished = history.any {
        it.typeId == SudokuEngine.typeId && it.status == PuzzleStatus.IN_PROGRESS
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Puzzle Vault", style = MaterialTheme.typography.displaySmall)
        Text("Offline puzzles", style = MaterialTheme.typography.bodyLarge)
        if (hasUnfinished) {
            Button(onClick = onResumeSudoku, modifier = Modifier.fillMaxWidth()) { Text("Resume Sudoku") }
            OutlinedButton(onClick = onNewSudoku, modifier = Modifier.fillMaxWidth()) { Text("New Sudoku") }
        } else {
            Button(onClick = onNewSudoku, modifier = Modifier.fillMaxWidth()) { Text("New Sudoku") }
        }
        OutlinedButton(onClick = onStats, modifier = Modifier.fillMaxWidth()) { Text("Statistics") }
        OutlinedButton(onClick = onHistory, modifier = Modifier.fillMaxWidth()) { Text("History") }
        OutlinedButton(onClick = onSettings, modifier = Modifier.fillMaxWidth()) { Text("Settings") }
    }
}
