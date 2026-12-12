package com.dazzle.puzzlev.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dazzle.puzzlev.core.SettingsStore

@Composable
fun SettingsScreen(settings: SettingsStore, onBack: () -> Unit) {
    val highlightSame by settings.highlightSameNumbers.collectAsStateWithLifecycle()
    ScreenScaffold("Settings", onBack) { inner ->
        Column(
            modifier = Modifier.padding(inner).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f).padding(end = 16.dp)) {
                    Text("Highlight same numbers", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "In Sudoku, highlight every cell that holds the same digit as the selected cell.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Switch(checked = highlightSame, onCheckedChange = settings::setHighlightSameNumbers)
            }
        }
    }
}
