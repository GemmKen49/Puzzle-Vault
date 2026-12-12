package com.dazzle.puzzlev.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dazzle.puzzlev.puzzles.sudoku.Difficulty
import com.dazzle.puzzlev.puzzles.sudoku.GeneratorConfig
import kotlin.math.roundToInt

@Composable
fun GenerateScreen(vm: GenerateViewModel, onBack: () -> Unit, onPlay: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()

    LaunchedEffect(ui.readyToPlay) {
        if (ui.readyToPlay) {
            vm.consumeReady()
            onPlay()
        }
    }

    ScreenScaffold("New Sudoku", onBack) { inner ->
        Column(
            modifier = Modifier
                .padding(inner)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Difficulty", style = MaterialTheme.typography.titleMedium)
            DifficultyOption(Difficulty.EASY, "Solvable with singles only", ui.difficulty, !ui.generating, vm::setDifficulty)
            DifficultyOption(Difficulty.MEDIUM, "Needs pairs or locked candidates", ui.difficulty, !ui.generating, vm::setDifficulty)
            DifficultyOption(Difficulty.HARD, "Needs more than those techniques", ui.difficulty, !ui.generating, vm::setDifficulty)

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Automatic starting numbers", style = MaterialTheme.typography.titleMedium)
                Switch(checked = ui.autoClues, onCheckedChange = vm::setAutoClues, enabled = !ui.generating)
            }
            if (ui.autoClues) {
                Text(
                    "Easy uses 36 numbers. Medium and Hard remove as many as their difficulty allows (usually 22–26).",
                    style = MaterialTheme.typography.bodySmall
                )
            } else {
                Text("Starting numbers: ${ui.clues}", style = MaterialTheme.typography.bodyLarge)
                Slider(
                    value = ui.clues.toFloat(),
                    onValueChange = { vm.setClues(it.roundToInt()) },
                    valueRange = GeneratorConfig.MIN_CLUES.toFloat()..GeneratorConfig.MAX_CLUES.toFloat(),
                    steps = GeneratorConfig.MAX_CLUES - GeneratorConfig.MIN_CLUES - 1,
                    enabled = !ui.generating
                )
                Text(
                    "Difficulty becomes a ceiling: the puzzle is never harder than chosen, and its actual difficulty is shown while you play. Very low counts may not be reachable; you then get the closest result.",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            OutlinedTextField(
                value = ui.seedText,
                onValueChange = vm::setSeedText,
                label = { Text("Seed (optional, digits only)") },
                supportingText = { Text("Leave empty for a random seed. The same seed and settings always give the same puzzle.") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                enabled = !ui.generating,
                modifier = Modifier.fillMaxWidth()
            )

            if (ui.hasUnfinished) {
                Text(
                    "Starting a new puzzle marks your unfinished Sudoku as abandoned.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            if (ui.generating) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator()
                    Text("Generating…")
                    OutlinedButton(onClick = vm::cancel) { Text("Cancel") }
                }
            } else {
                Button(onClick = vm::generate, modifier = Modifier.fillMaxWidth()) { Text("Generate") }
            }

            ui.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            TextButton(onClick = vm::playTestPuzzle, enabled = !ui.generating) {
                Text("Play the built-in test puzzle")
            }
        }
    }
}

@Composable
private fun DifficultyOption(
    difficulty: Difficulty,
    description: String,
    selected: Difficulty,
    enabled: Boolean,
    onSelect: (Difficulty) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected == difficulty, enabled = enabled, role = Role.RadioButton) { onSelect(difficulty) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected == difficulty, onClick = null, enabled = enabled)
        Column(Modifier.padding(start = 12.dp)) {
            Text(difficulty.label, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = MaterialTheme.typography.bodySmall)
        }
    }
}
