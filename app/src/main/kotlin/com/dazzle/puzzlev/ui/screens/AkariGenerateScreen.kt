package com.dazzle.puzzlev.ui.screens

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import com.dazzle.puzzlev.puzzles.akari.AkariConfig
import com.dazzle.puzzlev.puzzles.akari.AkariPresets
import com.dazzle.puzzlev.puzzles.sudoku.Difficulty
import com.dazzle.puzzlev.puzzles.sudoku.PolicyKind
import com.dazzle.puzzlev.puzzles.sudoku.SolutionPolicy

@Composable
fun AkariGenerateScreen(vm: AkariGenerateViewModel, onBack: () -> Unit, onPlay: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val form = ui.form
    val busy = ui.generating

    LaunchedEffect(ui.readyToPlay) {
        if (ui.readyToPlay) { vm.consumeReady(); onPlay() }
    }

    ScreenScaffold("New Akari", onBack) { inner ->
        Column(
            modifier = Modifier.padding(inner).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionTitle("Presets")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (p in AkariPresets.all) OutlinedButton(onClick = { vm.applyForm(p.form) }, enabled = !busy) { Text(p.name) }
            }

            SectionTitle("Saved configurations")
            if (ui.saved.isEmpty()) Text("None yet. Set things up below, give it a name and save it.", style = MaterialTheme.typography.bodySmall)
            for (cfg in ui.saved) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(cfg.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    TextButton(onClick = { vm.applySaved(cfg) }, enabled = !busy) { Text("Apply") }
                    TextButton(onClick = { vm.deleteSaved(cfg) }, enabled = !busy) { Text("Delete") }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = ui.saveName, onValueChange = vm::setSaveName, label = { Text("Name") },
                    singleLine = true, modifier = Modifier.weight(1f)
                )
                OutlinedButton(onClick = vm::saveCurrent, enabled = !busy) { Text("Save") }
            }
            HorizontalDivider()

            SectionTitle("Board size")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (s in AkariConfig.SIZES) {
                    Row(
                        Modifier.selectable(selected = form.size == s, enabled = !busy, role = Role.RadioButton) { vm.setSize(s) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = form.size == s, onClick = null, enabled = !busy)
                        Text("${s}×$s", modifier = Modifier.padding(start = 6.dp, end = 8.dp))
                    }
                }
            }

            SliderRow("Black cells: ${form.blackPercent}%", form.blackPercent, AkariConfig.MIN_BLACK, AkariConfig.MAX_BLACK, !busy, vm::setBlackPercent)
            Text(
                "Recommended for ${form.size}×${form.size}: ${AkariConfig.defaultBlackPercent(form.size)}%. Big boards with few black cells rarely have a single solution.",
                style = MaterialTheme.typography.bodySmall
            )

            SectionTitle("Solution count")
            OptionRow("Exactly one", "A proper Akari.", form.policyKind() == PolicyKind.ONE, !busy) { vm.setPolicy("ONE") }
            OptionRow("Exactly N", "Every puzzle has exactly N solutions.", form.policyKind() == PolicyKind.EXACT, !busy) { vm.setPolicy("EXACT") }
            if (form.policyKind() == PolicyKind.EXACT) {
                SliderRow("Solutions: ${form.policyN}", form.policyN, 2, SolutionPolicy.MAX_COUNT, !busy, vm::setPolicyN)
            }
            OptionRow("Range", "Anywhere between a minimum and a maximum.", form.policyKind() == PolicyKind.RANGE, !busy) { vm.setPolicy("RANGE") }
            if (form.policyKind() == PolicyKind.RANGE) {
                SliderRow("At least: ${form.policyMin}", form.policyMin, 1, SolutionPolicy.MAX_COUNT - 1, !busy, vm::setPolicyMin)
                SliderRow("At most: ${form.policyMax}", form.policyMax, 2, SolutionPolicy.MAX_COUNT, !busy, vm::setPolicyMax)
            }
            OptionRow("Unrestricted", "No check; the puzzle may have many solutions.", form.policyKind() == PolicyKind.ANY, !busy) { vm.setPolicy("ANY") }

            if (form.policyKind() == PolicyKind.ONE) {
                SectionTitle("Difficulty")
                OptionRow("Easy", "Solvable by simple deductions only", form.difficultyValue() == Difficulty.EASY, !busy) { vm.setDifficulty("EASY") }
                OptionRow("Medium", "Needs a few contradiction tests", form.difficultyValue() == Difficulty.MEDIUM, !busy) { vm.setDifficulty("MEDIUM") }
                OptionRow("Hard", "Needs many contradiction tests", form.difficultyValue() == Difficulty.HARD, !busy) { vm.setDifficulty("HARD") }
                if (form.size == 5) Text("On 5×5 even Hard puzzles are usually quick to solve (the result says what you got).", style = MaterialTheme.typography.bodySmall)
            } else {
                Text("Difficulty grading only applies when a puzzle has exactly one solution.", style = MaterialTheme.typography.bodySmall)
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                SectionTitle("Automatic numbers")
                Switch(checked = form.autoClues, onCheckedChange = vm::setAutoClues, enabled = !busy)
            }
            if (form.autoClues) {
                Text(
                    "Easy keeps about 70% of the numbers. Medium and Hard remove as many as their difficulty allows, so they are sparse.",
                    style = MaterialTheme.typography.bodySmall
                )
            } else {
                SliderRow("Numbers kept: ${form.cluePercent}% of black cells", form.cluePercent, AkariConfig.MIN_CLUE_PERCENT, 100, !busy, vm::setCluePercent)
                Text("Black cells without a number are still black; fewer numbers make the puzzle harder.", style = MaterialTheme.typography.bodySmall)
            }

            OutlinedTextField(
                value = ui.seedText, onValueChange = vm::setSeedText,
                label = { Text("Seed (optional, digits only)") },
                supportingText = { Text("Leave empty for a random seed. The same seed and settings always give the same puzzle.") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth()
            )

            if (ui.hasUnfinished) {
                Text("Starting a new puzzle marks your unfinished Akari as abandoned.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            ui.formError?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            if (busy) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator()
                    Text("Generating…")
                    OutlinedButton(onClick = vm::cancel) { Text("Cancel") }
                }
            } else {
                Button(onClick = vm::generate, enabled = ui.formError == null, modifier = Modifier.fillMaxWidth()) { Text("Generate") }
            }
            ui.message?.let { Text(it, color = MaterialTheme.colorScheme.onSurface) }
        }
    }
}
