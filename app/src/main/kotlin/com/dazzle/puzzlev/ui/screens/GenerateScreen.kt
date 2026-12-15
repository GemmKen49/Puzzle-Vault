package com.dazzle.puzzlev.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import com.dazzle.puzzlev.puzzles.sudoku.GeneratorForm
import com.dazzle.puzzlev.puzzles.sudoku.PolicyKind
import com.dazzle.puzzlev.puzzles.sudoku.SolutionPolicy
import com.dazzle.puzzlev.puzzles.sudoku.SudokuPresets
import com.dazzle.puzzlev.puzzles.sudoku.SudokuSpec
import com.dazzle.puzzlev.puzzles.sudoku.SudokuVariant
import kotlin.math.roundToInt

@Composable
fun GenerateScreen(vm: GenerateViewModel, onBack: () -> Unit, onPlay: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val form = ui.form
    val spec = form.spec() ?: SudokuSpec.CLASSIC_9
    val busy = ui.generating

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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // ---- presets & saved configurations ----
            SectionTitle("Presets")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (p in SudokuPresets.all) {
                    OutlinedButton(onClick = { vm.applyForm(p.form) }, enabled = !busy) { Text(p.name) }
                }
            }

            SectionTitle("Saved configurations")
            if (ui.saved.isEmpty()) {
                Text("None yet. Set things up below, give it a name and save it.", style = MaterialTheme.typography.bodySmall)
            }
            for (cfg in ui.saved) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(cfg.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    TextButton(onClick = { vm.applySaved(cfg) }, enabled = !busy) { Text("Apply") }
                    TextButton(onClick = { vm.deleteSaved(cfg) }, enabled = !busy) { Text("Delete") }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = ui.saveName,
                    onValueChange = vm::setSaveName,
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(onClick = vm::saveCurrent, enabled = !busy) { Text("Save") }
            }
            HorizontalDivider()

            // ---- grid size ----
            SectionTitle("Grid size")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (s in SudokuSpec.SIZES) {
                    Row(
                        Modifier.selectable(selected = form.size == s, enabled = !busy, role = Role.RadioButton) { vm.setSize(s) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = form.size == s, onClick = null, enabled = !busy)
                        Text("${s}×$s", modifier = Modifier.padding(start = 8.dp, end = 12.dp))
                    }
                }
            }

            // ---- variants ----
            SectionTitle("Variants")
            // A variant is greyed out when ticking it would give a combination with no valid grids
            // (e.g. Windoku on 4x4/6x6, or any third variant once two are ticked at 9x9).
            val ticked = form.variantSet()
            fun blockedReason(v: SudokuVariant): String? =
                if (v in ticked) null else SudokuSpec.unsupportedReason(form.size, ticked + v)
            VariantRow(SudokuVariant.X, "Both long diagonals must also hold every number once.", form, busy, vm, blockedReason(SudokuVariant.X))
            VariantRow(SudokuVariant.WINDOKU, "Four extra 3×3 windows (9×9 only).", form, busy, vm, blockedReason(SudokuVariant.WINDOKU))
            VariantRow(SudokuVariant.ANTI_KNIGHT, "Cells a chess knight's move apart cannot match.", form, busy, vm, blockedReason(SudokuVariant.ANTI_KNIGHT))

            // ---- symbols ----
            SectionTitle("Symbols")
            OptionRow("Digits", null, form.symbolMode == GeneratorForm.DIGITS, !busy) { vm.setSymbolMode(GeneratorForm.DIGITS) }
            OptionRow("Letters (A, B, C…)", null, form.symbolMode == GeneratorForm.LETTERS, !busy) { vm.setSymbolMode(GeneratorForm.LETTERS) }
            OptionRow("Custom", null, form.symbolMode == GeneratorForm.CUSTOM, !busy) { vm.setSymbolMode(GeneratorForm.CUSTOM) }
            if (form.symbolMode == GeneratorForm.CUSTOM) {
                OutlinedTextField(
                    value = form.customSymbols,
                    onValueChange = vm::setCustomSymbols,
                    label = { Text("${form.size} different characters") },
                    singleLine = true,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // ---- solution count ----
            SectionTitle("Solution count")
            OptionRow("Exactly one", "A proper Sudoku.", form.policyKind() == PolicyKind.ONE, !busy) { vm.setPolicy("ONE") }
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

            // ---- difficulty (only meaningful with exactly one solution) ----
            if (form.policyKind() == PolicyKind.ONE) {
                SectionTitle("Difficulty")
                OptionRow("Easy", "Solvable with singles only", form.difficultyValue() == Difficulty.EASY, !busy) { vm.setDifficulty("EASY") }
                OptionRow("Medium", "Needs pairs or locked candidates", form.difficultyValue() == Difficulty.MEDIUM, !busy) { vm.setDifficulty("MEDIUM") }
                OptionRow("Hard", "Needs more than those techniques", form.difficultyValue() == Difficulty.HARD, !busy) { vm.setDifficulty("HARD") }
                if (form.size == 4) {
                    Text("On 4×4 every puzzle is solvable with singles, so Medium and Hard still come out Easy (the result says so).", style = MaterialTheme.typography.bodySmall)
                }
            } else {
                Text("Difficulty grading only applies when a puzzle has exactly one solution.", style = MaterialTheme.typography.bodySmall)
            }

            // ---- starting numbers ----
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SectionTitle("Automatic starting numbers")
                Switch(checked = form.autoClues, onCheckedChange = vm::setAutoClues, enabled = !busy)
            }
            if (form.autoClues) {
                Text(autoCluesHint(form, spec), style = MaterialTheme.typography.bodySmall)
            } else {
                val range = spec.clueRange
                SliderRow("Starting numbers: ${form.clues}", form.clues, range.first, range.last, !busy, vm::setClues)
                Text(
                    "The exact count is used if it can be reached; otherwise you get the closest result. With exactly one solution, difficulty becomes a ceiling and the actual grade is shown while you play.",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            // ---- seed ----
            OutlinedTextField(
                value = ui.seedText,
                onValueChange = vm::setSeedText,
                label = { Text("Seed (optional, digits only)") },
                supportingText = { Text("Leave empty for a random seed. The same seed and settings always give the same puzzle.") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            )

            if (ui.hasUnfinished) {
                Text(
                    "Starting a new puzzle marks your unfinished Sudoku as abandoned.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            ui.formError?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            if (busy) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator()
                    Text("Generating…")
                    OutlinedButton(onClick = vm::cancel) { Text("Cancel") }
                }
            } else {
                Button(onClick = vm::generate, enabled = ui.formError == null, modifier = Modifier.fillMaxWidth()) {
                    Text("Generate")
                }
            }

            ui.message?.let { Text(it, color = MaterialTheme.colorScheme.onSurface) }

            TextButton(onClick = vm::playTestPuzzle, enabled = !busy) {
                Text("Play the built-in test puzzle")
            }
        }
    }
}

private fun autoCluesHint(form: GeneratorForm, spec: SudokuSpec): String = when (form.policyKind()) {
    PolicyKind.ONE ->
        "Easy uses ${spec.easyClues} numbers. Medium and Hard remove as many as their difficulty allows, so they are sparse."
    PolicyKind.ANY -> "Uses ${spec.defaultClues} numbers."
    else -> "Removes as many numbers as possible while staying inside the solution-count limits."
}

@Composable
internal fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium)
}

@Composable
internal fun OptionRow(label: String, description: String?, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Column(Modifier.padding(start = 12.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (description != null) Text(description, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun VariantRow(
    variant: SudokuVariant,
    description: String,
    form: GeneratorForm,
    busy: Boolean,
    vm: GenerateViewModel,
    blockedReason: String?
) {
    val checked = variant in form.variantSet()
    val active = blockedReason == null && !busy
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = active, role = Role.Checkbox) { vm.toggleVariant(variant) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = active)
        Column(Modifier.padding(start = 12.dp)) {
            val dim = if (active || busy && blockedReason == null) 1f else 0.5f
            Text(variant.label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface.copy(alpha = dim))
            Text(
                blockedReason ?: description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = dim)
            )
        }
    }
}

@Composable
internal fun SliderRow(label: String, value: Int, min: Int, max: Int, enabled: Boolean, onChange: (Int) -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = min.toFloat()..max.toFloat(),
            steps = (max - min - 1).coerceAtLeast(0),
            enabled = enabled
        )
    }
}
